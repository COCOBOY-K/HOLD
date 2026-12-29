package to.kryo.hold

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Canvas as ACanvas
import android.graphics.Color as AColor
import android.util.Xml
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.*
import androidx.compose.ui.input.nestedscroll.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.graphics.PathParser
import kotlinx.coroutines.delay
import org.xmlpull.v1.XmlPullParser
import kotlin.math.*
import kotlin.random.Random

val pixel=FontFamily(
    Font(R.font.teletext_thin,FontWeight.Thin),Font(R.font.teletext_light,FontWeight.Light),
    Font(R.font.teletext_regular,FontWeight.Normal),Font(R.font.teletext_bold,FontWeight.Bold)
)
val tagShape=RoundedCornerShape(50)
val cardShape=RoundedCornerShape(18.dp)
val palette @Composable get()=MaterialTheme.colorScheme
val fg @Composable get()=palette.onBackground
val bg @Composable get()=palette.background
val card @Composable get()=palette.surface
val muted @Composable get()=palette.onSurfaceVariant
val edge @Composable get()=palette.outline
val night @Composable get()=bg.luminance()<0.5
val motion @Composable get()=!Store.s.reduced && ValueAnimator.areAnimatorsEnabled()
val LocalTimeNow=compositionLocalOf { now() }
@Composable fun HoldTheme(dark:Boolean,content:@Composable ()->Unit){
    val f=if(dark)Color(0xfff2f2f2) else Color(0xff0f0f0f)
    val b=if(dark)Color(0xff050505) else Color(0xfff7f7f7)
    val c=if(dark)Color(0xff0c0c0c) else Color.White
    val m=if(dark)Color(0xff949494) else Color(0xff5d5d5d)
    val line=if(dark)Color(0xff333333) else Color(0xffdedede)
    val colors=(if(dark)darkColorScheme() else lightColorScheme()).copy(
        primary=f,onPrimary=b,primaryContainer=f,onPrimaryContainer=b,inversePrimary=b,
        secondary=f,onSecondary=b,secondaryContainer=line,onSecondaryContainer=f,
        tertiary=f,onTertiary=b,tertiaryContainer=line,onTertiaryContainer=f,
        background=b,onBackground=f,surface=c,onSurface=f,surfaceVariant=line,onSurfaceVariant=m,
        inverseSurface=f,inverseOnSurface=b,surfaceTint=c,error=f,onError=b,errorContainer=line,onErrorContainer=f,
        outline=line,outlineVariant=line,scrim=Color.Black,surfaceBright=c,surfaceDim=b,surfaceContainer=c,
        surfaceContainerLow=c,surfaceContainerHigh=c,surfaceContainerHighest=c,surfaceContainerLowest=c)
    MaterialTheme(colorScheme=colors) { CompositionLocalProvider(LocalContentColor provides f, content=content) }
}
@Composable fun Px(value:String,size:Int=20,color:Color=fg,bold:Boolean=false,modifier:Modifier=Modifier,center:Boolean=false,lines:Int=Int.MAX_VALUE) {
    @Composable fun label(v:String,m:Modifier){
        Text(v,m,color=color,fontFamily=pixel,fontSize=size.sp,fontWeight=if(bold)FontWeight.Bold else FontWeight.Normal,
            lineHeight=(size*1.14).sp,textAlign=if(center)TextAlign.Center else TextAlign.Start,maxLines=lines,overflow=TextOverflow.Ellipsis)
    }
    if(motion && value.any{it.isDigit()}) AnimatedLabel(value,modifier){label(it,Modifier)}
    else label(value,modifier)
}
@Composable fun Copy(value:String,modifier:Modifier=Modifier,color:Color=muted,size:Int=14,center:Boolean=false) {
    Text(value,modifier,color=color,fontFamily=FontFamily.SansSerif,fontSize=size.sp,lineHeight=(size*1.4).sp,textAlign=if(center) TextAlign.Center else TextAlign.Start)
}
@Composable fun Tag(value:String,modifier:Modifier=Modifier,color:Color=muted) {
    Text(value.uppercase(),modifier,color=color,fontFamily=pixel,fontWeight=FontWeight.Bold,fontSize=13.sp,lineHeight=17.sp,letterSpacing=1.3.sp)
}
@Composable fun Action(label:String,modifier:Modifier=Modifier,primary:Boolean=true,enabled:Boolean=true,small:Boolean=false,click:()->Unit) {
    val back=if(primary)fg else card
    val front=if(primary)bg else fg
    val interaction=remember{MutableInteractionSource()}
    val down by interaction.collectIsPressedAsState()
    val pressed by animateFloatAsState(if(down) .945f else 1f,if(motion)spring(.52f,740f) else snap(),label="press")
    val view=LocalView.current
    val enabledMotion=motion
    val radius=remember{Animatable(1f)}
    LaunchedEffect(interaction,enabledMotion){
        if(enabledMotion)interaction.interactions.collect{
            if(it is PressInteraction.Press){radius.snapTo(0f);radius.animateTo(1f,tween(340))}
        }
    }
    Box(modifier.defaultMinSize(minHeight=if(small)40.dp else 52.dp)
        .graphicsLayer{scaleX=if(enabledMotion)pressed else 1f;scaleY=scaleX;alpha=if(enabled)1f else .42f}
        .clip(tagShape).background(back).border(1.dp,if(primary)back else edge,tagShape)
        .drawWithContent{
            drawContent()
            if(enabledMotion && radius.value<1f)drawCircle(Color.White.copy(alpha=1f-radius.value),size.width*radius.value,blendMode=BlendMode.Difference)
        }.clickable(interactionSource=interaction,indication=null,enabled=enabled,role=Role.Button){if(enabledMotion)buzz(view);click()}
        .padding(horizontal=if(small)14.dp else 20.dp,vertical=if(small)8.dp else 12.dp),contentAlignment=Alignment.Center){
        Px(label,if(small)16 else 19,front,true,center=true)
    }
}
@Composable fun Wide(label:String,primary:Boolean=true,enabled:Boolean=true,click:()->Unit)=Action(label,Modifier.fillMaxWidth(),primary,enabled,click=click)
@Composable fun Panel(modifier:Modifier=Modifier,click:(()->Unit)?=null,content:@Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().arrive().clip(cardShape).background(card).border(1.dp,edge,cardShape)
        .then(if(click!=null)Modifier.clickable(onClick=click) else Modifier).padding(17.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}
@Composable fun Form(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
    ScrollForm(modifier,content)
}
@Composable fun Head(title:String,back:(()->Unit)?=null,end:@Composable RowScope.()->Unit={}) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        if(back!=null) Action("Back",primary=false,small=true,click=back)
        Px(title,if(back==null)34 else 26,bold=true,modifier=Modifier.weight(1f))
        end()
    }
}
@Composable fun SwitchRow(label:String,checked:Boolean,set:(Boolean)->Unit) {
    val view=LocalView.current
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(checked,role=Role.Switch){buzz(view);set(it)},verticalAlignment=Alignment.CenterVertically) {
        Copy(label,Modifier.weight(1f).padding(end=8.dp),fg,15)
        SwitchInk(checked)
    }
}
@Composable fun Chips(items:List<String>,selected:(String)->Boolean,choose:(String)->Unit) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        items.forEach{item->Action(item,primary=selected(item),small=true){choose(item)}}
    }
}
@Composable fun Field(value:String,hint:String,secret:Boolean=false,number:Boolean=false,multi:Boolean=false,max:Int=512,update:(String)->Unit) {
    val textColor=fg
    Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
        Tag(hint)
        BasicTextField(value,{v->if(v.length<=max && (!number || v.all{it.isDigit()}))update(v)},
            Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(bg).border(1.dp,edge,RoundedCornerShape(15.dp))
                .semantics{contentDescription=hint}.heightIn(min=50.dp).padding(horizontal=15.dp,vertical=13.dp),
            singleLine=!multi,minLines=if(multi)2 else 1,maxLines=if(multi)5 else 1,textStyle=TextStyle(color=textColor,fontSize=16.sp,lineHeight=22.sp,fontFamily=FontFamily.SansSerif),
            keyboardOptions=KeyboardOptions(keyboardType=when{number->KeyboardType.Number;secret->KeyboardType.Password;else->KeyboardType.Text},imeAction=if(multi)ImeAction.Default else ImeAction.Done),
            visualTransformation=if(secret)PasswordVisualTransformation() else VisualTransformation.None,cursorBrush=SolidColor(textColor))
    }
}
@Composable fun Bar(fraction:Float,modifier:Modifier=Modifier) {
    val amount by animateFloatAsState(fraction.coerceIn(0f,1f),if(motion)tween(440) else snap(),label="bar")
    Box(modifier.fillMaxWidth().height(7.dp).clip(tagShape).background(edge)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(amount).clip(tagShape).background(fg))
    }
}
@Composable fun Confirm(title:String,message:String,yes:String,cancel:()->Unit,accept:()->Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest=cancel) {
        Panel { Px(title,25,bold=true);Copy(message);Wide(yes,click=accept);Wide("Cancel",false,click=cancel) }
    }
}
@Composable fun AppBadge(pkg:String,size:Int=36){
    val icon=Store.installed.find{it.pkg==pkg}?.icon
    if(icon!=null)Image(icon.asImageBitmap(),label(pkg),Modifier.size(size.dp))
    else Box(Modifier.size(size.dp).clip(CircleShape).background(edge),contentAlignment=Alignment.Center){Px(label(pkg).take(1),16)}
}
@Composable fun Faces(pkgs:Collection<String>){
    Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
        pkgs.take(5).forEach{AppBadge(it,31)}
        if(pkgs.size>5)Px("+${pkgs.size-5}",16)
    }
}

