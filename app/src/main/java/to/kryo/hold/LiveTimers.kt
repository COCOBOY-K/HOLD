package to.kryo.hold

import android.app.*
import android.content.*
import android.os.*
import androidx.core.app.NotificationCompat
import java.time.YearMonth

class TimerAction:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val t=now()
        val began=intent.getLongExtra("began",-1)
        val pkg=intent.getStringExtra("pkg")
        when(intent.action){
            "end"->{
                val a=Store.s.passes.find{it.pkg==pkg && it.began==began}
                if(a!=null)Store.finishPass(a)
                else context.getSystemService(NotificationManager::class.java).cancel("hold.pass.$pkg.$began",91)
            }
            "pause"->if(Store.s.emergency.started==began && Store.s.emergency.active(t))Store.edit{it.emergencyToggle(t)}
        }
        Guard.live?.check()
    }
}
object LiveTimers{
    private val c get()=Store.app
    private val manager get()=c.getSystemService(NotificationManager::class.java)
    private val handler=Handler(Looper.getMainLooper())
    private val posted=mutableMapOf<String,Long>()
    private const val usage="hold.usage"
    private const val number=91
    private val refresh=object:Runnable{
        override fun run(){
            val s=Store.s
            val v=s.tick(now())
            if(s!=v){Store.put(v);Guard.live?.check()}else passes(s)
        }
    }
    fun init(){
        manager.createNotificationChannel(NotificationChannel("live","Live timers",NotificationManager.IMPORTANCE_DEFAULT).apply{
            setSound(null,null)
            enableVibration(false)
            setShowBadge(false)
        })
        manager.activeNotifications.filter{it.id==number && it.tag!=null}.forEach{manager.cancel(it.tag,number)}
    }
    private fun clear(key:String){
        if(posted.remove(key)!=null)manager.cancel(key,number)
    }
    fun remove(a:Access){
        val key="hold.pass.${a.pkg}.${a.began}"
        posted.remove(key)
        manager.cancel(key,number)
    }
    fun leave()=clear(usage)
    private fun post(key:String,title:String,line:String,until:Long,value:Long,total:Long,command:String="",pkg:String="",began:Long=0,paused:Boolean=false){
        val time=SystemClock.elapsedRealtime()
        if(command!="end" && time-(posted[key]?:-1001L)<1000L)return
        val remain=if(paused)value else until-now()
        if(remain<=0 || !notices(c)){clear(key);return}
        val builder=NotificationCompat.Builder(c,"live").setSmallIcon(R.drawable.door).setContentTitle(title).setContentText(line)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setWhen(until).setShowWhen(!paused).setUsesChronometer(!paused).setChronometerCountDown(!paused)
            .setContentIntent(mainPending(c)).setProgress(1000,(value.coerceIn(0L,total)*1000/total.coerceAtLeast(1)).toInt(),false)
            .setTimeoutAfter(if(paused)0L else if(key==usage)minOf(4200L,remain) else remain)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
        if(Build.VERSION.SDK_INT>=36)builder.setRequestPromotedOngoing(true)
        if(command!=""){
            val action=Intent(c,TimerAction::class.java).setData(android.net.Uri.parse("hold://timer/$key")).setAction(command).putExtra("pkg",pkg).putExtra("began",began)
            val pi=PendingIntent.getBroadcast(c,key.hashCode(),action,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(R.drawable.door,if(command=="end")"End Pass now" else "Pause Emergency Pass",pi)
        }
        runCatching{manager.notify(key,number,builder.build());posted[key]=time}
    }
    fun passes(s:State){
        handler.removeCallbacks(refresh)
        val t=now()
        val active=mutableSetOf<String>()
        val e=s.emergency
        for(p in s.passes)if(p.remaining(t)>0){
            val key="hold.pass.${p.pkg}.${p.began}"
            active.add(key)
            post(key,if(p.videoMs>0)"${label(p.pkg)} - Video ${left(p.videoMs)} + 2:00" else "${label(p.pkg)} - ${p.minutes} min Pass",if(p.frozen!=null)"Paused - ${left(p.frozen)} left" else "Pass active",p.until,p.remaining(t),p.minutes*MIN,"end",p.pkg,p.began,p.frozen!=null)
        }
        if(e.active(t)){
            val end=minOf(t+e.balance(t),start(YearMonth.from(local(t)).plusMonths(1).atDay(1)))
            active.add("hold.emergency")
            post("hold.emergency","Emergency Pass","Pause to keep unused time",end,end-t,DAY,"pause",began=e.started!!)
        }
        posted.keys.toList().filter{it!=usage && it !in active}.forEach{clear(it)}
        if(active.isNotEmpty())handler.postDelayed(refresh,1000L)
        if(!s.liveUsage || e.active(t))leave()
    }
    fun limited(pkg:String,s:State,rule:Limit,used:Long,t:Long){
        val total=rule.minutes*MIN
        if(!s.liveUsage || used>=total || s.emergency.active(t) || s.passes.any{pkg in it.apps && it.remaining(t)>0})return leave()
        val bars="${used*100/total}% used"
        val title=if(rule.apps.size>1)"${label(pkg)} - ${rule.title}" else label(pkg)
        post(usage,"$title - remaining","$bars   ${left(used)} / ${left(total)}${if(rule.apps.size>1)" shared" else ""}",t+total-used,used,total)
    }
}
