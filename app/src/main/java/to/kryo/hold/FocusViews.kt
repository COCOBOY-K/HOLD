package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*

enum class FocusView(val title:String){
    Center("Center"), Split("Split / Telly hero"), Minimal("Minimal"), Ring("Ring")
}

fun State.selectedFocusView()=FocusView.entries.firstOrNull{it.name==focusView}?:FocusView.Center

@Composable fun FocusViewPicker(){
    val selected=Store.s.selectedFocusView()
    val view=LocalView.current
    val time=phaseClock()
    val seconds=remember(time){derivedStateOf{time.floatValue.toInt()}}
    Column(Modifier.fillMaxWidth().selectableGroup(),verticalArrangement=Arrangement.spacedBy(10.dp)){
        FocusView.entries.chunked(2).forEach{row->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                row.forEach{choice->
                    val active=choice==selected
                    Column(Modifier.weight(1f).clip(cardShape).border(if(active)2.dp else 1.dp,if(active)fg else edge,cardShape)
                        .selectable(active,role=Role.RadioButton){
                            if(!active){buzz(view);Store.edit{it.copy(focusView=choice.name)}}
                        }.padding(7.dp)){
                        HoldTheme(true){
                            Box(Modifier.fillMaxWidth().height(128.dp).clip(cardShape).background(Color.Black).clearAndSetSemantics{}){
                                Flux(Field.Focus,Modifier.matchParentSize())
                                MiniFocusView(choice,seconds)
                            }
                        }
                        Row(Modifier.fillMaxWidth().heightIn(min=45.dp).padding(horizontal=3.dp),
                            verticalAlignment=Alignment.CenterVertically){
                            Px(choice.title,16,modifier=Modifier.weight(1f))
                            if(active)Box(Modifier.size(23.dp).background(fg,tagShape),contentAlignment=Alignment.Center){CheckPixel(true)}
                        }
                    }
                }
            }
        }
        Copy(when(selected){
            FocusView.Center->"Big countdown, with apps and controls underneath."
            FocusView.Split->"Telly above your timer in portrait, beside it in landscape."
            FocusView.Minimal->"Tap the timer to pause or resume. Swipe up to end."
            FocusView.Ring->"A ring drains as the current round or break counts down."
        })
    }
}

@Composable private fun BoxScope.MiniFocusView(choice:FocusView,time:androidx.compose.runtime.State<Int>){
    val seconds=25*60-time.value%120
    val timer=left(seconds*1000L)
    val wide=androidx.compose.ui.platform.LocalConfiguration.current.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val controls:@Composable ()->Unit={
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf("Pause","End early").forEach{Px(it,10,Color.White,modifier=Modifier.background(Color(0xff303030),tagShape).padding(4.dp))}
        }
    }
    when(choice){
        FocusView.Center->Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
            Px(timer,30,Color.White)
            Telly("sleep",31,true)
            Px("■  ■  ■",10,Color.White)
            controls()
        }
        FocusView.Split->{
            val clock:@Composable ()->Unit={Column(horizontalAlignment=Alignment.CenterHorizontally){Px(timer,22,Color.White);controls()}}
            if(wide)Row(Modifier.align(Alignment.Center).padding(4.dp),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center){clock()}
                Telly("sleep",44,true)
            }else Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
                Telly("sleep",62,true)
                clock()
            }
        }
        FocusView.Minimal->Px(timer,23,Color.White,modifier=Modifier.align(Alignment.BottomStart).padding(8.dp))
        FocusView.Ring->Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(66.dp),contentAlignment=Alignment.Center){
                FocusRing(1f-time.value%120/180f,Modifier.matchParentSize())
                Px(timer,18,Color.White)
            }
            Row(verticalAlignment=Alignment.CenterVertically){Telly("sleep",29,true);Px("■  ■  ■",10,Color.White)}
            controls()
        }
    }
}

@Composable private fun FocusRing(fraction:Float,modifier:Modifier){
    Canvas(modifier.padding(3.dp)){
        val stroke=Stroke(width=3.dp.toPx(),cap=StrokeCap.Round)
        drawArc(Color.White.copy(alpha=.22f),-90f,360f,false,style=stroke)
        if(fraction>0f)drawArc(Color.White,-90f,360f*fraction.coerceIn(0f,1f),false,style=stroke)
    }
}

@Composable private fun SleepingTelly(size:Int){
    if(size<=0)return
    Box{
        Telly("sleep",size,true)
        Box(Modifier.align(Alignment.TopEnd).offset(14.dp,(-12).dp)){SleepPixels()}
    }
}

