package to.kryo.hold

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

val tabs=listOf("Today","Limits","Insights","Ask Telly")
object Navigation {
    var replay by mutableIntStateOf(0)
    var repeatTab by mutableStateOf("")
    val parents=mutableMapOf<String,String>()
}
@Composable fun SettingsShortcut(){
    Action("Settings",primary=false,small=true){go("Settings")}
}
fun go(screen:String){
    val from=Store.route
    if(from==screen)return
    if(screen in tabs)Navigation.parents.clear()
    else if(from in tabs || from in listOf("Settings","Plans"))Navigation.parents[screen]=from
    Store.route=screen
}
fun parentOf(r:String)=Navigation.parents[r]?:when(r){
    "Brain","Memory","Chat"->"Ask Telly"
    "Permissions","Data","About"->"Settings"
    "Plans","New limit","Edit limit","Schedule"->"Limits"
    else ->"Today"
}
fun previous(){Store.route=parentOf(Store.route)}

@Composable fun Deck(a:MainActivity) {
    var step by rememberSaveable{mutableIntStateOf(0)}
    var waived by rememberSaveable{mutableIntStateOf(0)}
    val ready=Store.s.ready
    val current=if(ready)Store.route else "Setup$step"
    fun select(route:String){
        if(route.startsWith("Setup"))step=route.drop(5).toInt() else if(route==parentOf(current))previous() else go(route)
    }
    fun adjacent(dir:Int):String? {
        val i=tabs.indexOf(current)
        if(i>=0)return tabs.getOrNull(i-dir)
        if(current=="Ready")return null
        if(ready)return if(dir==1)parentOf(current) else null
        val next=step-dir
        if(next !in 0..7)return null
        if(dir<0 && (step==2 || step==3 || step==4 && with(Store.s.profile){style.isEmpty() || name.isBlank() || strict==0}))return null
        return "Setup$next"
    }
    BackHandler(if(ready)current!="Today" else step>0){
        if(!ready)step-- else previous()
    }
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f)){
            WaveHost(current,::adjacent,::select){r->
                val immersive=(r=="Session" || r=="Stop") && Store.s.focus!=null
                val pageInsets=if(current in tabs)WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing
                val padding=if(immersive)Modifier else Modifier.windowInsetsPadding(pageInsets).imePadding()
                Box(Modifier.fillMaxSize().then(padding),contentAlignment=Alignment.TopCenter){
                if(r.startsWith("Setup"))Onboarding(a,r.drop(5).toInt(),{step=it},{skipped->
                    waived=skipped
                    step=3
                }){
                    if((missingRequired() and waived.inv())!=0)step=2
                    else{
                        step=0
                        go(if(Store.s.reduced)"Today" else "Ready")
                        Store.edit{it.copy(ready=true,profile=it.profile.copy(name=it.profile.name.trim()))}
                        Meter.sync(true)
                    }
                }else if(r=="Ready") Complete{if(Store.route=="Ready")go("Today")}
                else Box(Modifier.widthIn(max=if(r=="Session" || r=="Stop")Dp.Infinity else 640.dp).fillMaxSize()) {
                    when(r) {
                        "Limits"->Limits()
                        "New limit","Edit limit","Schedule"->RuleEditor(r=="Schedule")
                        "Insights"->Insights()
                        "Ask Telly"->TellyPage()
                        "Chat"->Chat()
                        "Brain"->Form {Head("AI settings",::previous);BrainEditor()}
                        "Memory"->Memory()
                        "About"->AboutPage()
                        "Plans"->Plans()
                        "Settings"->SettingsPage()
                        "Data"->DataPage()
                        "Permissions"->Form {Head("Permissions",::previous);PermissionSetup(a)}
                        "Focus"->FocusBuilder()
                        "Session","Stop"->Session()
                        else->Today()
                    }
                }
                }
            }
        }
        if(current in tabs)Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom+WindowInsetsSides.Horizontal))){Nav(current)}
    }
}
@Composable fun Nav(active:String) {
    val index=tabs.indexOf(active)
    val x by animateFloatAsState(index.toFloat(),if(motion)spring(.74f,400f) else snap(),label="nav")
    val ink=fg
    val view=LocalView.current
    Row(Modifier.padding(start=13.dp,end=13.dp,top=5.dp,bottom=12.dp).widthIn(max=480.dp).fillMaxWidth()
        .clip(tagShape).background(card).border(1.dp,edge,tagShape).padding(5.dp)
        .drawBehind{
            val w=size.width/4
            drawRoundRect(ink,Offset(w*x,0f),Size(w,size.height),CornerRadius(size.height*.5f))
        }){
        tabs.forEachIndexed{i,title->
            val on=active==title
            val color=if(abs(x-i)<.48f)bg else if(on)fg else muted
            Column(Modifier.weight(1f).clip(tagShape).semantics{selected=on}.clickable(interactionSource=null,indication=null,role=Role.Tab){
                buzz(view)
                if(on){
                    Navigation.repeatTab=title
                    Navigation.replay++
                }else go(title)
            }.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                NavGlyph(i,color,on)
                Px(title,14,color,on,center=true,lines=1)
            }
        }
    }
}
private fun stage(q:Float,start:Float,length:Float)=((q-start)/length).coerceIn(0f,1f)
private fun bounce(f:Float):Float {
    val k=f-1
    return 1+2.35f*k*k*k+1.35f*k*k
}
@Composable private fun NavGlyph(i:Int,c:Color,on:Boolean) {
    val pulse=reveal(if(on)Navigation.replay else -1,670)
    val t=if(i==0 && on) local(LocalTimeNow.current) else null
    val minutes=t?.minute?:10
    val hour=t?.hour?:10
    val enabled=motion
    Canvas(Modifier.size(21.dp)){
        val s=size.width/24
        val q=if(on && enabled)pulse.value else 1f
        val hop=sin(PI.toFloat()*q).coerceAtLeast(0f)
        fun p(x:Float,y:Float)=Offset(x*s,y*s)
        fun line(x:Float,y:Float,x2:Float,y2:Float)=drawLine(c,p(x,y),p(x2,y2),1.75f*s)
        fun box(x:Float,y:Float,w:Float,h:Float)=drawRect(c,p(x,y),Size(w*s,h*s))
        translate(top=-s*hop*(if(i==3)3f else 1.5f)){
            when(i) {
                0->{
                    drawCircle(c,9*s,style=Stroke(1.7f*s))
                    val turn=bounce(stage(q,.04f,.93f))*360
                    rotate(30*hour+minutes*.5f+turn){line(12f,12f,12f,7.3f)}
                    rotate(6*minutes+turn){line(12f,13f,12f,4.7f)}
                }
                1->{
                    val squash=.14f*sin(stage(q,.6f,.4f)*6.283f)
                    scale(1+squash,1-squash){
                        for(j in 0..2){
                            val k=bounce(stage(q,j*.15f,.46f))
                            val y=5f+7*j
                            box(3.5f-k*1.5f,y-k*1.5f,3*k,3*k)
                            if(k>0)line(8f-5*(1-k),y,8+14*k,y)
                        }
                    }
                }
                2->{
                    for(j in 0..2){
                        val h=when(j){0->9;1->17;else->13}*bounce(stage(q,when(j){0->0f;1->.34f;else->.16f},.56f))
                        box(3f+7*j,21-h,4f,h)
                    }
                    val flash=sin(3.14159f*stage(q,.60f,.38f))*3
                    if(flash>.1f){line(17f-flash,4f,17f+flash,4f);line(17f,4f-flash,17f,4f+flash)}
                }
                else->{
                    val wiggle=3*hop*sin(16*q)
                    line(8+wiggle,1f,12f,6f);line(16+wiggle,1f,12f,6f)
                    line(2f,6f,22f,6f);line(2f,6f,2f,19f);line(22f,6f,22f,19f);line(2f,19f,22f,19f)
                    val blink=if(q in .25f.. .56f)1f else 4f
                    box(7f,13-blink/2,2f,blink);box(15f,13-blink/2,2f,blink)
                    box(6f,20f,3f,2f);box(15f,20f,3f,2f)
                    if(q in .28f.. .68f)for(j in 0..14)box(4+hash(i,j,(q*24).toInt())*15,8+hash(j,i,(q*24).toInt())*8,1.3f,1.3f)
                }
            }
        }
    }
}
