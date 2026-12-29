package to.kryo.hold

import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

class SetupService:ISetup.Stub(){
    override fun destroy(){kotlin.system.exitProcess(0)}
    private fun command(vararg args:String):String{
        val p=ProcessBuilder(*args).redirectErrorStream(true).start()
        if(!p.waitFor(4,TimeUnit.SECONDS)){p.destroyForcibly();error("Timeout")}
        check(p.exitValue()==0)
        return p.inputStream.bufferedReader().use{it.readText().trim()}
    }
    override fun grant(step:Int,user:Int):Boolean=runCatching{
        require(user==Binder.getCallingUid()/100000)
        val pkg="to.kryo.hold"
        val u=user.toString()
        when(step){
            0,4->command("/system/bin/cmd","appops","set","--user",u,pkg,if(step==0)"GET_USAGE_STATS" else "SYSTEM_ALERT_WINDOW","allow")
            2->command("/system/bin/pm","grant","--user",u,pkg,"android.permission.POST_NOTIFICATIONS")
            5->command("/system/bin/cmd","notification","allow_listener",ComponentName(pkg,"$pkg.MediaAccess").flattenToString(),u)
            3->command("/system/bin/cmd","deviceidle","whitelist","+$pkg")
            1->{
                fun secure(vararg args:String)=command("/system/bin/settings","--user",u,args.first(),"secure",*args.drop(1).toTypedArray())
                val name="enabled_accessibility_services"
                val current=secure("get",name)
                val entries=current.split(':').filter{it!="null" && it.isNotBlank()}
                require(entries.all{ComponentName.unflattenFromString(it)!=null})
                val guard=ComponentName(pkg,"$pkg.Guard")
                if(entries.none{ComponentName.unflattenFromString(it)==guard}){
                    check(secure("get",name)==current)
                    secure("put",name,(entries+guard.flattenToString()).joinToString(":"))
                }
                if(secure("get","accessibility_enabled")!="1")secure("put","accessibility_enabled","1")
            }
            else->error("Unsupported")
        }
        true
    }.getOrDefault(false)
}

private val setupSteps=listOf(0,1,4,2,5,3)
fun missingRequired()=requiredMask(AccessPath.verify(4),AccessPath.verify(2))

object AccessPath{
    var pending by mutableIntStateOf(-1)
        private set
    var feedback by mutableStateOf("")
    val checklist=mutableStateMapOf<Int,String>()

    fun online()=runCatching{Shizuku.pingBinder() && !Shizuku.isPreV11()}.getOrDefault(false)
    fun allowed()=online() && runCatching{Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED}.getOrDefault(false)
    fun verify(n:Int)=when(n){
        0->usagePermission(Store.app)
        1->Guard.live!=null && Store.s.disclosure
        2->notices(Store.app)
        3->Store.app.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(Store.app.packageName)
        4->Settings.canDrawOverlays(Store.app)
        5->mediaAllowed(Store.app)
        else->false
    }

    fun grant(n:Int)=run(listOf(n))
    fun grantAll()=run(setupSteps)

    private fun run(steps:List<Int>){
        if(pending!=-1 || !allowed())return
        if(1 in steps)Store.edit{it.copy(disclosure=true)}
        pending=steps.first()
        feedback=""
        checklist.clear()
        Store.scope.launch{
            val args=Shizuku.UserServiceArgs(ComponentName(Store.app,SetupService::class.java))
                .daemon(false).processNameSuffix("setup").version(9)
            val bound=CompletableDeferred<ISetup>()
            val conn=object:ServiceConnection{
                override fun onServiceConnected(name:ComponentName,binder:IBinder){bound.complete(ISetup.Stub.asInterface(binder))}
                override fun onServiceDisconnected(name:ComponentName){bound.cancel()}
            }
            try{
                if(steps.any{!verify(it)}){
                    Shizuku.bindUserService(args,conn)
                    val service=withTimeout(6500){bound.await()}
                    for(step in steps){
                        pending=step
                        if(!verify(step)){
                            val accepted=withContext(Dispatchers.IO){
                                runCatching{service.grant(step,android.os.Process.myUid()/100000)}.getOrDefault(false)
                            }
                            if(accepted)withTimeoutOrNull(4000){while(!verify(step))delay(200)}
                        }
                        checklist[step]=if(verify(step))"Granted" else "Needs manual setup"
                    }
                }
            }catch(_:Exception){
                feedback="Shizuku interrupted setup. Review the permissions below."
            }finally{
                runCatching{Shizuku.unbindUserService(args,conn,true)}
                steps.forEach{checklist[it]=if(verify(it))"Granted" else "Needs manual setup"}
                pending=-1
            }
        }
    }
}

