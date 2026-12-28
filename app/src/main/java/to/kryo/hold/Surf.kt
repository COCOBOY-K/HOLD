package to.kryo.hold
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.math.*

private val bayer=intArrayOf(0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5)
fun hash(c:Int,r:Int,k:Int):Float {
    var v=c*374761393+r*668265263+k*1442695041
    v=(v xor (v ushr 13))*1274126177
    return ((v xor (v ushr 16)) and 65535)/65536f
}
fun dither(c:Int,r:Int,k:Int)=.65f*((bayer[(r and 3)*4+(c and 3)]+.5f)/16f)+.35f*hash(c,r,k)
fun computeWaveFrontX(w:Float,ny:Float,progress:Float,phaseSec:Float,direction:Int):Float {
    val p=progress.coerceIn(0f,1f)
    val env=sin(p*PI.toFloat()).coerceAtLeast(0f).pow(.65f)
    val swell=sin(ny*6.8f-phaseSec*7.2f)*.085f+sin(ny*14.5f+phaseSec*11.4f+1.4f)*.032f+cos(ny*3.1f+phaseSec*4.1f)*.048f
    val s=sin(ny*PI.toFloat())
    val x=if(direction<0) 1.18f-1.36f*p else -.18f+1.36f*p
    return w*(x+(swell+direction*s*s*.06f)*env)
}
fun commits(distance:Float,velocity:Float)=distance>=74f || velocity>=460f
private val breaker=CubicBezierEasing(.22f,.82f,.36f,1f)
private val wash=CubicBezierEasing(.26f,.31f,.65f,.91f)
private val rebound=CubicBezierEasing(.23f,.72f,.35f,1f)
val LocalPage=compositionLocalOf {""}
val LocalLive=compositionLocalOf {true}

