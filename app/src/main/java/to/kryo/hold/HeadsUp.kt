package to.kryo.hold

import android.app.*
import android.content.*
import android.graphics.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import java.util.Locale
import kotlin.math.*

@Composable fun OverlayAccess(options:Boolean) {
    val c=LocalContext.current
    val enabled=remember(LocalTimeNow.current){Settings.canDrawOverlays(c)}
    val s=Store.s
    Panel {
        if(!options){
        Tag("Required · display over other apps")
        Px(if(enabled)"Overlay allowed" else "Overlay required",21,bold=true)
        Copy("Show a small, swipeable pill over the app you're using. It displays quarter marks, the final 30 seconds and Telly's arrival. Touches outside the pill go to your app.")
        if(!enabled)Copy(if(notices(c))"Telly can’t appear over apps. Android notifications can still alert you." else "Telly can’t appear over apps, and Android notifications are off.")
        AssistedButton(4,enabled)
        ManualButton(if(enabled)"Review overlay access" else "Allow display over apps",false,enabled){
            runCatching{c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:${c.packageName}")))}
                .onFailure{msg("Open Special app access in Android Settings.")}
        }
        }
        if(options){
            Tag("Timers and reminders")
            SwitchRow("Live usage notification",s.liveUsage){v->Store.edit{it.copy(liveUsage=v)}}
            SwitchRow("Quarter popups",s.quarters){v->Store.edit{it.copy(quarters=v)}}
            Copy("The 30-second wrap-up stays on. Shared limits use the group's total.")
            if(s.quarters && s.apps().isNotEmpty()){
                var expanded by remember{mutableStateOf(false)}
                Action(if(expanded)"Done" else "Choose apps",primary=false,small=true){expanded=!expanded}
                if(expanded)s.apps().sortedBy{label(it)}.forEach{pkg->
                    SwitchRow(label(pkg),pkg !in s.mutedApps){v->Store.edit{it.copy(mutedApps=if(v)it.mutedApps-pkg else it.mutedApps+pkg)}}
                }
            }
        }
    }
}

private fun quarterText(q:Int)=when(q){
    1->"1/4 through. Still here?"
    2->"Halfway. Telly is watching."
    3->"3/4. Wrap-up soon."
    else->""
}
private class OverlayPill(val service:Context,val dance:Boolean=false,val close:()->Unit):View(service){
    val dp=resources.displayMetrics.density
    val face=service.assets.open(if(dance)"dance_dark.png" else "greet_dark.png").use{BitmapFactory.decodeStream(it)}
    val font=service.resources.getFont(R.font.teletext_regular)
    val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=font}
    val sprite=Paint().apply{isFilterBitmap=false}
    val src=Rect()
    val dst=RectF()
    var title=""
    var detail=""
    var q=0
    var sec=0
    var lastSec=0
    var born=0L
    var changed=0L
    var numbered=0L
    var greeting=false
    var downX=0f
    var downY=0f
    var lastTick=0
    var lastProgress=0
    fun bind(pkg:String,quarter:Int,seconds:Int,arrive:Boolean){
        val t=SystemClock.uptimeMillis()
        if(q!=quarter || !isAttachedToWindow){lastProgress=if(isAttachedToWindow)q else 0;q=quarter;changed=t}
        if(seconds!=sec){
            lastSec=sec;sec=seconds;numbered=t
            if(seconds in 1..5 && lastTick!=seconds){
                lastTick=seconds
                if(!Store.s.reduced && Store.s.haptics && android.animation.ValueAnimator.areAnimatorsEnabled())performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        title=label(pkg).take(16)
        greeting=arrive
        contentDescription=if(arrive)"Time. $title" else "$title ${quarterText(q)} ${if(sec>0)"${sec}s to wrap up" else ""}"
        invalidate()
    }
    fun enter(){
        born=SystemClock.uptimeMillis()
        animate().cancel()
        translationX=0f
        val live=!Store.s.reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
        translationY=if(live)-95*dp else 0f
        scaleX=if(live && greeting).4f else 1f
        scaleY=scaleX
        if(live){
            animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(1.05f)).start()
            if(greeting && Store.s.haptics)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(greeting)return true
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{downX=e.rawX;downY=e.rawY}
            MotionEvent.ACTION_MOVE->if(!Store.s.reduced){translationX=e.rawX-downX;translationY=min(0f,e.rawY-downY)}
            MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                if(abs(e.rawX-downX)>38*dp || downY-e.rawY>22*dp)close()
                else {translationX=0f;translationY=0f}
            }
        }
        return true
    }
    override fun onDraw(c:Canvas){
        val t=SystemClock.uptimeMillis()
        val live=!Store.s.reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
        val w=width/dp
        val h=height/dp
        c.scale(dp,dp)
        ink.style=Paint.Style.FILL
        ink.color=0xff0c0c0c.toInt()
        c.drawRoundRect(0f,0f,w,h,24f,24f,ink)
        ink.style=Paint.Style.STROKE
        ink.strokeWidth=1f
        ink.color=0xff666666.toInt()
        c.drawRoundRect(.5f,.5f,w-.5f,h-.5f,24f,24f,ink)
        ink.style=Paint.Style.FILL
        val frame=if(live)(((t-born)/83)%(face.height/48)).toInt() else 0
        src.set(0,frame*48,48,frame*48+48)
        val r=if(greeting)37f else 25f
        dst.set(6f,h/2-r,6+2*r,h/2+r)
        c.drawBitmap(face,src,dst,sprite)
        val x=if(greeting)86f else 62f
        ink.color=Color.WHITE
        ink.textSize=if(greeting)22f else 16f
        val y=if(greeting)34f else if(sec>0 && q>0)20f else 23f
        c.drawText(title,x,y,ink)
        if(dance){
            ink.textSize=16f
            c.drawText(detail,x,46f,ink)
        }
        if(greeting){ink.textSize=19f;c.drawText("Time.",x,57f,ink)}
        if(q>0){
            ink.color=0xffdedede.toInt()
            ink.textSize=13.7f
            c.drawText(quarterText(q),x,y+17f,ink)
            val a=if(live)((t-changed)/420f).coerceIn(0f,1f) else 1f
            val progress=lastProgress+(q-lastProgress)*a
            val cell=(w-x-18)/20
            for(i in 0 until 20){
                ink.color=if(i<progress*5)Color.WHITE else 0xff404040.toInt()
                c.drawRect(x+i*cell,y+24,x+(i+1)*cell-1.6f,y+27,ink)
            }
        }
        if(sec>0){
            val baseline=if(q>0)h-10f else 46f
            val f=if(live && lastSec>0)((t-numbered)/210f).coerceIn(0f,1f) else 1f
            ink.textSize=17f
            ink.color=Color.WHITE
            c.drawText("s to wrap up",x+22,baseline,ink)
            c.save()
            c.scale(1f,abs(f*2-1),x,baseline-6)
            c.drawText((if(f<.5f)lastSec else sec).toString(),x,baseline,ink)
            c.restore()
        }
        if(live)postInvalidateDelayed(if(t-numbered<230 || t-changed<430)16 else 83)
    }
}
class HeadsUp(private val g:Guard) {
    private val manager=g.getSystemService(WindowManager::class.java)
    private val notifications=g.getSystemService(NotificationManager::class.java)
    private val view=OverlayPill(g){dismiss()}
    private var pkg=""
    private var quarter=0
    private var until=0L
    private var hideTimer=false
    private var signature=""
    private var attached=false
    private var fallback=false
    private var height=0
    private val dp=g.resources.displayMetrics.density
    private fun detach(){
        if(attached)runCatching{manager.removeViewImmediate(view)}
        attached=false
        if(fallback)notifications.cancel(89)
        fallback=false;signature=""
    }
    fun clear(){
        LiveTimers.leave()
        detach()
        pkg="";quarter=0;until=0;hideTimer=false
    }
    private fun dismiss(){
        if(view.sec>0)hideTimer=true
        quarter=0;until=0
        detach()
    }
    fun update(p:String,s:State,totals:Map<String,Long>,t:Long){
        if(p!=pkg){clear();pkg=p}
        val rule=s.effective(t).filter{p in it.apps}.minByOrNull{it.minutes*MIN-it.used(totals)}?:return clear()
        val used=rule.used(totals)
        LiveTimers.limited(p,s,rule,used,t)
        if(s.passes.any{p in it.apps && it.remaining(t)>0})return clear()
        val mark=threshold(used,rule.minutes)
        if(mark.seconds<=0 || s.emergency.active(t))return clear()
        if(mark.quarter>0 && (s.milestoneDay!=day(t).toString() || (s.milestones[p]?:0)<mark.quarter)){
            if(s.crossing(p,t,mark.quarter) && used-mark.quarter*rule.minutes*MIN/4<3500){
                quarter=mark.quarter
                until=t+3500
            }
            Store.put(s.seen(p,t,mark.quarter),false)
        }
        if(t>=until || !s.quarters || p in s.mutedApps)quarter=0
        val sec=if(mark.seconds<=30 && !hideTimer)mark.seconds else 0
        if(quarter==0 && sec==0){detach();return}
        show(p,quarter,sec,false)
    }
    fun hello(p:String):Boolean{
        clear()
        pkg=p
        if(!Settings.canDrawOverlays(g))return false
        return show(p,0,0,true)
    }
    private fun show(p:String,q:Int,sec:Int,arrive:Boolean):Boolean{
        val draw=Settings.canDrawOverlays(g)
        val key="$p/$q/$sec/$arrive/$draw"
        if(key==signature)return attached
        signature=key
        val h=if(arrive)76 else if(q>0 && sec>0)82 else 62
        val w=if(arrive)232 else 278
        val params=WindowManager.LayoutParams(min((w*dp).toInt(),g.resources.displayMetrics.widthPixels-(20*dp).toInt()),(h*dp).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT).apply{
                gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y=(if(arrive)94*dp else 29*dp).toInt()
            }
        if(draw){
            val ok=runCatching{
                view.bind(p,q,sec,arrive)
                if(!attached){
                    manager.addView(view,params)
                    attached=true
                    view.enter()
                }else if(h!=height)manager.updateViewLayout(view,params)
                height=h
            }.isSuccess
            if(ok){if(fallback)notifications.cancel(89);fallback=false;return true}
        }
        if(attached)detach()
        if(arrive || !notices(g))return false
        val text=if(q>0)quarterText(q) else "Wrap up soon."
        val notice=NotificationCompat.Builder(g,"gate").setSmallIcon(R.drawable.door).setContentTitle(label(p)+" · "+text)
            .setContentText(if(sec>0)"${sec}s to wrap up" else "${q*25}% used").setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setTimeoutAfter(if(sec>0)2200 else 3500).setProgress(if(q>0)4 else 0,q,false)
        if(sec>0)notice.setWhen(now()+sec*1000).setUsesChronometer(true).setChronometerCountDown(true)
        runCatching{notifications.notify(89,notice.build());fallback=true}
        return false
    }
}
object PassPopup{
    private var dismiss:(()->Unit)?=null
    fun show(name:String,length:String,until:Long){
        dismiss?.invoke()
        val c=Store.app
        val details="$length · until ${clock(until)}"
        fun fallback()=msg("$name · $details")
        if(!Settings.canDrawOverlays(c)){fallback();return}
        val wm=c.getSystemService(WindowManager::class.java)
        val dp=c.resources.displayMetrics.density
        lateinit var pill:OverlayPill
        fun close(){
            if(pill.isAttachedToWindow)runCatching{wm.removeViewImmediate(pill)}
            dismiss=null
        }
        runCatching{
            pill=OverlayPill(c,true){close()}
            pill.title=name.take(22)
            pill.detail=details
            pill.contentDescription="$name · $details"
            val params=WindowManager.LayoutParams(min((310*dp).toInt(),c.resources.displayMetrics.widthPixels-(16*dp).toInt()),(65*dp).toInt(),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT).apply{
                gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y=(34*dp).toInt()
            }
            wm.addView(pill,params)
            pill.enter()
            dismiss={close()}
            pill.postDelayed({close()},3100)
        }.onFailure{fallback()}
    }
}
