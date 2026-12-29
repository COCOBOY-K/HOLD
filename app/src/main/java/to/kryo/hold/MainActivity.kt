package to.kryo.hold

import android.Manifest
import android.app.ActivityManager
import android.content.*
import android.content.res.Configuration
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.*

fun msg(text:String)=Toast.makeText(Store.app,text,Toast.LENGTH_SHORT).show()
class MainActivity:ComponentActivity() {
    private val request=registerForActivityResult(ActivityResultContracts.RequestPermission()){}
    private var seen=false
    private var splash by mutableStateOf(false)
    private var stopped=false
    private var external=false
    override fun onStart(){
        super.onStart()
        if(stopped && !external && Store.gate==null && !Store.s.reduced)splash=true
        stopped=false
        external=false
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val defaultCutoutMode=if(Build.VERSION.SDK_INT>=28)window.attributes.layoutInDisplayCutoutMode else 0
        applyIntent(intent)
        splash=savedInstanceState==null && Store.gate==null && !Store.s.reduced && (intent.action==Intent.ACTION_MAIN || !Store.s.ready)
        setContent{
            val s=Store.s
            val dark=when(s.theme){"Dark"->true;"Light"->false;else -> isSystemInDarkTheme()}
            val gate=Store.gate
            var t by remember{mutableLongStateOf(now())}
            var bootRevealing by remember(splash){mutableStateOf(false)}
            var updatePrompt by remember{mutableStateOf<Update?>(null)}
            val available=Updates.latest

            var showWhatsNew by rememberSaveable{mutableStateOf(false)}
            LaunchedEffect(splash,gate,Store.visible){
                if(!Store.visible || splash || gate!=null)return@LaunchedEffect
                val prefs=getSharedPreferences("release_notes",MODE_PRIVATE)
                val previous=prefs.getInt("last_seen_version",0)
                if(BuildConfig.VERSION_CODE>previous){
                    val installed=packageManager.getPackageInfo(packageName,0)
                    showWhatsNew=previous>0 || installed.lastUpdateTime>installed.firstInstallTime
                    prefs.edit().putInt("last_seen_version",BuildConfig.VERSION_CODE).apply()
                }
            }
            LaunchedEffect(available,splash,gate,Store.visible,Updates.automatic,Updates.manual,showWhatsNew){
                if(!Updates.automatic || available!=updatePrompt)updatePrompt=null
                if(splash || gate!=null || !Store.visible || showWhatsNew)return@LaunchedEffect
                val manual=Updates.manual
                if(manual!=null){
                    Updates.claim(manual)
                    updatePrompt=manual
                }else if(Updates.automatic && available!=null && Updates.claim(available))updatePrompt=available
            }
            LaunchedEffect(gate){if(gate!=null)splash=false}
            LaunchedEffect(Unit){
                while(true){
                    t=now()
                    if(Store.visible) {
                        if(Guard.live==null)Store.put(Store.s.tick(t))
                        Meter.sync()
                    }
                    delay(1000)
                }
            }
            val session=Store.route in listOf("Session","Stop") && gate==null && s.focus!=null
            val black=session || Store.route=="Ready" && gate==null
            val controller=remember{WindowCompat.getInsetsController(window,window.decorView)}
            LaunchedEffect(session){
                if(Build.VERSION.SDK_INT>=28){
                    val params=window.attributes
                    params.layoutInDisplayCutoutMode=when{
                        !session->defaultCutoutMode
                        Build.VERSION.SDK_INT>=30->WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        else->WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                    window.attributes=params
                }
                controller.systemBarsBehavior=if(session)
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                else WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                if(session)controller.hide(WindowInsetsCompat.Type.systemBars())
                else controller.show(WindowInsetsCompat.Type.systemBars())
            }
            SideEffect{
                controller.apply {
                    isAppearanceLightStatusBars=!dark && !black
                    isAppearanceLightNavigationBars=!dark && !black
                }
                if(s.keepOn && session) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if(seen!=(gate!=null)){
                    seen=gate!=null
                    runCatching{getSystemService(ActivityManager::class.java).appTasks.firstOrNull()?.setExcludeFromRecents(seen)}
                }
            }
            HoldTheme(dark || black) {
                CompositionLocalProvider(LocalTimeNow provides t,LocalIntro provides (splash && !bootRevealing && !s.ready)){
                    Box(Modifier.fillMaxSize().background(bg),contentAlignment=Alignment.TopCenter) {
                        when {
                            gate!=null -> key(gate){
                                Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()){
                                    GateScreen(gate,this@MainActivity)
                                }
                            }
                            else -> {
                                Deck(this@MainActivity)
                                if(splash)Boot({bootRevealing=true}){splash=false}
                            }
                        }
                        if(Store.warning.isNotEmpty()){
                            Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal)).background(fg,cardShape).clickable{Store.warning=""}.padding(14.dp)){Copy(Store.warning,color=bg)}
                        }
                    }
                    if(showWhatsNew && gate==null)WhatsNew{showWhatsNew=false}
                    else if(gate==null)updatePrompt?.let{UpdateDialog(it){Updates.manual=null;updatePrompt=null}}
                }
            }
        }
    }
    private fun applyIntent(i:Intent) {
        if(!Store.s.ready)return
        when(i.action) {
            "to.kryo.hold.check" -> {
                val pkg=i.getStringExtra("blocked")?:return
                val b=Store.s.block(pkg,now())?:return
                Store.gate=Gate(pkg,b.cause,b.limit)
            }
            "to.kryo.hold.quick","to.kryo.hold.focus" -> {
                if(i.action?.endsWith("quick")==true && Store.s.focus==null && !Store.s.emergency.active(now())) Store.startFocus(Setup(apps=Store.s.apps()))
                go(if(Store.s.focus==null)"Focus" else "Session")
            }
            "to.kryo.hold.stop"->go(if(Store.s.focus!=null)"Stop" else "Focus")
            "to.kryo.hold.today"->go("Today")
        }
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);applyIntent(intent)}
    override fun onResume(){
        super.onResume()
        Store.scope.launch{Updates.check()}
        Store.visible=true
        Guard.live?.holdForeground()
        Store.refreshApps()
        Store.clockChange()
        Meter.sync(true)
    }
    override fun onPause(){Store.visible=false;super.onPause()}
    override fun onStop(){
        stopped=!isChangingConfigurations && Store.gate==null
        super.onStop()
        if(!isChangingConfigurations && Store.gate!=null && Guard.live?.foreground!=Store.gate?.pkg)Store.gate=null
    }
    fun home() {
        Store.gate?.let{Guard.live?.leaving(it.pkg)}
        Store.gate=null
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun release(pkg:String) {
        Store.gate=null
        if(!openApp(this,pkg)) {msg("This app isn't available.");home()}
    }
    fun settings(n:Int) {
        external=true
        val uri=Uri.parse("package:$packageName")
        val screen=when(n){
            0 -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,uri)
            1 -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            4 -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,uri)
            5 -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            2 -> if(Build.VERSION.SDK_INT>=33 && !notices(this) && !getSharedPreferences("permission",0).getBoolean("asked",false)) {
                getSharedPreferences("permission",0).edit().putBoolean("asked",true).apply()
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            } else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName)
            else -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        runCatching{startActivity(screen)}.onFailure{
            runCatching{startActivity(if(n==0)Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS) else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,uri))}
                .onFailure{msg("Open Android Settings manually.")}
        }
    }
}
val permissionNames=listOf("Usage Access","Accessibility","Notifications · required","Battery optimisation","Display over other apps · required","Notification access · media")
val why=listOf("Counts foreground time so limits include what you've already used today.","","Shows a running timer for Passes and Focus, plus a Check In if Android stops the screen from opening.","Optional. If your phone stops HOLD// in the background, choose All apps, then HOLD// and Don't optimise.","","Android can expose all notifications. I check media sessions for playback, title and duration. I ignore messages. Without access, video Passes use a timer.")
@Composable fun ManualPermission(a:MainActivity,n:Int,enabled:Boolean){
    ManualButton(if(n==1 && !Store.s.disclosure)"I agree · open Accessibility" else if(enabled)"Review settings" else "Open Android Settings",!enabled,enabled){
        if(n==1)Store.edit{it.copy(disclosure=true)}
        a.settings(n)
    }
}
@Composable fun Permission(a:MainActivity,n:Int){
    LocalTimeNow.current
    val enabled=AccessPath.verify(n)
    Panel {
        if(enabled)Granted(n)
        Tag(if(enabled)"Granted" else if(n==3)"Optional · optimised" else "Not granted")
        Px(permissionNames[n],24,bold=true)
        Copy(if(n==1)a.getString(R.string.disclosure) else why[n])
        AssistedButton(n,enabled)
        ManualPermission(a,n,enabled)
    }
}
@Composable fun Onboarding(activity:MainActivity,page:Int,change:(Int)->Unit,permissionsDone:(Int)->Unit,finish:()->Unit) {
    val p=Store.s.profile
    if(page==0){
        Column(Modifier.widthIn(max=540.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=24.dp,vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Tag("By COCOBOY.K//");Tag("01 / 08")}
            Spacer(Modifier.height(52.dp))
            val hide=LocalIntro.current
            val logoScale by animateFloatAsState(if(hide).73f else 1f,if(motion)spring(.55f,520f) else snap(),label="welcome logo")
            Mark(Modifier.fillMaxWidth(.92f).graphicsLayer{
                alpha=if(hide)0f else 1f
                scaleX=logoScale
                scaleY=logoScale
            },false)
            Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.Center) {
                Copy("One question before you scroll",Modifier.weight(1f,fill=false),color=fg,size=18,center=true)
                Box(Modifier.padding(start=1.dp,bottom=6.dp).size(4.dp).background(fg))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(238.dp),contentAlignment=Alignment.Center) {
                Flux(Field.Header,Modifier.matchParentSize())
                Box(Modifier.padding(bottom=27.dp)){Telly("greet",128)}
            }
            Spacer(Modifier.height(30.dp))
            Copy("Set a limit. When you reach it, tell Telly what you're here for. A timed Pass gets you in. A Hold gives you a break.",size=16,center=true)
            Spacer(Modifier.height(25.dp))
            Wide("Get started"){change(1)}
        }
        return
    }
    key(page){
        Form(Modifier.widthIn(max=580.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Action("Back",primary=false,small=true){change(page-1)}
                Tag("${(page+1).toString().padStart(2,'0')} / 08")
            }
            Bar((page+1)/8f)
            when(page) {
                1->{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Px("IM NOT INTERESTED IN YOUR DATA, I DONT EVEN KNOW HOW TO SELL IT!!!",24,bold=true,modifier=Modifier.weight(1f))
                        Telly("look",86)
                    }
                    Copy("Usage stays on your phone. No account. No ads.")
                    Copy("Cloud AI is off unless you choose it. Then your provider gets your reason or chat, Telly’s style and strictness, and any context you approve.")
                    Copy("I check GitHub for updates. Switch that off in Settings.")
                    Wide("Continue"){change(2)}
                }
                2->{
                    Px("Set up protection",31,bold=true)
                    PermissionSetup(activity,permissionsDone)
                }
                3->{
                    Px("Choose your apps.",31,bold=true)
                    Copy("Pick one app or share a daily timer across several. I reset it at midnight.")
                    Copy("I’ll wave at each quarter and count down the last 30 seconds. Your notification shows what’s left.")
                    Copy("Set quiet hours with schedules, or let me taper limits weekly. Snooze once for 10 minutes and I’ll be stricter today.")
                    RuleFields(null,null,true){rule,_->Store.edit{it.copy(limits=listOf(rule!!))};change(page+1)}
                }
                4->{
                    Px("Meet ${p.name.ifBlank{"Telly"}}.",31,bold=true)
                    Copy("Tell me the job. A Pass lets you in. A Hold means cool down. A shared item needs a link.")
                    Copy("One video? I’ll watch for the finish. Leave early and I’ll remember. Spend saved minutes in Today’s vault.")
                    Copy("I’m stricter at night and with repeat excuses. Fresh proof counts.")
                    Personality()
                    Wide("Continue",enabled=p.style.isNotBlank() && p.strict!=0 && p.name.isNotBlank()){change(page+1)}
                }
                5->{Px("Choose a brain.",31,bold=true);Copy("Local stays here. API uses your key. Both tries cloud first. My rules cover outages.");BrainEditor();Wide("Continue"){change(page+1)}}
                6->{
                    Px("Pick your Focus view",31,bold=true)
                    Copy("Pick the apps I’ll block. I’ll check in halfway. You can mute me in Settings.")
                    FocusViewPicker()
                    Wide("Continue"){change(page+1)}
                }
                else->{
                    Telly("wave",112)
                    Px("Make it yours.",32,bold=true)
                    Copy("Give ${p.name} something to remember. Both fields are optional.")
                    Copy("Emergency Pass gives you 24 pausable hours a month. Find it on Today.")
                    Copy("See the week in Insights on Sunday. The widget shows timers and starts Focus.")
                    Goals()
                    Wide("Start HOLD//",click=finish)
                }
            }
        }
    }
}