private class Surf(initial:String,val scope:CoroutineScope,private val durationMs:Float=640f){
    var current by mutableStateOf(initial)
    var next by mutableStateOf<String?>(null)
    var progress by mutableFloatStateOf(0f)
    var phase by mutableFloatStateOf(0f)
    var direction= -1
    var dragging=false
    var task:Job?=null
    var epoch=0L
    fun snap(dest:String){
        task?.cancel()
        current=dest
        next=null
        dragging=false
        progress=0f
    }
    fun begin(dest:String,dir:Int,drag:Boolean){
        task?.cancel()
        next=dest
        direction=dir
        dragging=drag
        progress=0f
        epoch=0
        if(drag)task=scope.launch{while(isActive)withFrameNanos{time(it)}}
        else settle(true)
    }
    fun time(ns:Long){
        if(epoch==0L)epoch=ns
        phase=(ns-epoch)/1e9f
    }
    fun settle(commit:Boolean) {
        task?.cancel()
        dragging=false
        val from=progress
        val end=if(commit)1f else 0f
        val gate=commit && next in listOf("Menu","Bye") || commit && current=="Menu" && next=="Chat"
        val duration=if(commit)max(1f,durationMs*(1-from)) else 210f
        task=scope.launch{
            val start=withFrameNanos{time(it);it}
            var prev=start
            var q=0f
            while(q<1f)withFrameNanos{n->
                time(n)
                val step=(n-prev)/(duration*1e6f)
                q=if(gate)(q+step.coerceIn(0f,.19f)).coerceAtMost(1f) else ((n-start)/(duration*1e6f)).coerceIn(0f,1f)
                prev=n
                progress=from+(end-from)*(if(gate)wash else if(commit)breaker else rebound).transform(q)
            }
            if(commit)next?.let{current=it}
            next=null
            progress=0f
        }
    }
}
private class Cut(private val surf:Surf):Shape {
    private val path=Path()
    private val outline=Outline.Generic(path)
    override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline.Generic {
        val w=size.width
        val edge=if(surf.direction<0)0f else w
        val p=(surf.progress/.95f).coerceAtMost(1f)
        val sec=surf.phase
        path.rewind()
        path.moveTo(edge,0f)
        for(i in 0..36){
            val ny=i/36f
            path.lineTo(computeWaveFrontX(w,ny,p,sec,surf.direction),ny*size.height)
        }
        path.lineTo(edge,size.height)
        path.close()
        return outline
    }
}
private class Foam {
    val ahead="▪·.:-~+".toCharArray()
    val crest="@#%&MW*=~".toCharArray()
    val trail=" .:-~=+*/\\#%@".toCharArray()
    val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.MONOSPACE;color=0xfff2f2f2.toInt();textAlign=Paint.Align.CENTER}
    val black=Paint().apply{color=0xff050505.toInt()}
    fun paint(canvas:android.graphics.Canvas,w:Float,h:Float,dp:Float,s:Surf){
        val q=s.progress
        if(q<=0f || q>=1f)return
        val p=(q/.95f).coerceAtMost(1f)
        val fade=min(1f,(1-q)*20f)
        val sec=s.phase
        val cw=10.5f*dp
        val ch=13.5f*dp
        ink.textSize=ch*.92f
        val core=.048f*w
        val spray=w*if(s.dragging).08f else .12f
        val tick=(sec*22).toInt()
        val dir=s.direction
        val maxCol=ceil(w/cw).toInt()
        for(row in 0..(h/ch).toInt()){
            val y=row*ch
            val front=computeWaveFrontX(w,(y+ch*.5f)/h,p,sec,dir)
            val wake=.15f*w*(.82f+.18f*sin(row*.42f-sec*8.5f))
            val spread=max(spray,wake)+core+cw
            val lo=max(0,((front-spread)/cw).toInt())
            val hi=min(maxCol,((front+spread)/cw).toInt())
            for(col in lo..hi) {
                val x=col*cw
                val dx=(x+.5f*cw-front)*dir
                val glyphs:CharArray
                var shift=0f
                val intensity:Float
                if(abs(dx)<=core){
                    glyphs=crest
                    intensity=.48f+.52f*exp(-1.7f*dx*dx/(core*core))
                    black.alpha=(255*fade).toInt()
                }else if(dx>0){
                    val f=1-(dx-core)/spray
                    if(f<=0 || dither(col,row,tick)>.76f*f*f)continue
                    glyphs=ahead
                    intensity=.3f+.55f*f
                    shift=-dir*(1-f)*cw*.45f
                    black.alpha=(145*intensity*fade).toInt()
                }else{
                    val f=1-(-dx-core)/wake
                    if(f<=0 || dither(col,row,tick)>f)continue
                    glyphs=trail
                    intensity=f
                    black.alpha=(240*f*fade).toInt()
                }
                val ix=(hash(col,row,tick+37)*glyphs.size).toInt()
                if(glyphs[ix]==' ')continue
                ink.alpha=(255*fade*intensity).toInt().coerceIn(0,255)
                canvas.drawRect(x+shift,y,x+cw+shift+.5f,y+ch+.5f,black)
                canvas.drawText(glyphs,ix,1,x+cw*.5f+shift,y+ch*.82f,ink)
            }
        }
    }
}
private fun Modifier.waveClip(cut:Cut)=drawWithContent{
    val c=drawContext.canvas
    c.save()
    c.clipPath(cut.createOutline(size,layoutDirection,this).path)
    drawContent()
    c.restore()
}.graphicsLayer{}

@Composable fun BootWave(revealing:Boolean,done:()->Unit,content:@Composable ()->Unit){
    val scope=rememberCoroutineScope()
    val surf=remember{Surf("Boot",scope,380f)}
    val cut=remember{Cut(surf)}
    val foam=remember{Foam()}
    val finish by rememberUpdatedState(done)
    LaunchedEffect(revealing){
        if(revealing){
            surf.begin("App",-1,false)
            snapshotFlow{surf.current}.first{it=="App"}
            finish()
        }
    }
    if(surf.current=="Boot")Box(Modifier.fillMaxSize()){
        Box(Modifier.matchParentSize().waveClip(cut)){content()}
        if(revealing)Canvas(Modifier.matchParentSize()){
            foam.paint(drawContext.canvas.nativeCanvas,size.width,size.height,density,surf)
        }
    }
}

