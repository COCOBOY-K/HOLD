package to.kryo.hold

import android.app.*
import android.app.job.*
import android.content.*
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.*
import org.json.JSONObject
import java.net.URL

private fun parts(v:String):List<Int>?{
    return v.removePrefix("v").split('.').takeIf{it.size in 2..6}
    ?.map{it.toIntOrNull()?.takeIf{n->n>=0}?:return null}
}
internal fun newer(v:String):Boolean{
    val candidate=parts(v)?:return false
    val current=parts(BuildConfig.VERSION_NAME)?:return false
    for(i in 0 until maxOf(candidate.size,current.size)){
        val order=(candidate.getOrElse(i){0}).compareTo(current.getOrElse(i){0})
        if(order!=0)return order>0
    }
    return false
}
data class Update(val version:String,val notes:String,val apk:String)
object Updates{
    private const val repo="COCOBOY-K/HOLD"
    private const val jobId=6106
    private val lock=Mutex()
    private val prefs get()=Store.app.getSharedPreferences("updates",Context.MODE_PRIVATE)
    var latest by mutableStateOf<Update?>(null)
        private set
    var automatic by mutableStateOf(prefs.getBoolean("automatic",true))
        private set
    var checkedTag by mutableStateOf("")
        private set
    var manual by mutableStateOf<Update?>(null)
    private fun cancelNotice()=Store.app.getSystemService(NotificationManager::class.java).cancel("updates",jobId)
    fun enable(value:Boolean){
        automatic=value
        prefs.edit().putBoolean("automatic",value).apply()
        schedule(Store.app)
        if(!value){
            latest=null
            cancelNotice()
        }else Store.scope.launch{check()}
    }
    fun schedule(c:Context){
        runCatching { 
        val scheduler=c.getSystemService(JobScheduler::class.java)
        if(!automatic){scheduler.cancel(jobId);return@runCatching}
        if(scheduler.getPendingJob(jobId)==null){
            scheduler.schedule(JobInfo.Builder(jobId,ComponentName(c,UpdateJob::class.java))
                .setPeriodic(DAY).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        }
    }
    }
    private fun update(json:JSONObject):Update?{
        val tag=json.getString("tag_name")
        if(!newer(tag))return null
        val assets=json.getJSONArray("assets")
        val prefix="https://github.com/$repo/releases/download/$tag/"
        for(i in 0 until assets.length()){
            val link=assets.getJSONObject(i).optString("browser_download_url")
            if(link.startsWith(prefix,true) && link.endsWith(".apk",true))
                return Update(tag.removePrefix("v"),json.optString("body").take(8000),link)
        }
        return null
    }
    suspend fun check(force:Boolean=false)=lock.withLock{
        if(!force && !automatic)return@withLock
        if(!force && latest==null)latest=runCatching{update(JSONObject(prefs.getString("release","").orEmpty()))}.getOrNull()
        if(!force && now()-prefs.getLong("checked",0) in 0 until DAY){
            latest?.let{runCatching{notify(it)}}
            return@withLock
        }
        prefs.edit().putLong("checked",now()).apply()
        try{
            val json=withContext(Dispatchers.IO){
                val conn=URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as java.net.HttpURLConnection
                conn.connectTimeout=6000
                conn.readTimeout=6000
                conn.setRequestProperty("Accept","application/vnd.github+json")
                try{JSONObject(conn.inputStream.bufferedReader().use{it.readText()})}finally{conn.disconnect()}
            }
            val available=update(json)
            if(force){manual=available;checkedTag=json.getString("tag_name")}
            if(!automatic){
                if(force && available==null)msg("You’re up to date")
                return@withLock
            }
            latest=available
            prefs.edit().putString("release",if(available==null)"" else json.toString()).apply()
            if(available==null && force)msg("You’re up to date - $repo ${json.optString("tag_name")}")
            if(available!=null)notify(available)
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(force)msg("Couldn’t check for updates.")}
    }
    private fun notify(update:Update){
        val c=Store.app
        if(!automatic || prefs.getLong("snooze_${update.version}",0)>now() || !notices(c) || prefs.getString("notified","")==update.version)return
        val manager=c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("updates","App updates",NotificationManager.IMPORTANCE_DEFAULT))
        val intent=Intent(Intent.ACTION_VIEW,Uri.parse(update.apk))
        val open=PendingIntent.getActivity(c,6106,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify("updates",6106,Notification.Builder(c,"updates").setSmallIcon(R.drawable.door)
            .setContentTitle("HOLD// update available").setContentText("Version ${update.version}").setContentIntent(open).setAutoCancel(true).build())
        prefs.edit().putString("notified",update.version).apply()
    }
    fun claim(update:Update):Boolean{
        val key=update.version
        val today=day(now()).toString()
        if(prefs.getLong("snooze_$key",0)>now() || prefs.getString("seen_$key","")==today)return false
        prefs.edit().putString("seen_$key",today).apply()
        return true
    }
    fun later(update:Update){if(latest?.version==update.version)cancelNotice();prefs.edit().putLong("snooze_${update.version}",now()+3*DAY).apply()}
}
class UpdateJob:JobService(){
    private var running:Job?=null
    override fun onStartJob(params:JobParameters):Boolean{
        running=Store.scope.launch{yield();try{Updates.check()}finally{if(isActive)jobFinished(params,false)}}
        return true
    }
    override fun onStopJob(params:JobParameters?):Boolean{running?.cancel();return true}
}
@Composable fun UpdateDialog(update:Update,close:()->Unit){
    val c=androidx.compose.ui.platform.LocalContext.current
    fun later(){Updates.later(update);close()}
    Dialog(onDismissRequest={later()}){
        Panel{
            Px("HOLD// ${update.version} is available",25,bold=true)
            Copy(update.notes.ifBlank{"A new release is ready."},Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()))
            Wide("Update"){
                runCatching{c.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(update.apk)))}
                close()
            }
            Wide("Later",false){later()}
        }
    }
}
