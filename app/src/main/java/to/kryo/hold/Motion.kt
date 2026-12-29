package to.kryo.hold

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.lang.ref.SoftReference
import java.nio.ByteBuffer
import java.util.zip.GZIPInputStream
import kotlin.math.*

enum class Pulse { Tick, Stamp, Done, Warning }
fun buzz(view:View,style:Pulse=Pulse.Tick){
    val s=Store.s
    if(!s.haptics || s.reduced || !ValueAnimator.areAnimatorsEnabled() || !Store.visible)return
    val tick=HapticFeedbackConstants.CLOCK_TICK
    val thump=if(Build.VERSION.SDK_INT>=30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    view.performHapticFeedback(if(style==Pulse.Stamp || style==Pulse.Done)thump else tick)
    if(style==Pulse.Done || style==Pulse.Warning)view.postDelayed({buzz(view)},if(style==Pulse.Warning)105 else 68)
}
@Composable fun reveal(key:Any?,ms:Int=430,wait:Int=0,elastic:Boolean=false):Animatable<Float,AnimationVector1D> {
    val live=motion
    val a=remember(key,live){Animatable(if(live)0f else 1f)}
    LaunchedEffect(a) {
        if(live){
            if(wait>0)delay(wait.toLong())
            if(elastic)a.animateTo(1f,spring(.62f,415f)) else a.animateTo(1f,tween(ms,easing=FastOutSlowInEasing))
        }
    }
    return a
}
@Composable fun Modifier.arrive(key:Any?=Unit,index:Int=0,kind:Int=0):Modifier {
    if(!motion)return this
    val a=reveal(key,380,45*index.coerceIn(0,9),kind>0)
    return graphicsLayer{
        val q=a.value
        alpha=(q*2).coerceIn(0f,1f)
        translationY=(1-q)*when(kind){1->-12f;2->32f;else->15f}*density
        scaleX=1-(1-q)*when(kind){1->-.11f;3->.55f;else->.025f}
        scaleY=scaleX
        if(kind==2){rotationX=-(1-q)*68;cameraDistance=18*density}
        if(kind==1)rotationZ=(q-1)*3
    }
}
@Composable fun phaseClock(running:Boolean=true):FloatState{
    val live=motion && running
    val sec=remember{mutableFloatStateOf(0f)}
    LaunchedEffect(live){
        if(!live)return@LaunchedEffect
        val start=withFrameNanos{it}-(sec.floatValue*1e9).toLong()
        while(isActive)withFrameNanos{sec.floatValue=(it-start)/1e9f}
    }
    return sec
}
@Composable fun AnimatedLabel(text:String,modifier:Modifier=Modifier,content:@Composable (String)->Unit) {
    if(!motion){Box(modifier){content(text)};return}
    AnimatedContent(text,modifier,transitionSpec={
        (fadeIn(tween(130,50))+slideInVertically(tween(200)){-it/3}) togetherWith
            (fadeOut(tween(100))+slideOutVertically(tween(130)){it/3}) using SizeTransform(clip=true){_,_->tween(155)}
    },label="counter"){v->content(v)}
}
@Composable fun Flap(text:String,size:Int,color:Color){
    val on=motion
    Row(Modifier.clearAndSetSemantics{contentDescription=text},verticalAlignment=Alignment.CenterVertically){
        text.forEachIndexed{i,d->
            key(text.length-i) {
                FlipCell(d,size,color,on)
            }
        }
    }
}
@Composable private fun FlipCell(d:Char,size:Int,color:Color,on:Boolean){
                var old by remember{mutableStateOf(d)}
                val a=remember(d){Animatable(if(old==d || !on)1f else 0f)}
                LaunchedEffect(d,on){
                    if(on && d!=old)a.animateTo(1f,tween(220))
                    old=d
                }
                val flip=on && d.isDigit() && old!=d
                Box(Modifier.width((size*(if(d==':')0.36f else 0.65f)).sp.toDpLocal()),contentAlignment=Alignment.Center){
                    if(flip)Digit(old,size,color,Modifier.graphicsLayer{
                        alpha=if(a.value<.5f)1f else 0f
                        rotationX=-min(1f,a.value*2)*90f
                    })
                    Digit(d,size,color,Modifier.graphicsLayer{
                        if(flip){alpha=if(a.value>=.5f)1f else 0f;rotationX=min(1f,2-2*a.value)*90}
                    })
                }
}
@Composable private fun Digit(d:Char,size:Int,color:Color,m:Modifier){
    androidx.compose.material3.Text(d.toString(),m,color=color,fontFamily=pixel,fontSize=size.sp,lineHeight=(size*1.14).sp,softWrap=false,maxLines=1)
}
@Composable private fun TextUnit.toDpLocal()=with(LocalDensity.current){this@toDpLocal.toDp()}
@Composable fun ProgressRing(fraction:Float,ink:Color,modifier:Modifier=Modifier) {
    val q by animateFloatAsState(fraction.coerceIn(0f,1f),if(motion)tween(650,easing=LinearEasing)else snap(),label="time")
    Canvas(modifier.size(39.dp)){
        val r=this.size.minDimension*.42f
        for(i in 0 until 36) {
            val a=i*.17453293f
            val v=Offset(sin(a),-cos(a))
            drawLine(if(i/36f<q)ink else ink.copy(alpha=.18f),center+v*(r-3.dp.toPx()),center+v*r,1.35.dp.toPx())
        }
    }
}

private class BootFrames(val timeline:ByteArray,val frames:Array<Bitmap>)
private var bootCache=SoftReference<BootFrames>(null)
private fun readBoot():BootFrames{
    bootCache.get()?.let{return it}
    val size=672*224
    val data=GZIPInputStream(Store.app.assets.open("logo.frames")).use{it.readBytes()}
    val timeline=data.copyOfRange(0,240)
    val motionEnd=timeline.indexOfLast{it!=timeline.last()}
    val limit=(motionEnd+4).coerceIn(1,timeline.size)
    return BootFrames(timeline.copyOf(limit),Array((data.size-240)/size){i->
        Bitmap.createBitmap(672,224,Bitmap.Config.ALPHA_8).apply{copyPixelsFromBuffer(ByteBuffer.wrap(data,240+i*size,size));prepareToDraw()}
    }).also{bootCache=SoftReference(it)}
}
val LocalIntro=compositionLocalOf{false}
@Composable fun Boot(onReveal:()->Unit,done:()->Unit) {
    val run=motion
    val reveal by rememberUpdatedState(onReveal)
    val finish by rememberUpdatedState(done)
    val mask=remember{Paint(Paint.FILTER_BITMAP_FLAG).apply{color=0xfff2f2f2.toInt()}}
    val dst=remember{RectF()}
    var images by remember{mutableStateOf<BootFrames?>(null)}
    var step by remember{mutableIntStateOf(0)}
    var revealing by remember{mutableStateOf(false)}
    LaunchedEffect(run,revealing){
        if(!run){finish();return@LaunchedEffect}
        if(revealing)return@LaunchedEffect
        val clip=withContext(Dispatchers.IO){runCatching{readBoot()}.getOrNull()}
        if(clip==null){finish();return@LaunchedEffect}
        images=clip
        val firstFrame=withFrameNanos{it}
        var remaining=true
        while(remaining)withFrameNanos{frame->
            val elapsedFrames=(frame-firstFrame)*60/1_000_000_000L
            remaining=elapsedFrames<clip.timeline.size
            step=elapsedFrames.toInt().coerceIn(0,clip.timeline.lastIndex)
        }
        reveal()
        revealing=true
    }
    BootWave(revealing,done){
        Box(Modifier.fillMaxSize().background(Color(0xff050505))
            .clickable(interactionSource=null,indication=null,onClickLabel="Skip splash"){
                if(revealing)finish()
                else {reveal();revealing=true}
            },contentAlignment=Alignment.Center){
            Canvas(Modifier.widthIn(max=530.dp).fillMaxWidth(.77f).aspectRatio(3f)
                .semantics{contentDescription="HOLD//"}){
                val clip=images?:return@Canvas
                dst.set(0f,0f,size.width,size.height)
                val frame=clip.timeline[step].toInt() and 255
                drawContext.canvas.nativeCanvas.drawBitmap(clip.frames[frame],null,dst,mask)
            }
        }
    }
}
@Composable fun Complete(done:()->Unit) {
    val run=motion
    val view=LocalView.current
    val finish by rememberUpdatedState(done)
    val sentence="One question before you scroll"
    var letters by remember{mutableIntStateOf(0)}
    LaunchedEffect(run){
        if(run){
            delay(530)
            buzz(view,Pulse.Done)
            delay(240)
            for(i in 1..sentence.length){letters=i;delay(32)}
            delay(940)
        }
        finish()
    }
    Box(Modifier.fillMaxSize().clickable(interactionSource=null,indication=null,onClick=done),contentAlignment=Alignment.Center) {
        Signal(Modifier.fillMaxSize(),FieldType.Party)
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)){
            Mark(Modifier.widthIn(max=370.dp).fillMaxWidth(.65f))
            Box(Modifier.arrive(Unit,6,3)){Telly("dance",144)}
            Px("You're all set",32,bold=true,modifier=Modifier.arrive(Unit,7))
            Row(verticalAlignment=Alignment.Bottom){
                Px(sentence.take(letters),18)
                if(letters==sentence.length)Box(Modifier.padding(start=2.dp,bottom=4.dp).size(5.dp).background(fg).arrive(Unit,0,3))
            }
        }
    }
}
enum class FieldType{ Signal,Stars,Rain,Calm,Still,Party,Door,Static,Fragments,Refresh }
private class FieldBrush(val color:Int) {
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.MONOSPACE;this.color=this@FieldBrush.color}
    val chars=" .:+/\\~*x%#".toCharArray()
    val z=charArrayOf('Z')
    fun draw(c:android.graphics.Canvas,w:Float,h:Float,dp:Float,time:Float,mode:FieldType,hour:Int) {
        val p=paint
        val cell=4f*dp
        val n=(w/cell).toInt()
        val columns=(w/(9f*dp)).toInt()
        val step=(time*4).toInt()
        when(mode) {
            FieldType.Signal,FieldType.Refresh -> {
                val strength=if(mode==FieldType.Refresh)155 else if(hour in 7..18)64 else 82
                for(i in 0..n){
                    val x=i*cell
                    val u=x/w
                    val v=abs(u-.5f)*2
                    val drift=time*.4f+hour*.19f
                    val y0=.56f+.09f*sin(8*u-drift)+.055f*cos(15*u+drift)
                    for(j in -7..7){
                        val y=h*(y0+.032f*j*cos(4*u+drift*.7f))+j*cell
                        val amp=(1-abs(j)*.105f)*(.18f+.82f*v*v)
                        if(dither(i,j,0)>amp+.12f)continue
                        p.alpha=(strength*amp).toInt()
                        val size=dp*(.65f+amp)
                        c.drawRect(x,y,x+size,y+size,p)
                    }
                    val ripple=h*(y0+.14f*cos(u*5+drift))
                    p.alpha=(strength*v*.6f).toInt()
                    c.drawRect(x,ripple,x+dp,ripple+dp,p)
                }
            }
            FieldType.Stars -> {
                for(i in 0..85){
                    val u=hash(i,6,1)
                    val x=w*u
                    val y=hash(i,4,0)*h*.64f
                    if(u in .25f.. .75f && y>h*.17f)continue
                    val a=.5f+.5f*sin(time*(.45f+hash(i,2,0))+i*3.9f)
                    p.alpha=(32+104*a).toInt()
                    val s=dp*(.8f+1.1f*a)
                    c.drawRect(x,y,x+s,y+s,p)
                    if(a>.89f && i%5==1) c.drawRect(x-s,y+s*.42f,x+2*s,y+s*.65f,p)
                }
                for(i in 0..n){
                    val u=i*cell/w
                    val a=abs(u-(time*.07f%1.5f-.25f))
                    val y=h*(.68f+.042f*sin(8*u+time*.21f)+.014f*cos(13*u-time*.2f))
                    p.alpha=13+(88*(1-a*5).coerceAtLeast(0f)).toInt()
                    c.drawRect(i*cell,y,i*cell+1.35f*dp,y+dp,p)
                }
            }
            FieldType.Rain,FieldType.Calm,FieldType.Still -> {
                p.textSize=8f*dp
                for(i in 0..columns){
                    val u=i.toFloat()/columns
                    val border=abs(u-.5f)*2
                    val fall=(hash(i,0,0)+time*(.025f+.03f*hash(i,1,1)))%1
                    for(j in 0..8){
                        val y=fall*h-j*12*dp
                        if(border<.62f && y>h*.15f)continue
                        val x=i*9f*dp
                        p.alpha=(((if(mode==FieldType.Rain)40 else 17)-j*1.8f)*border*border).toInt()
                        c.drawText(chars,1+(hash(i,j,step/3)*10).toInt(),1,x,y,p)
                    }
                }
            }
            FieldType.Party->{
                for(i in 0..116){
                    val u=hash(i,5,0)
                    val f=(hash(i,7,0)+time*.32f)%1
                    val x=w*u+sin(i+time*2)*5*dp
                    val y=h*f
                    if(u in .15f.. .85f && f in .22f.. .8f)continue
                    p.alpha=(sin(f*3.14159f)*151).toInt()
                    c.drawRect(x,y,x+dp*(i%3+1),y+dp*(1+i%2),p)
                }
            }
            else -> {
                val center=w*.5f
                val open=.5f-.5f*cos(time*1.55f)
                val cellp=3.25f*dp
                for(row in -7..7)for(col in -16..16){
                    val x=center+col*cellp
                    val y=h*.5f+row*cellp
                    val rail=abs(col)==5 && abs(row)<=7 || abs(row)==7 && abs(col)<=5
                    val tv=abs(col)==8 && abs(row)<=5 || abs(row)==5 && abs(col)<=8
                    val eye=abs(col)==3 && row in -1..1
                    val lit=when(mode){
                        FieldType.Door->rail || col==(4*open).roundToInt() || (row==0 && col==2+(open*2).toInt())
                        FieldType.Static->tv || eye || (abs(col)<8 && abs(row)<5 && hash(col,row,step)<open*.56f)
                        else ->abs(row)<=3 && abs(col)<12 && dither(col,row,0)<.5f+.45f*sin(.4f*col+time)
                    }
                    if(!lit)continue
                    val scatter=if(mode==FieldType.Fragments)open*hash(col,row,4)*2 else 0f
                    p.alpha=if(rail || tv || eye)194 else 113
                    val x1=x+scatter*col*dp
                    val y1=y+scatter*row*dp
                    c.drawRect(x1,y1,x1+2.35f*dp,y1+2.35f*dp,p)
                }
            }
        }
    }
}
@Composable fun Signal(modifier:Modifier,mode:FieldType) {
    val time=phaseClock(mode!=FieldType.Still)
    val color=fg.toArgb()
    val brush=remember(color){FieldBrush(color)}
    val hour=if(mode==FieldType.Signal)local(LocalTimeNow.current).hour else 0
    var prev by remember{mutableFloatStateOf(0f)}
    var offset by remember{mutableFloatStateOf(0f)}
    val slow=mode==FieldType.Calm
    LaunchedEffect(slow){val q=time.floatValue;offset+=(q-prev)*(if(slow)1f else .2f);prev=q}
    Canvas(modifier){
        val sec=offset+(time.floatValue-prev)*(if(slow).2f else 1f)
        brush.draw(drawContext.canvas.nativeCanvas,size.width,size.height,density,sec,mode,hour)
    }
}
@Composable fun EmptySignal(mode:FieldType,caption:String){
    Column(Modifier.fillMaxWidth().arrive(),horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.fillMaxWidth().height(88.dp)){
            Flux(Field.Empty,Modifier.matchParentSize())
            Signal(Modifier.matchParentSize(),mode)
        }
        Copy(caption,center=true)
    }
}
@Composable fun SleepPixels(){
    val t=phaseClock()
    val brush=remember{FieldBrush(0xfff2f2f2.toInt())}
    Canvas(Modifier.size(58.dp)){
        for(i in 0..2){
            val f=(t.floatValue*.37f+i/3f)%1
            brush.paint.textSize=(8+6*f)*density
            brush.paint.alpha=(sin(f*3.14159f)*175).toInt()
            drawContext.canvas.nativeCanvas.drawText(brush.z,0,1,size.width*(.1f+f*.42f+sin(7*f)*.08f),size.height*(1-f*.78f),brush.paint)
        }
    }
}
@Composable fun Thinking(){
    val phase=phaseClock()
    val color=fg
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Px("Thinking",19)
        Canvas(Modifier.size(38.dp,20.dp)){
            for(i in 0..2){
                val v=sin(phase.floatValue*6f-i*1.5f).coerceAtLeast(0f)
                drawRect(color,Offset(i*11.dp.toPx(),(9-v*5).dp.toPx()),androidx.compose.ui.geometry.Size(5.dp.toPx(),5.dp.toPx()))
            }
        }
    }
}
