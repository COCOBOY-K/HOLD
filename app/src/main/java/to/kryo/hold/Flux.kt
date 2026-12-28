package to.kryo.hold

import android.graphics.Canvas as Sheet
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import kotlin.math.*

enum class Field { Focus, Header, Gate, Settled, Quiet, Empty }
private class Loom(ink:Int) {
    private val wire=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=ink;style=Paint.Style.STROKE}
    private val brush=Paint().apply{color=ink;typeface=Typeface.MONOSPACE}
    private val path=Path()
    private val marks=".:/*=+<>^#".toCharArray()
    private val coords=FloatArray(514)
    private val slopes=FloatArray(514)
    private val depth=FloatArray(514)
    fun render(c:Sheet,w:Float,h:Float,dp:Float,sec:Float,mode:Field){
        val hero=mode==Field.Focus
        val gate=mode==Field.Gate || mode==Field.Settled || mode==Field.Quiet
        val contrast=when(mode){
            Field.Focus->1f
            Field.Header->.54f
            Field.Empty->.5f
            Field.Gate->.23f
            else->.105f
        }
        val period=sec*.19635f
        val cell=max(w/500,dp*if(hero)3.5f else 4f)
        val count=(w/cell).toInt()+2
        val center=if(mode==Field.Header).6f else .5f
        val unit=min(w,h)
        brush.textSize=6.7f*dp
        wire.strokeWidth=dp*.52f
        for(side in 0..1) {
            val below=side==1
            if(!below && mode==Field.Header)continue
            val sign=if(below)1 else -1
            val time=period+side*2.7f
            for(i in 0..count){
                val u=i*cell/w
                val q=if(below)u else 1-u
                val a=sin(time+q*5.7f)
                val b=cos(time*2-q*4.4f)
                val base=if(mode==Field.Empty).23f else if(mode==Field.Header).25f else .328f
                val bend=.147f*cos(3.35f*q+.5f*sin(time))+.038f*a+.03f*b
                coords[i]=h*(center+sign*(base+bend))
                slopes[i]=unit*(.112f*cos(5.1f*q+time)+.06f*sin(time*2+q*2.8f))
                depth[i]=sin(9.3f*q-time*2)+cos(q*14+time)
            }
            val lines=if(hero)28 else 11
            for(j in 0..lines){
                val r=2f*j/lines-1
                path.rewind()
                for(i in 0..count){
                    val x=i*cell
                    val y=coords[i]+slopes[i]*r+unit*.035f*depth[i]*r*r
                    if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
                }
                wire.alpha=((if(j==0 || j==lines)118f else 19+26*abs(r))*contrast).toInt()
                c.drawPath(path,wire)
            }
            for(i in 0..count){
                val x=i*cell
                val u=x/w
                val envelope=.56f+.43f*sin(time*3+u*12)
                val radius=(abs(slopes[i])*.81f+unit*.068f)
                val mid=coords[i]-slopes[i]*.32f
                val maxRows=(radius/cell).roundToInt().coerceIn(2,48)
                val cy=(mid/cell).roundToInt()
                for(j in -maxRows..maxRows){
                    val y=(cy+j)*cell
                    if(y<0f || y>=h)continue
                    val edge=1-abs(j.toFloat()/maxRows)
                    val mask=edge*(.37f+envelope*.63f)+.12f*depth[i]+.13f*sin(time*3+j*.24f)
                    if(mask<dither(i,j,side))continue
                    val alpha=(min(1f,mask+.15f)*contrast*198).toInt()
                    brush.alpha=alpha.coerceIn(0,255)
                    val dot=cell*(.22f+.26f*edge)
                    if(i%5==1 && j%4==0 && envelope>.26f){
                        c.drawText(marks,(hash(i,j,(sec*.7f).toInt())*marks.size).toInt(),1,x,y,brush)
                    }else c.drawRect(x,y,x+dot,y+dot,brush)
                }
            }
            val sweep=(time*.32f)%1
            for(i in 0 until count){
                val u=i*cell/w
                val lit=max(0f,1-abs(sweep-u)*7)
                brush.alpha=((68+175*lit)*contrast).toInt()
                val x=i*cell
                val y=coords[i]+slopes[i]*1.23f
                c.drawRect(x,y,x+cell*.46f,y+cell*.46f,brush)
                if(i%19==2 && lit>.2f){
                    wire.alpha=brush.alpha
                    c.drawLine(x,y,x+dp*10,y+sign*dp*10,wire)
                    c.drawLine(x+dp*10,y+sign*dp*10,x+dp*23,y+sign*dp*10,wire)
                    c.drawCircle(x+dp*23,y+sign*dp*10,dp*1.6f,wire)
                }
            }
        }
        if(gate || mode==Field.Empty)return
        val r=unit*(.423f+.022f*sin(period))
        val cx=w*.5f
        val cy=h*center
        for(i in 0..2){
            val a=r*(1+i*.086f)
            wire.alpha=((if(i==1)64 else 30)*contrast).toInt()
            val start=period*57.2958f+130*i
            c.drawArc(cx-a,cy-a,cx+a,cy+a,start,if(i==1)84f else 168f,false,wire)
            val rad=start*.01745329f
            val x=cx+a*cos(rad)
            val y=cy+a*sin(rad)
            brush.alpha=(172*contrast).toInt()
            c.drawRect(x-dp,y-dp,x+dp,y+dp,brush)
        }
    }
}
@Composable fun Flux(mode:Field,modifier:Modifier=Modifier){
    val ink=fg.toArgb()
    val loom=remember(ink){Loom(ink)}
    val clock=phaseClock(mode!=Field.Quiet)
    val slow=mode==Field.Settled
    var correction by remember{mutableFloatStateOf(0f)}
    LaunchedEffect(slow){correction+=clock.floatValue*(if(slow).82f else -.82f)}
    Canvas(modifier){
        val t=clock.floatValue*(if(slow).18f else 1f)+correction
        loom.render(drawContext.canvas.nativeCanvas,size.width,size.height,density,t,mode)
    }
}