@Composable fun PermissionSetup(activity:MainActivity,continueSetup:((Int)->Unit)?=null){
    LocalTimeNow.current
    var walkthrough by rememberSaveable{mutableStateOf(false)}
    var showChecklist by rememberSaveable{mutableStateOf(false)}
    var consent by remember{mutableStateOf(false)}
    var requestingAuto by rememberSaveable{mutableStateOf(false)}
    var warning by remember{mutableStateOf(false)}
    val missing=missingRequired()
    val online=AccessPath.online()
    val allowed=AccessPath.allowed()
    fun auto(){
        AccessPath.grantAll()
        showChecklist=true
    }
    fun request(autoAfter:Boolean){
        requestingAuto=autoAfter
        runCatching{Shizuku.requestPermission(217)}.onFailure{
            requestingAuto=false
            AccessPath.feedback="Couldn’t open Shizuku. Use the manual permission buttons."
            walkthrough=true
        }
    }
    DisposableEffect(Unit){
        val listener=Shizuku.OnRequestPermissionResultListener{code,result->
            if(code==217){
                val start=requestingAuto
                requestingAuto=false
                if(result==PackageManager.PERMISSION_GRANTED){
                    if(start)auto()
                }else{
                    AccessPath.feedback="Shizuku access was declined. You can set permissions manually."
                    walkthrough=true
                }
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        onDispose{Shizuku.removeRequestPermissionResultListener(listener)}
    }
    Copy("Shizuku can grant access in one go. You can also review each permission and open Android Settings.")
    Wide("Set it up for me",enabled=AccessPath.pending<0){
        if(!online){
            AccessPath.feedback="Start Shizuku to use automatic setup. Manual steps are available below."
            walkthrough=true
        }else consent=true
    }
    Wide("Walk me through",false){walkthrough=true}
    Copy("Live alerts need notifications. One-video detection also needs notification access. Android can expose all notifications. I use media sessions and ignore messages.")
    if(AccessPath.feedback.isNotBlank())Copy(AccessPath.feedback)
    if(walkthrough){
        if(online && !allowed)Wide("Authorise Shizuku",false){request(false)}
        setupSteps.forEach{n->if(n==4)OverlayAccess(false) else Permission(activity,n)}
    }
    if(continueSetup!=null){
        if(missing==0)Wide("Continue"){if(missingRequired()==0)continueSetup(0) else warning=true}
        else {
            Copy("Overlay and notifications are required. Open Walk me through to grant them.")
            Wide("Continue without it",false){warning=true}
        }
    }
    if(consent)Confirm("Set up permissions?",activity.getString(R.string.disclosure)+
        "\n\nShizuku will also try Usage Access, display over other apps, notifications, notification access for media sessions and a battery optimisation exemption.",
        "I agree · set it up",{consent=false}){
        consent=false
        if(AccessPath.allowed())auto() else request(true)
    }
    if(warning && continueSetup!=null)Confirm("Skip required permissions?",
        buildList{
            if((missing and 1)!=0)add("Without overlay, I can’t show popups, the countdown or Telly over other apps.")
            if((missing and 2)!=0)add("Without notifications, live notifications, update alerts and media detection won’t work.")
        }.joinToString(" "),
        "Continue without it",{warning=false}){warning=false;continueSetup(missingRequired())}
    if(showChecklist){
        val running=AccessPath.pending>=0
        val success=!running && setupSteps.all{AccessPath.verify(it)}
        LaunchedEffect(success){
            if(success){
                delay(if(Store.s.reduced)250 else 650)
                if(setupSteps.all{AccessPath.verify(it)}){
                    showChecklist=false
                    continueSetup?.invoke(0)
                }
            }
        }
        Dialog(onDismissRequest={if(!running)showChecklist=false},
            properties=DialogProperties(dismissOnBackPress=!running,dismissOnClickOutside=false,usePlatformDefaultWidth=false)){
            Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)){
                Telly(if(running)"think" else "greet",110)
                Px(if(running)"Telly is working hard to set everything up for you" else if(success)"You’re all set." else "Setup results",27,bold=true)
                setupSteps.forEach{n->
                    val granted=AccessPath.verify(n)
                    Panel{
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            Px(permissionNames[n],18,modifier=Modifier.weight(1f))
                            if(granted)Box(Modifier.size(24.dp).background(fg,tagShape),contentAlignment=androidx.compose.ui.Alignment.Center){CheckPixel(true)}
                        }
                        Copy(when{
                            granted->"Granted"
                            n==AccessPath.pending->"Checking…"
                            n in AccessPath.checklist || !running->"Needs manual setup"
                            else->"Waiting"
                        })
                        if(!granted && !running)ManualPermission(activity,n,false)
                    }
                }
                if(!running && !success)Wide("Review remaining steps"){showChecklist=false}
            }
        }
    }
}

@Composable fun AssistedButton(n:Int,enabled:Boolean){
    LocalTimeNow.current
    if(!enabled && AccessPath.allowed()){
        Wide(if(AccessPath.pending==n)"Checking Android…" else if(n==1)"I agree · enable with Shizuku" else "Grant with Shizuku",enabled=AccessPath.pending<0){
            AccessPath.grant(n)
        }
    }
}

@Composable fun ManualButton(text:String,primary:Boolean,review:Boolean,action:()->Unit){
    var show by remember{mutableStateOf(false)}
    Wide(text,primary){if(review)action() else show=true}
    if(show)Dialog(onDismissRequest={show=false}){
        Column(Modifier.background(Color(0xff9f1629),cardShape).verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Px("Android may restrict this APK",25,Color.White,true)
            Copy("If Android blocks a setting, open Settings → Apps → HOLD// → ⋮ → Allow restricted settings. Only allow it if you trust this APK. Then return here and try again.",color=Color.White)
            Wide("Continue"){show=false;action()}
            Wide("Cancel",false){show=false}
        }
    }
}