@Composable fun FocusSessionView(focus:Focus,t:Long,choice:FocusView,status:String,apps:()->Unit,end:()->Unit){
    val timer=left(focus.remaining(t))
    val fontScale=LocalDensity.current.fontScale
    val label=if(focus.paused==null)"Pause" else "Resume"
    val toggle={Store.pauseFocus()}
    val requestEnd by rememberUpdatedState(end)
    val heading:@Composable ()->Unit={Tag("$status   /   ${focus.round} of ${focus.plan.rounds}",color=Color.White)}
    val buttons:@Composable ()->Unit={
        Row(Modifier.widthIn(max=450.dp).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Action(label,Modifier.weight(1f),click=toggle)
            Action("End early",Modifier.weight(1f),false,click=end)
        }
    }
    val appRow:@Composable ()->Unit={
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Faces(focus.plan.apps)
        }
    }
    if(choice==FocusView.Minimal){
        Box(Modifier.fillMaxSize().pointerInput(Unit){
            var distance=0f
            detectVerticalDragGestures(onDragStart={distance=0f},onDragEnd={if(distance>68.dp.toPx())requestEnd()}){change,dy->
                change.consume()
                distance-=dy
            }
        }){
            Column(Modifier.align(Alignment.BottomStart).semantics{
                customActions=listOf(CustomAccessibilityAction("End early"){end();true})
            }.clickable(role=Role.Button,onClickLabel=label,onClick=toggle).padding(6.dp)){
                heading()
                Flap(timer,42,Color.White)
            }
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()){
    val wide=maxWidth>=470.dp && maxWidth>maxHeight
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Action("Today",primary=false,small=true){go("Today")}
            Action("${focus.plan.apps.size} apps",primary=false,small=true,click=apps)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
            val availableWidth=maxWidth
            val availableHeight=maxHeight
            val mascotSize=when{
                availableHeight>=270.dp->112
                availableHeight>=155.dp->60
                else->0
            }
            fun font(width:Float,height:Float,max:Int)=minOf(max.toFloat(),width/(timer.length*.65f*fontScale),height/(1.14f*fontScale))
                .toInt().coerceAtLeast(12)
            val splitClock:@Composable (Float,Float)->Unit={width,height->
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    heading()
                    Flap(timer,font(width,height,78),Color.White)
                }
            }
            when(choice){
                FocusView.Center->Column(horizontalAlignment=Alignment.CenterHorizontally){
                    heading()
                    Flap(timer,font(availableWidth.value,availableHeight.value-mascotSize-64,92),Color.White)
                    SleepingTelly(mascotSize)
                    if(availableHeight>=104.dp)appRow()
                }
                FocusView.Split->{
                    if(wide)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                            splitClock(availableWidth.value*.46f,availableHeight.value-91f)
                            Spacer(Modifier.height(9.dp))
                            buttons()
                        }
                        Box(Modifier.weight(1f),contentAlignment=Alignment.Center){
                            SleepingTelly((availableHeight.value*.84f).toInt().coerceIn(36,244))
                        }
                    }else Column(horizontalAlignment=Alignment.CenterHorizontally){
                        SleepingTelly((availableHeight.value*.52f).toInt().coerceIn(26,252))
                        splitClock(availableWidth.value,availableHeight.value*.32f)
                    }
                }
                FocusView.Ring->{
                    val ringSize=minOf(availableWidth*(if(wide).50f else .87f),
                        availableHeight*(if(wide).88f else .64f),302.dp).coerceAtLeast(44.dp)
                    val duration=(if(focus.resting)focus.plan.rest else focus.plan.minutes)*MIN
                    val ring:@Composable ()->Unit={
                        Box(Modifier.size(ringSize),contentAlignment=Alignment.Center){
                            FocusRing(focus.remaining(t).toFloat()/duration.coerceAtLeast(1L),Modifier.matchParentSize())
                            Column(horizontalAlignment=Alignment.CenterHorizontally){
                                if(ringSize>=155.dp)heading()
                                Flap(timer,font(ringSize.value*.83f,ringSize.value*.42f,64),Color.White)
                            }
                        }
                    }
                    val details:@Composable ()->Unit={
                        Column(horizontalAlignment=Alignment.CenterHorizontally){
                            SleepingTelly(if(wide)mascotSize else minOf(mascotSize,(availableHeight.value*.18f).toInt()))
                            if(wide || availableHeight>=150.dp)appRow()
                        }
                    }
                    if(wide)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(25.dp)){
                        ring();details()
                    }else Column(horizontalAlignment=Alignment.CenterHorizontally){ring();details()}
                }
                FocusView.Minimal->Unit
            }
        }
        if(choice!=FocusView.Split || !wide)buttons()
    }
    }
}
