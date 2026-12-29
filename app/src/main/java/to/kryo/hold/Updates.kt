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
    var checking by mutableStateOf(false)
        private set
    var manualError by mutableStateOf(false)
        private set
    private const val releases="https://github.com/$repo/releases"
    private fun pageNotes(tag:String):String{
        val conn=URL("$releases/tag/$tag").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout=5000
        conn.readTimeout=7000
        conn.setRequestProperty("User-Agent","HOLD-Android/${BuildConfig.VERSION_NAME}")
        try{
            val html=conn.inputStream.bufferedReader().use{it.readText()}
            val body=html.substringAfter("data-test-selector=\"body-content\"","")
                .substringAfter('>',"").substringBefore("</div>").take(24000)
            val summary=html.substringAfter("property=\"og:description\" content=\"","").substringBefore('"')
            return android.text.Html.fromHtml(body.ifBlank{summary},android.text.Html.FROM_HTML_MODE_COMPACT)
                .toString().trim().take(8000)
        }finally{conn.disconnect()}
    }
    private fun request(url:String,redirect:Boolean=false):JSONObject{
        val conn=URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout=8500
        conn.readTimeout=12000
        conn.useCaches=false
        conn.instanceFollowRedirects=!redirect
        conn.setRequestProperty("User-Agent","HOLD-Android/${BuildConfig.VERSION_NAME}")
        conn.setRequestProperty("Cache-Control","no-cache")
        try{
            if(redirect){
                require(conn.responseCode in 301..308)
                val location=URL(URL(url),conn.getHeaderField("Location")).toString()
                require(location.startsWith("$releases/tag/",true))
                val tag=location.substringAfterLast('/')
                require(parts(tag)!=null)
                val notes=if(newer(tag))runCatching{pageNotes(tag)}.getOrDefault("") else ""
                return JSONObject().put("tag_name",tag).put("fallback",true).put("body",notes)
            }
            conn.setRequestProperty("Accept","application/vnd.github+json")
            require(conn.responseCode==200)
            val json=JSONObject(conn.inputStream.bufferedReader().use{it.readText()})
            require(parts(json.getString("tag_name"))!=null)
            return json
        }finally{conn.disconnect()}
    }
    private fun update(json:JSONObject,manualCheck:Boolean=false):Update?{
        val tag=json.getString("tag_name")
        if(!newer(tag))return null
        val assets=json.optJSONArray("assets")
        val prefix="$releases/download/$tag/"
        val notes=json.optString("body").take(8000)
        if(assets!=null)for(i in 0 until assets.length()){
            val link=assets.optJSONObject(i)?.optString("browser_download_url")?:continue
            if(link.startsWith(prefix,true) && link.endsWith(".apk",true))
                return Update(tag.removePrefix("v"),notes,link)
        }
        // Manual checks can open the release notes even before an APK is attached.
        if(!manualCheck && !json.optBoolean("fallback"))return null
        return Update(tag.removePrefix("v"),notes,"$releases/tag/$tag")
    }
    suspend fun check(force:Boolean=false)=lock.withLock{
        if(!force && !automatic)return@withLock
        if(!force && now()-prefs.getLong("success",0) in 0 until DAY){
            if(latest==null)latest=runCatching{update(JSONObject(prefs.getString("release","").orEmpty()))}.getOrNull()
            latest?.let{runCatching{notify(it)}}
            return@withLock
        }
        if(!force && now()-prefs.getLong("attempt",0) in 0 until 15*MIN)return@withLock
        prefs.edit().putLong("attempt",now()).apply()
        checking=true
        if(force){manualError=false;checkedTag=""}
        try{
            val json=withContext(Dispatchers.IO){
                try{request("https://api.github.com/repos/$repo/releases/latest")}
                catch(e:Exception){
                    ensureActive()
                    request("$releases/latest",true)
                }
            }
            val tag=json.getString("tag_name")
            if(force){
                checkedTag=tag
                manual=update(json,true)
                if(!newer(tag))msg("You’re up to date")
            }
            if(!automatic)return@withLock
            val available=update(json)
            latest=available
            prefs.edit().putLong("success",now()).putString("release",if(available==null)"" else json.toString()).apply()
            runCatching{if(available==null)cancelNotice() else notify(available)}
        }catch(e:CancellationException){throw e}
        catch(_:Exception){if(force)manualError=true}
        finally{checking=false}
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
