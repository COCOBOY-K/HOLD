package to.kryo.hold

import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.*
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.*
import android.widget.*

class MediaAccess:NotificationListenerService()
fun mediaAllowed(c:Context)=runCatching{c.getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(ComponentName(c,MediaAccess::class.java))}.getOrDefault(false)
fun fingerprint(value:String)=android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray()),android.util.Base64.NO_WRAP)
fun media(c:Context,pkg:String):Frame=runCatching{
    if(!notices(c) || !mediaAllowed(c))return Frame()
    val sessions=c.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(c,MediaAccess::class.java))
    val player=sessions.filter{it.packageName==pkg}.maxByOrNull{if(it.playbackState?.state==PlaybackState.STATE_PLAYING)1 else 0}?:return Frame()
    val state=player.playbackState?:return Frame()
    val data=player.metadata
    val title=(data?.getString(MediaMetadata.METADATA_KEY_TITLE)?:data?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)).orEmpty().trim()
    val duration=data?.getLong(MediaMetadata.METADATA_KEY_DURATION)?:0
    val key=if(title.isBlank() || duration<=0)"" else fingerprint("$title/${duration/1000}")
    val playing=state.state==PlaybackState.STATE_PLAYING
    val extra=if(playing && state.lastPositionUpdateTime>0 && state.position>=0)((SystemClock.elapsedRealtime()-state.lastPositionUpdateTime)*state.playbackSpeed).toLong() else 0L
    Frame(key,playing || state.state==PlaybackState.STATE_BUFFERING,key.isNotEmpty() && state.position+extra>=duration-300,state.state in listOf(PlaybackState.STATE_PAUSED,PlaybackState.STATE_STOPPED),duration,
        data?.getLong("android.media.metadata.ADVERTISEMENT")==1L || title.matches(Regex("(?i)ad(vertisement)?( [0-9]+ (of|/) [0-9]+)?")),
        data?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty())
}.getOrDefault(Frame())

