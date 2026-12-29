package to.kryo.hold

import android.app.ActivityManager
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

private val stops=listOf("Low","Mid","High")
private val sizes=listOf("397 MB","592 MB","2.49 GB")
private val memory=listOf("2 GB","3–4 GB","8 GB+")
private val lines=listOf("Fastest. Short replies, basic judgement.","Best balance of speed and judgement.","Best at nuance. Slower, hotter, heavier.")
private fun phoneRam():Long{
    val info=ActivityManager.MemoryInfo()
    Store.app.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
    return info.totalMem
}

@Composable private fun ModelTrack(index:Int,enabled:Boolean,onIndex:(Int)->Unit){
    val view=LocalView.current
    val current by rememberUpdatedState(index)
    val choose by rememberUpdatedState(onIndex)
    val live=motion
    val ink=fg
    val base=bg
    val paint=remember{Paint().apply{typeface=Typeface.MONOSPACE;textAlign=Paint.Align.CENTER}}
    var dragging by remember{mutableStateOf<Float?>(null)}
    val x by animateFloatAsState(dragging?:index*.5f,if(!live || dragging!=null)snap() else spring(.51f,460f),label="tier")
    fun tick(i:Int){
        if(enabled && i!=current){buzz(view);choose(i)}
    }
    Canvas(Modifier.fillMaxWidth().height(62.dp).clip(tagShape).background(bg).border(1.dp,edge,tagShape)
        .semantics{
            contentDescription="Local model size"
            stateDescription=stops[index]
            progressBarRangeInfo=ProgressBarRangeInfo(index.toFloat(),0f..2f,1)
            if(enabled)setProgress{tick(it.roundToInt().coerceIn(0,2));true} else disabled()
        }.pointerInput(enabled){
            if(!enabled)return@pointerInput
            awaitEachGesture{
                val down=awaitFirstDown()
                val pad=31.dp.toPx()
                fun change(px:Float){
                    val f=((px-pad)/(size.width-2*pad).coerceAtLeast(1f)).coerceIn(0f,1f)
                    dragging=f
                    tick((f*2).roundToInt())
                }
                down.consume()
                change(down.position.x)
                try{
                    while(true){
                        val point=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                        if(point.isConsumed)break
                        change(point.position.x)
                        point.consume()
                        if(!point.pressed)break
                    }
                }finally{dragging=null}
            }
        }){
        val pad=size.height/2
        val length=size.width-2*pad
        val cx=(pad+x*length).coerceIn(20*density,size.width-20*density)
        paint.color=ink.toArgb()
        paint.textSize=10*density
        val cell=8*density
        for(j in 0..5)for(i in 1 until (cx/cell).toInt()){
            if(dither(i,j,7)>.9f-abs(j-2.5f)*.2f)continue
            drawContext.canvas.nativeCanvas.drawText(listOf("+","·",":","#")[(i+j)%4],i*cell,center.y+(j-2.15f)*cell,paint)
        }
        for(i in 0..2){
            val pos=pad+length*i/2
            drawRect(ink,Offset(pos-4*density,center.y-4*density),Size(8*density,8*density))
        }
        val r=18*density
        drawRect(ink,Offset(cx-r,center.y-r),Size(2*r,2*r))
        for(i in -1..1)drawRect(base,Offset(cx+(i*6-1)*density,center.y-6*density),Size(2*density,12*density))
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        stops.forEachIndexed{i,name->Action(name,primary=index==i,small=true,enabled=enabled){tick(i)}}
    }
}
@Composable fun TierPicker(){
    val chosen=Store.s.profile.tier
    val loading=Tiers.loading
    val busy=loading.isNotBlank() || LocalModel.busy
    val initial=Tiers.all.indexOfFirst{it.id==loading.ifBlank{chosen}}
    var index by rememberSaveable{mutableIntStateOf(if(initial<0)1 else initial)}
    if(loading!="")LaunchedEffect(loading){index=initial.coerceIn(0,2)}
    val t=Tiers.all[index]
    val ram=remember{phoneRam()}
    val recommended=remember{Tiers.all.indexOfLast{ram>=it.ram*1000000L}}
    val problem=remember(index,Tiers.version,loading){t.issue()}
    val ready=t.ready
    val partial=t.partial.length()
    val active=loading==t.id
    val live=motion
    var warning by remember{mutableStateOf(false)}
    var deleting by remember{mutableStateOf(false)}
    fun use(){Store.profile{it.copy(tier=t.id)};if(!ready)Tiers.download(t)}
    Panel{
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Tag("Local   /   0${index+1}")
            if(ready)Box(Modifier.size(26.dp).background(fg,tagShape),contentAlignment=Alignment.Center){CheckPixel(true)}
            else Tag(if(index==1)"Default" else "Quantized")
        }
        Crossfade(index,animationSpec=if(live)tween(190) else snap(),label="model"){
            i->Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Px(Tiers.all[i].name,24,bold=true)
                        Copy("${sizes[i]}   /   ${memory[i]} RAM",color=fg)
                    }
                    Box(Modifier.size(83.dp),contentAlignment=Alignment.Center){
                        Telly(listOf("sleep","greet","dance")[i],listOf(62,77,83)[i])
                    }
                }
                Copy(lines[i],Modifier.heightIn(min=40.dp))
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min=34.dp),contentAlignment=Alignment.CenterStart){
            if(index==recommended && problem==null)Box(Modifier.background(fg,tagShape).padding(horizontal=11.dp,vertical=6.dp)){
                Px("Recommended for your phone",15,bg,true)
            }else if(problem!=null)Copy(if(index==2)"High needs an 8 GB+ ARM64 phone. $problem" else problem,color=if(night)Color(0xffff9898) else Color(0xff9d1532))
            else Tag(if(ready)"Available offline" else "Optional download")
        }
        ModelTrack(index,!busy){index=it}
        if(active || partial>0L && !ready){
            var bytes by remember(t,active){mutableLongStateOf(partial)}
            var speed by remember(t,active){mutableLongStateOf(0)}
            LaunchedEffect(t,active){
                while(active){
                    val start=android.os.SystemClock.elapsedRealtime()
                    kotlinx.coroutines.delay(1000)
                    val current=t.partial.length()
                    speed=(current-bytes)*1000/(android.os.SystemClock.elapsedRealtime()-start).coerceAtLeast(1)
                    bytes=current
                }
            }
            val percent=(bytes*100/t.bytes).toInt().coerceIn(0,100)
            val n=percent/10
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Telly(if(active)"think" else "sleep",56)
                Px(if(active)"$percent%" else "Paused  $percent%",21)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()){
                val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
                Px("["+"#".repeat(n)+"-".repeat(10-n)+"]",minOf(22,(maxWidth.value/scale/9).toInt().coerceAtLeast(8)),lines=1)
            }
            Copy("${bytes/1000000} / ${t.bytes/1000000} MB"+if(speed>0)"  ·  ${speed/1000} KB/s" else "")
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                if(active)Action("Pause",Modifier.weight(1f),false){Tiers.pause()}
                Action("Cancel",Modifier.weight(1f),false){if(active)Tiers.cancel() else Tiers.remove(t)}
            }
        }
        if(!active && Tiers.lastModel==t.id && Tiers.message.isNotBlank())Copy(Tiers.message)
        if(ready){
            Wide(if(chosen==t.id)"Using ${stops[index]}" else "Use ${stops[index]} offline",enabled=!busy && chosen!=t.id){use()}
            Wide("Delete ${t.name}",false,!busy){deleting=true}
        }else if(!active){
            Copy("From Hugging Face. Keep HOLD// open or pause and resume later.")
            val verb=if(partial>0)"Resume" else "Download"
            Wide("$verb ${stops[index]} (${sizes[index]})",enabled=!busy && problem==null){if(index==2)warning=true else use()}
        }
    }
    Copy("Rules run without a download and cover unavailable models.")
    Wide(if(chosen=="rules")"Using offline rules" else "Use rules only · 0 MB",false,!busy && chosen!="rules"){Store.profile{it.copy(tier="rules")}}
    if(warning)Confirm("Download High?","2.49 GB. Use Wi-Fi. This model can heat up your phone and drain the battery.","Download High (2.49 GB)",{warning=false}){warning=false;use()}
    if(deleting)Confirm("Delete ${t.name}?","You can download it again later. Rules stay available.","Delete",{deleting=false}){
        deleting=false
        if(chosen==t.id)Store.profile{it.copy(tier="rules")}
        Tiers.remove(t)
    }
}
