package to.kryo.hold

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

@Composable fun ScrollForm(modifier:Modifier,content:@Composable ColumnScope.()->Unit){
    val scroll=rememberScrollState()
    val key=LocalPage.current
    val current=LocalLive.current
    val live=motion
    val replay=Navigation.replay
    val view=LocalView.current
    val scope=rememberCoroutineScope()
    var offset by remember{mutableFloatStateOf(0f)}
    val unit=LocalDensity.current.density
    val pull=remember(key,live){
        object:NestedScrollConnection{
            override fun onPreScroll(available:Offset,source:NestedScrollSource):Offset{
                if(!live || key !in tabs || source!=NestedScrollSource.UserInput || scroll.value>0)return Offset.Zero
                if(available.y<0 && offset==0f)return Offset.Zero
                offset=(offset+available.y*.5f).coerceIn(0f,unit*92)
                return Offset(0f,available.y)
            }
            override suspend fun onPreFling(available:Velocity):Velocity{
                val refresh=offset>=62*unit
                if(refresh){
                    buzz(view)
                    Meter.sync(true)
                    Store.refreshApps()
                }
                if(offset>0)scope.launch{
                    if(refresh)delay(220)
                    animate(offset,0f,animationSpec=spring(.76f,340f)){v,_->offset=v.coerceAtLeast(0f)}
                }
                return Velocity.Zero
            }
        }
    }
    LaunchedEffect(replay){
        if(current && key==Navigation.repeatTab && scroll.value>0){
            if(live)scroll.animateScrollTo(0,tween(400)) else scroll.scrollTo(0)
        }
    }
    Box(modifier.fillMaxSize().clipToBounds().nestedScroll(pull)){
        if(offset>0 && live)Signal(Modifier.fillMaxWidth().height(80.dp),FieldType.Refresh)
        Column(Modifier.fillMaxSize().graphicsLayer{translationY=if(live)offset else 0f}.background(bg)
            .verticalScroll(scroll).padding(horizontal=21.dp).padding(top=18.dp,bottom=30.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp),content=content)
    }
}
@Composable fun SwitchInk(checked:Boolean){
    val active=motion
    val value by animateFloatAsState(if(checked)1f else 0f,if(active)spring(.55f,510f) else snap(),label="switch")
    val a=reveal(checked,490)
    val color=fg
    val off=edge
    val light=bg
    Canvas(Modifier.size(52.dp,30.dp)){
        val v=value.coerceIn(0f,1f)
        drawRoundRect(lerp(off,color,v),cornerRadius=CornerRadius(size.height*.5f))
        val x=(15+22*value)*density
        drawCircle(lerp(color,light,v),11.dp.toPx(),Offset(x,center.y))
        if(checked && a.value<1f)for(i in 0..7){
            val angle=i*.7854f
            val radius=(10+16*a.value)*density
            drawRect(color,Offset(x+radius*cos(angle),center.y+radius*sin(angle)),Size(2.dp.toPx(),2.dp.toPx()),alpha=1-a.value)
        }
    }
}
@Composable fun Granted(n:Int) {
    val live=LocalLive.current
    val view=LocalView.current
    val a=reveal(n,680,90)
    val color=fg
    LaunchedEffect(n){if(live && motionAllowed()){delay(180);buzz(view)}}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
        Canvas(Modifier.size(62.dp)){
            val v=a.value
            val f=min(v*1.9f,1f)
            val u=size.width
            val hit=Offset(u*.44f,u*.67f)
            val begin=Offset(u*.24f,u*.47f)
            val end=Offset(u*.78f,u*.31f)
            for(i in 0..18){
                if(i/18f>f)continue
                val at=if(i<=7)begin+(hit-begin)*(i/7f) else hit+(end-hit)*((i-7)/11f)
                drawRect(color,at,Size(4.dp.toPx(),4.dp.toPx()))
            }
            if(v>.44f)for(i in 0..15){
                val radius=(v-.32f)*u*(.5f+.48f*hash(i,n,1))
                val k=i*.3927f
                drawRect(color,center+Offset(cos(k),sin(k))*radius,Size(2.dp.toPx(),2.dp.toPx()),alpha=1-v)
            }
        }
        Telly(if(n%2==0)"greet" else "dance",65)
    }
}
private fun motionAllowed()= !Store.s.reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
@Composable fun Strictness(p:Profile){
    val view=LocalView.current
    val value by rememberUpdatedState(p.strict)
    val on=motion
    val position by animateFloatAsState(max(0,p.strict-1)/4f,if(on)spring(.65f,720f) else snap(),label="strictness")
    val ink=fg
    val back=edge
    val inverse=bg
    fun choose(i:Int){
        if(i==value)return
        buzz(view)
        Store.profile{it.copy(strict=i)}
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Telly(listOf("greet","love","wave","think","waiting","sleep")[p.strict.coerceIn(0,5)],78)
        Column(Modifier.weight(1f)){
            Tag("Strictness")
            AnimatedLabel(p.strict.toString()){key->
                val k=key.toInt()
                if(k==0)Copy("Choose how hard it should be to get a Pass.")
                else Column{
                    Px("$k of 5 · ${levels[k-1]}",18,bold=true)
                    Copy("“${hints[k-1]}”")
                }
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(50.dp).semantics{
        contentDescription="Strictness"
        progressBarRangeInfo=ProgressBarRangeInfo(p.strict.coerceAtLeast(1).toFloat(),1f..5f,3)
        setProgress{choose(it.roundToInt().coerceIn(1,5));true}
    }.pointerInput(Unit){
        awaitEachGesture{
            val d=awaitFirstDown()
            val margin=16.dp.toPx()
            fun index(x:Float)=((x-margin)*4/(size.width-2*margin)).roundToInt().coerceIn(0,4)+1
            d.consume()
            choose(index(d.position.x))
            while(true){
                val c=awaitPointerEvent().changes.firstOrNull{it.id==d.id}?:break
                if(!c.pressed || c.isConsumed)break
                c.consume()
                choose(index(c.position.x))
            }
        }
    }){
        val m=16.dp.toPx()
        val w=size.width-2*m
        val x=position*w+m
        val y=center.y
        val thick=17.dp.toPx()
        drawLine(back,Offset(m,y),Offset(size.width-m,y),thick,StrokeCap.Round)
        if(p.strict>0)drawLine(ink,Offset(m,y),Offset(x,y),thick,StrokeCap.Round)
        for(i in 0..4)drawCircle(if(i<=p.strict-1)inverse else ink,1.8.dp.toPx(),Offset(m+i*w*.25f,y))
        if(p.strict>0){
            drawRect(ink,Offset(x-10*density,y-13*density),Size(20*density,26*density))
            drawRect(inverse,Offset(x-3*density,y-3*density),Size(6*density,6*density))
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        (1..5).forEach{n->Action(n.toString(),Modifier.weight(1f),n==p.strict,small=true){Store.profile{it.copy(strict=n)}}}
    }
}
@Composable fun MinuteWheel(value:String,set:(String)->Unit){
    val initial=(value.toIntOrNull()?:1).coerceIn(1,1440)
    val list=rememberLazyListState(initial-1)
    val view=LocalView.current
    val live=motion
    val scope=rememberCoroutineScope()
    val change by rememberUpdatedState(set)
    val current by rememberUpdatedState(value)
    val center by remember{derivedStateOf{
        val info=list.layoutInfo
        val middle=(info.viewportStartOffset+info.viewportEndOffset)/2
        info.visibleItemsInfo.minByOrNull{abs(it.offset+it.size/2-middle)}?.index?.plus(1)?:initial
    }}
    val rolling=list.isScrollInProgress
    LaunchedEffect(center){if(list.isScrollInProgress)buzz(view)}
    LaunchedEffect(initial){if(!list.isScrollInProgress && initial!=center)list.scrollToItem(initial-1)}
    LaunchedEffect(list){
        var scrolled=false
        snapshotFlow{list.isScrollInProgress}.collect{active->
            if(!active && scrolled && current!=center.toString())change(center.toString())
            scrolled=active
        }
    }
    Box(Modifier.fillMaxWidth().height(62.dp).clip(tagShape).background(bg).border(1.dp,edge,tagShape),contentAlignment=Alignment.Center){
        Box(Modifier.size(63.dp,46.dp).background(fg,tagShape))
        BoxWithConstraints(Modifier.fillMaxSize()){
            val side=(maxWidth-64.dp)/2
            LazyRow(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(horizontal=side),flingBehavior=rememberSnapFlingBehavior(list)){
                items(1440){i->
                    val chosen=i+1==center
                    Box(Modifier.width(64.dp).fillMaxHeight().clickable{
                        scope.launch{if(live)list.animateScrollToItem(i) else list.scrollToItem(i);change((i+1).toString())}
                    },contentAlignment=Alignment.Center){
                        val digits=(i+1).toString()
                        val text=if(live && rolling && chosen)digits.dropLast(1)+"#%*/"[i%4] else digits
                        Px(text,if(chosen)21 else 16,if(chosen)bg else muted,chosen)
                    }
                }
            }
        }
    }
}
@Composable fun PickerBadge(selected:Boolean,pkg:String,index:Int){
    val f=reveal(selected,350)
    val ink=fg
    Box(Modifier.size(42.dp).arrive(pkg,index,3),contentAlignment=Alignment.Center){
        AppBadge(pkg,34)
        if(selected)Canvas(Modifier.matchParentSize()){
            val w=size.width
            for(i in 0..24){
                if(i/24f>f.value)break
                val k=i%6*w/6
                val v=when(i/6){0->Offset(k,0f);1->Offset(w,k);2->Offset(w-k,w);else->Offset(0f,w-k)}
                drawRect(ink,v,Size(1.7f*density,1.7f*density))
            }
        }
    }
}
@Composable fun CheckPixel(on:Boolean){
    val ink=bg
    val a=reveal(on,290)
    if(on)Canvas(Modifier.size(17.dp)){
        for(i in 0..10)if(i<=10*a.value)drawRect(ink,Offset((1+i*1.3f)*density,(if(i<4)7f+i else 11-(i-4)*1.3f)*density),Size(2.6f*density,2.6f*density))
    }
}
@Composable fun SwipeEdit(key:String,open:()->Unit,content:@Composable ()->Unit){
    val live=motion
    val v=LocalView.current
    var x by remember(key){mutableFloatStateOf(0f)}
    val latest by rememberUpdatedState(open)
    val amount by animateFloatAsState(x,if(live)spring(.8f,850f) else snap(),label="edit")
    Box(Modifier.fillMaxWidth().clip(cardShape).background(fg).pointerInput(key){
        awaitEachGesture{
            val down=awaitFirstDown(false)
            if(down.position.x<size.width*.58f || down.position.x>size.width-18.dp.toPx())return@awaitEachGesture
            var fired=false
            while(true){
                val c=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                if(!c.pressed || c.isConsumed)break
                val delta=c.position-down.position
                if(abs(delta.y)>viewConfiguration.touchSlop && x==0f || delta.x>0)break
                if(-delta.x<viewConfiguration.touchSlop && x==0f)continue
                c.consume()
                x=(delta.x/density).coerceIn(-124f,0f)
                if(-x>68 && !fired){buzz(v);fired=true}
            }
            if(x< -68f)latest()
            x=0f
        }
    }){
        if(amount<0)Px(if(amount< -78)":: Edit >" else "Edit",16,bg,modifier=Modifier.align(Alignment.CenterEnd).padding(end=14.dp))
        Box(Modifier.graphicsLayer{translationX=amount*density}.background(bg)){content()}
    }
}
@Composable fun CountValue(v:Int,period:String){
    val a=reveal(period,770)
    androidx.compose.material3.Text((a.value*v).roundToInt().toString(),fontFamily=pixel,fontSize=20.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,color=fg)
}
@Composable fun CountTotal(v:Long,period:String,size:Int){
    val a=reveal(period,830)
    androidx.compose.material3.Text(span(if(a.value==1f)v else (a.value*v).toLong()),fontFamily=pixel,fontSize=size.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,color=fg)
}
@Composable fun DitherBar(i:Int,ratio:Float,period:String,selected:Boolean,positive:Boolean){
    val a=reveal(period,540,min(i*43,460))
    val color=if(selected)fg else if(positive)muted else edge
    Canvas(Modifier.fillMaxSize()){
        val h=2*density+(size.height-2*density)*ratio*a.value
        val top=size.height-h
        val border=if(a.value<1f)min(16*density,h)*(1-a.value) else 0f
        drawRoundRect(color,Offset(0f,top+border),Size(size.width,h-border),CornerRadius(3*density))
        if(border>0f)for(x in 0 until (size.width/density).toInt() step 2)for(y in 0 until (border/density).toInt() step 2){
            if(dither(x/2,y/2,i)<(y*density/border))drawRect(color,Offset(x*density,top+y*density),Size(density,density))
        }
    }
}
@Composable fun StreakDots(n:Int) {
    val a=reveal(n,950)
    val ink=fg
    val base=edge
    Canvas(Modifier.fillMaxWidth().height(16.dp)){
        for(i in 0..6){
            val q=((a.value-.07f*i)*2).coerceIn(0f,1f)
            val v=if(i<n)sin(3.14159f*q) else 0f
            drawCircle(if(i<n)ink else base,(3+v*2)*density,Offset(size.width*(i+.5f)/7,center.y))
        }
    }
}