@Composable fun Telly(anim:String,size:Int=112,dark:Boolean=night) {
    val mode=if(dark)"dark" else "light"
    val active=motion
    val img=remember(anim,mode){Store.app.assets.open("${anim}_$mode.png").use{BitmapFactory.decodeStream(it).asImageBitmap()}}
    var frame by remember(anim){mutableIntStateOf(0)}
    LaunchedEffect(img,active) {
        if(!active){frame=0;return@LaunchedEffect}
        val start=android.os.SystemClock.uptimeMillis()
        while(true){
            frame=(((android.os.SystemClock.uptimeMillis()-start)*12/1000)%(img.height/48)).toInt()
            delay(83)
        }
    }
    Canvas(Modifier.size(size.dp).semantics{contentDescription="Telly · $anim"}){
        drawImage(img,srcOffset=IntOffset(0,frame*48),srcSize=IntSize(48,48),dstSize=IntSize(this.size.width.roundToInt(),this.size.height.roundToInt()),filterQuality=FilterQuality.None)
    }
}
internal data class MarkPart(val kind:String,val attrs:Map<String,String>,val path:android.graphics.Path?)
internal fun logoParts(dark:Boolean):List<MarkPart> {
    val parts=mutableListOf<MarkPart>()
    Store.app.assets.open(if(dark)"hold-logo-white.svg" else "hold-logo.svg").use{stream->
        val p=Xml.newPullParser()
        p.setInput(stream,"UTF-8")
        while(p.eventType!=XmlPullParser.END_DOCUMENT){
            if(p.eventType==XmlPullParser.START_TAG && p.name in setOf("path","rect","line","circle")) {
                val a=(0 until p.attributeCount).associate{p.getAttributeName(it) to p.getAttributeValue(it)}
                parts+=MarkPart(p.name,a,a["d"]?.let{PathParser.createPathFromPathData(it)})
            }
            p.next()
        }
    }
    return parts
}
internal fun drawLogo(cv:android.graphics.Canvas,parts:List<MarkPart>,paint:Paint,p:Float){
            val door=sin(((p-.21f)/.79f).coerceIn(0f,1f)*PI).toFloat()
            parts.forEachIndexed{i,part->
                cv.save()
                val a=part.attrs
                fun v(k:String)=a.getValue(k).toFloat()
                val arrive=FastOutSlowInEasing.transform(((p-.036f*(if(i>4)1 else i))/.32f).coerceIn(0f,1f))
                paint.alpha=(arrive*255).toInt()
                cv.translate(0f,(1-arrive)*58)
                paint.style=if("stroke" in a)Paint.Style.STROKE else Paint.Style.FILL
                paint.strokeWidth=a["stroke-width"]?.toFloat()?:0f
                when(part.kind) {
                    "path" -> {
                        val segments=Regex("-?[0-9.]+").findAll(a.getValue("transform")).map{it.value.toFloat()}.toList()
                        cv.translate(segments[0],segments[1]);cv.scale(segments[2],segments[3])
                        cv.drawPath(part.path!!,paint)
                    }
                    "rect" -> cv.drawRoundRect(v("x"),v("y"),v("x")+v("width"),v("y")+v("height"),v("rx"),v("rx"),paint)
                    "line" -> cv.drawLine(v("x1")-door*61,v("y1"),v("x2")-door*61,v("y2"),paint)
                    "circle" -> cv.drawCircle(v("cx")-door*51,v("cy"),v("r"),paint)
                }
                cv.restore()
            }
}
@Composable fun Mark(modifier:Modifier=Modifier,animate:Boolean=true) {
    val dark=night
    val ink=fg.toArgb()
    val parts=remember(dark){logoParts(dark)}
    val logoBrush=remember{Paint(Paint.ANTI_ALIAS_FLAG)}
    val progress=remember{Animatable(0f)}
    val go=animate && motion
    LaunchedEffect(go){if(go)progress.animateTo(1f,tween(1450,easing=LinearEasing))else progress.snapTo(1f)}
    Canvas(modifier.aspectRatio(1240f/360f).semantics{contentDescription="HOLD//"}) {
        drawIntoCanvas{cc->
            val cv=cc.nativeCanvas
            cv.save()
            cv.scale(size.width/1240,size.height/360)
            val paint=logoBrush.apply{color=ink}
            val p=if(go)progress.value else 1f
            drawLogo(cv,parts,paint,p)
            cv.restore()
        }
    }
}
