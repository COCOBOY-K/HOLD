package to.kryo.hold

import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

fun itemIntent(pkg:String,url:String)=Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage(pkg)
    .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
fun validatedTime(pkg:String,url:String):Int? {
    val host=Proof.host(url)?:return null
    val intent=itemIntent(pkg,url)
    val matches=Store.app.packageManager.queryIntentActivities(intent,PackageManager.GET_RESOLVED_FILTER)
        .filter{it.activityInfo.packageName==pkg && it.activityInfo.exported && it.activityInfo.enabled}
    if(matches.isEmpty())return null
    val declared=matches.any{info->info.filter?.let{filter->
        (0 until filter.countDataAuthorities()).any{filter.getDataAuthority(it).host==host}
    }==true}
    return Proof.minutes(pkg,url,if(declared)setOf(host) else emptySet())
}
@Composable fun GateScreen(g:Gate,activity:MainActivity) {
    val s=Store.s
    val live=motion
    val cooling=s.cooldown(g.pkg,now())!=null
    var screen by rememberSaveable(g.whenOpened){mutableStateOf(if(cooling || g.directChat)"Chat" else if(live)"Arrive" else "Menu")}
    val view=LocalView.current
    val dark=night
    val fade=remember{Animatable(1f)}
    fun exit(){
        if(screen=="Bye")return
        if(!live)activity.home() else screen="Bye"
    }
    BackHandler{exit()}
    LaunchedEffect(screen,live){
        if(screen=="Arrive"){
            if(live){buzz(view);delay(245)}
            screen="Menu"
        }else if(screen=="Bye"){
            if(live){delay(1630);fade.animateTo(0f,tween(220))}
            if(Store.gate==g)activity.home()
        }
    }
    val lines=remember{listOf("Off you go. The feed will cope.","Good call. Telly approves.","Later. Or never. Dealer's choice.","See you later. Or not. (Better.)")}
    Box(Modifier.fillMaxSize().graphicsLayer{alpha=fade.value}){
        WaveHost(screen,{null},{}){page->
            when(page){
                "Arrive"->Box(Modifier.fillMaxSize().background(Color.Black).padding(top=84.dp),contentAlignment=Alignment.TopCenter){
                    Box(Modifier.arrive(g.pkg,0,3)){Telly("greet",115,true)}
                }
                "Menu"->LimitMenu(g,{screen="Chat"},{exit()}){activity.release(g.pkg)}
                "Chat"->CheckIn(g,activity){exit()}
                else->Box(Modifier.fillMaxSize().background(if(dark)Color(0xff050505) else Color.White)){
                    Box(Modifier.align(Alignment.Center).padding(24.dp)){
                        TypeLine(lines.last(),24,290,510)
                    }
                    Box(Modifier.align(Alignment.BottomEnd).padding(23.dp)){Telly("wave",76)}
                }
            }
        }
        if(screen=="Bye")Box(Modifier.matchParentSize().clickable(interactionSource=null,indication=null){})
    }
}
@Composable fun LimitMenu(g:Gate,checkIn:()->Unit,exit:()->Unit,snoozed:()->Unit) {
    val s=Store.s
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
    Flux(Field.Gate,Modifier.fillMaxSize())
    Column(Modifier.widthIn(max=520.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(26.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        Mark(Modifier.width(112.dp),false)
        Spacer(Modifier.height(20.dp))
        Box(Modifier.arrive(g.whenOpened,2,3)){Telly("wave",134)}
        Tag(g.cause)
        Spacer(Modifier.height(8.dp))
        Px(label(g.pkg),36,bold=true,center=true)
        val used=s.totals(now())[g.pkg]?:0
        Copy("Today · ${span(used)}"+if(g.rule!=null && g.rule.apps.size>1)"  /  ${span(g.rule.used(s.totals(now())))} shared" else "")
        Spacer(Modifier.height(22.dp))
        Px(when(s.profile.style) {
            "Blunt","Concise"->"Time. What for?"
            "Witty","Playful"->"Time. The feed can wait. What's up?"
            "Gentle"->"Time for a pause. What do you need?"
            else->"Time. What are you opening it for?"
        },22,center=true)
        Spacer(Modifier.height(34.dp))
        Wide("Check in"){checkIn()}
        Spacer(Modifier.height(12.dp))
        Wide("Exit",false){exit()}
        if(s.canSnooze(g.pkg,now())){
            var warned by remember{mutableStateOf(false)}
            Spacer(Modifier.height(10.dp))
            if(warned)Copy("Once today, across all apps. I'll be stricter for the rest of today.")
            Wide(if(warned)"Confirm 10 min" else "Snooze 10 min",false){
                if(!warned)warned=true else {
                    val before=Store.s
                    val next=before.snooze(g.pkg,now())
                    if(next!=before){Store.put(next);snoozed()}
                }
            }
        }
    }
    }
}
@Composable fun TypeLine(text:String,size:Int,wait:Int=0,duration:Int=500) {
    val live=motion
    var index by remember(text){mutableIntStateOf(if(live)0 else text.length)}
    LaunchedEffect(text,live){
        if(!live){index=text.length;return@LaunchedEffect}
        delay(wait.toLong())
        val start=withFrameNanos{it}
        while(index<text.length)withFrameNanos{index=(((it-start)/1e6f)*text.length/duration).toInt().coerceIn(0,text.length)}
    }
    TextLine(text,index,size)
}
@Composable private fun TextLine(text:String,index:Int,size:Int){
    val color=fg
    androidx.compose.material3.Text(buildAnnotatedString{
        append(text)
        if(index<text.length)addStyle(SpanStyle(color=Color.Transparent),index,text.length)
    },fontFamily=pixel,fontSize=size.sp,lineHeight=(size*1.22f).sp,color=color)
}
@Composable fun Composer(value:String,placeholder:String,onChange:(String)->Unit,submit:()->Unit){
    val ink=fg
    val enabled=value.isNotBlank() || placeholder=="Your reason"
    val scale by animateFloatAsState(if(enabled)1f else .78f,if(motion)spring(.45f,480f)else snap(),label="send")
    Row(Modifier.fillMaxWidth().clip(cardShape).background(card).border(1.dp,edge,cardShape).padding(7.dp),
        verticalAlignment=Alignment.CenterVertically){
        BasicTextField(value,{if(it.length<=1500)onChange(it)},Modifier.weight(1f).padding(horizontal=11.dp,vertical=8.dp).semantics{contentDescription=placeholder},
            textStyle=TextStyle(color=ink,fontSize=16.sp,lineHeight=21.sp),maxLines=5,cursorBrush=SolidColor(ink),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Send),keyboardActions=KeyboardActions(onSend={if(enabled)submit()}),
            decorationBox={body->Box{if(value.isEmpty())Copy(placeholder);body()}})
        Box(Modifier.size(46.dp).graphicsLayer{scaleX=scale;scaleY=scale}.clip(tagShape).background(if(enabled)fg else edge)
            .semantics{contentDescription="Send"}.clickable(enabled=enabled,role=Role.Button,onClick=submit),contentAlignment=Alignment.Center){
            val color=if(enabled)bg else muted
            Canvas(Modifier.size(21.dp)){
                val x=center.x
                val y=center.y
                val top=androidx.compose.ui.geometry.Offset(x,2*density)
                drawLine(color,top,androidx.compose.ui.geometry.Offset(x,size.height-density),2*density)
                drawLine(color,top,androidx.compose.ui.geometry.Offset(density,y),2*density)
                drawLine(color,top,androidx.compose.ui.geometry.Offset(size.width-density,y),2*density)
            }
        }
    }
}