class PassWindow(private val g:Guard){
    private val wm=g.getSystemService(WindowManager::class.java)
    private fun dp(i:Int)=(i*g.resources.displayMetrics.density).toInt()
    private val params=WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT).apply{
        gravity=Gravity.TOP or Gravity.LEFT
        x=dp(12);y=dp(76)
    }
    private val pill=LinearLayout(g).apply{
        gravity=Gravity.CENTER_VERTICAL
        setPadding(dp(10),dp(3),dp(4),dp(3))
        background=GradientDrawable().apply{setColor(Color.BLACK);cornerRadius=dp(24).toFloat();setStroke(dp(1),Color.GRAY)}
    }
    private fun part()=TextView(g).apply{
        typeface=g.resources.getFont(R.font.teletext_regular)
        setTextColor(Color.WHITE)
        textSize=16f
        gravity=Gravity.CENTER
        setPadding(dp(7),0,dp(7),0)
        minHeight=dp(40)
        pill.addView(this)
    }
    private val timer=part()
    private val end=part()
    private val keep=part()
    private var active:Access?=null
    private var last=0L
    private var touched=false
    private var frame=Frame()
    private var sampled=0L
    private var allowed=false
    private var checkpointAt=0L
    fun touch(){touched=true}
    init{
        end.background=GradientDrawable().apply{setColor(Color.WHITE);cornerRadius=dp(22).toFloat()}
        end.setTextColor(Color.BLACK)
        end.setOnClickListener{active?.let{Store.finishPass(it)}}
        keep.text="Keep going"
        keep.setOnClickListener{
            val a=active?:return@setOnClickListener
            active=a.copy(watch=a.watch.keep())
            Store.edit{s->s.copy(passes=s.passes.map{if(it.began==a.began && it.pkg==a.pkg)it.copy(watch=a.watch.keep()) else it})}
            touched=true
            g.check()
        }
        var x=0f
        var y=0f
        timer.setOnTouchListener{_,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{x=event.rawX-params.x;y=event.rawY-params.y}
                MotionEvent.ACTION_MOVE->{
                    val d=g.resources.displayMetrics
                    params.x=(event.rawX-x).toInt().coerceIn(0,(d.widthPixels-pill.width).coerceAtLeast(0))
                    params.y=(event.rawY-y).toInt().coerceIn(0,(d.heightPixels-pill.height-dp(50)).coerceAtLeast(0))
                    runCatching{wm.updateViewLayout(pill,params)}
                }
                else->Unit
            }
            true
        }
    }
    fun clear(){
        val leaving=active
        if(leaving?.video==true && allowed && frame.playing){
            runCatching{
                g.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(g,MediaAccess::class.java))
                    .filter{it.packageName==leaving.pkg && it.playbackState?.state==PlaybackState.STATE_PLAYING}
                    .forEach{it.transportControls.pause()}
            }
        }
        if(pill.parent!=null)runCatching{wm.removeViewImmediate(pill)}
        active=null
        allowed=false
        frame=Frame()
        last=0
        sampled=0
        checkpointAt=0L
        touched=false
    }
    fun update(pkg:String?,t:Long):String?{
        val s=Store.s
        val a=s.passes.find{it.pkg==pkg && it.remaining(t)>0 && !(s.focus?.let{f->f.blocks(it.pkg,t) && it.began<f.began}?:false)}
        if(a==null || s.emergency.active(t)){
            if(active!=null)clear()
            return null
        }
        if(a.began!=active?.began || a.pkg!=active?.pkg)clear()
        val tick=SystemClock.elapsedRealtime()
        val delta=if(last==0L)0L else (tick-last).coerceAtLeast(0)
        last=tick
        if(a.video && (sampled==0L || tick-sampled>=950)){
            sampled=tick
            allowed=notices(g) && mediaAllowed(g)
            frame=if(allowed)media(g,a.pkg) else Frame()
        }
        val prev=active?:a
        val watch=prev.watch
        val canAsk=Settings.canDrawOverlays(g)
        val w=when{
            !a.video->watch
            !allowed->watch.copy(quiet=0,idle=0,prompt=-1)
            !canAsk->watch.step(frame,delta,touched).copy(quiet=0,idle=0,prompt=-1)
            else->watch.step(frame,delta,touched)
        }
        touched=false
        val fitted=a.fitVideo(frame,t)
        val next=fitted.copy(watch=w,checkpoint=fitted.remaining(t),worked=prev.worked+if(a.frozen==null)delta else 0)
        active=next
        if(next!=a && (tick-checkpointAt>=2000 || w.over || w.done || w.key!=a.watch.key || w.prompt>=0 && a.watch.prompt<0 || w.away>0 && a.watch.away==0L || w.other!=a.watch.other || fitted!=a)){
            checkpointAt=tick
            Store.put(s.copy(passes=s.passes.map{if(it==a)next else it}),fitted!=a)
        }
        if(w.over || w.done){
            if(w.over)Toast.makeText(g,"That's a new video. Pass over.",Toast.LENGTH_LONG).show()
            Store.finishPass(next,!w.over)
            return null
        }
        val ask=w.prompt>=0
        val paused=canAsk && a.video && w.key.isNotEmpty() && w.away==0L && (frame.paused || frame.ended) && !w.acknowledged
        val line=when{
            ask->"Done watching?\n${(15000-w.prompt+999)/1000}s"
            w.away>0->"Other title\n${left(minOf(MIN-w.away,2*MIN-w.cumulative))}"
            paused->"Paused\n${left(a.remaining(t))}"
            a.video && (!allowed || frame.key.isBlank())->"Timed\n${left(a.remaining(t))}"
            else->left(a.remaining(t))
        }
        if(timer.text!=line)timer.text=line
        end.text=if(ask)"End Pass" else "End"
        keep.visibility=if(ask)View.VISIBLE else View.GONE
        if(canAsk){
            if(pill.parent==null)runCatching{wm.addView(pill,params)}
        }else if(pill.parent!=null)runCatching{wm.removeViewImmediate(pill)}
        return if(paused)a.pkg else null
    }
}