private fun level(name:String)=when(name){
    in tabs -> 10
    "Ready" ->9
    "Data","Permissions","Memory","Chat","Session","Stop" ->12
    else -> name.removePrefix("Setup").toIntOrNull()?:11
}
fun navDirection(old:String,next:String):Int{
    if(old in tabs && next in tabs)return if(tabs.indexOf(next)>tabs.indexOf(old))-1 else 1
    return if(level(next)<level(old))1 else -1
}
@Composable fun WaveHost(dest:String,neighbor:(Int)->String?,navigate:(String)->Unit,content:@Composable (String)->Unit){
    val active=motion
    val scope=rememberCoroutineScope()
    val surf=remember{Surf(dest,scope)}
    val cut=remember{Cut(surf)}
    val foam=remember{Foam()}
    val view=LocalView.current
    val getNeighbor by rememberUpdatedState(neighbor)
    val move by rememberUpdatedState(navigate)
    LaunchedEffect(dest,active){
        if(!active)surf.snap(dest)
        else if(surf.next!=dest && (surf.current!=dest || surf.next!=null)){
            if(surf.current==dest)surf.settle(false)
            else {
                if(surf.next!=null)surf.snap(surf.next!!)
                surf.begin(dest,navDirection(surf.current,dest),false)
            }
        }
    }
    val gestures=Modifier.pointerInput(active){
        val tracker=VelocityTracker()
        awaitEachGesture{
            val down=awaitFirstDown(requireUnconsumed=false)
            val pad=18.dp.toPx()
            if(down.position.x<pad || down.position.x>size.width-pad || surf.next!=null)return@awaitEachGesture
            tracker.resetTracking()
            tracker.addPosition(down.uptimeMillis,down.position)
            var dir=0
            var target:String?=null
            var ticked=false
            var distance=0f
            var released=false
            while(true){
                val event=awaitPointerEvent()
                val c=event.changes.firstOrNull{it.id==down.id}?:break
                if(c.isConsumed || event.changes.size>1)break
                val delta=c.position-down.position
                tracker.addPosition(c.uptimeMillis,c.position)
                if(!c.pressed){released=true;break}
                if(dir==0){
                    if(abs(delta.y)>viewConfiguration.touchSlop && abs(delta.y)>=abs(delta.x))break
                    if(abs(delta.x)<viewConfiguration.touchSlop)continue
                    dir=if(delta.x<0)-1 else 1
                    target=getNeighbor(dir)?:break
                    if(active)surf.begin(target,dir,true)
                }
                c.consume()
                distance=max(0f,delta.x*dir)/density
                if(active) surf.progress=(distance*density/size.width).coerceIn(0f,.97f)
                if(distance>=74 && !ticked){buzz(view);ticked=true}
            }
            if(target!=null){
                val ok=released && commits(distance,tracker.calculateVelocity().x*dir/density)
                if(active && surf.dragging)surf.settle(ok)
                if(ok){if(!ticked)buzz(view);move(target)}
            }
        }
    }
    val from=if(active)surf.current else dest
    val to=if(active)surf.next else null
    Box(Modifier.fillMaxSize().then(gestures)) {
        for(name in if(to==null)listOf(from) else listOf(to,from)){
            key(name) {
                val top=name==from && to!=null
                val mask=if(top)Modifier.waveClip(cut) else Modifier
                Box(Modifier.fillMaxSize().then(mask).background(bg),contentAlignment=Alignment.TopCenter) {
                    CompositionLocalProvider(LocalPage provides name, LocalLive provides (name==dest)){content(name)}
                }
            }
        }
        if(to!=null)Canvas(Modifier.matchParentSize().pointerInput(Unit){awaitEachGesture{awaitFirstDown(false);do{val e=awaitPointerEvent();e.changes.forEach{it.consume()}}while(e.changes.any{it.pressed})}}){
            foam.paint(drawContext.canvas.nativeCanvas,size.width,size.height,density,surf)
        }
    }
}
