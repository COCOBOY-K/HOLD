package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun VaultCard(){
    val t=LocalTimeNow.current
    val balance=Store.s.bank(t)
    val max=(balance/MIN).toInt()
    val ink=fg
    var open by remember{mutableStateOf(false)}
    Panel{
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Canvas(Modifier.size(58.dp)){
                val pen=Stroke(2.dp.toPx())
                drawRect(ink,Offset(3f,3f),androidx.compose.ui.geometry.Size(size.width-6,size.height-6),style=pen)
                drawCircle(ink,size.width*.31f,style=pen)
                drawCircle(ink,4.dp.toPx())
                repeat(4){
                    val v=it*PI/2+PI/4
                    drawLine(ink,center,center+Offset(cos(v).toFloat(),sin(v).toFloat())*(size.width*.22f),pen.width)
                }
            }
            Column(Modifier.weight(1f)){
                Tag("Pass vault")
                Px(left(balance),32,bold=true)
            }
            Px("+---+\n|(*)|\n+---+",16,muted)
        }
        Copy(if(max==0)"End a Pass early. Once you save a full minute, it’s yours to spend." else bankTerms)
        Wide("Use vault",enabled=max>0){open=true}
    }
    if(open){
        ModalBottomSheet(onDismissRequest={open=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=bg,contentColor=fg){
            VaultContent(max){open=false}
        }
    }
}

@Composable private fun VaultContent(max:Int,close:()->Unit){
    var app by remember{mutableStateOf<Launchable?>(null)}
    var query by remember{mutableStateOf("")}
    var amount by remember(max){mutableIntStateOf(min(1,max))}
    var error by remember{mutableStateOf("")}
    val view=LocalView.current
    val target=app
    val ink=fg
    val dim=edge
    val c=androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal=22.dp).navigationBarsPadding().imePadding(),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Px("Use vault",26,bold=true)
            Action("Cancel",primary=false,small=true,click=close)
        }
        if(max==0)Copy("No whole minutes left.")
        else if(target==null){
            Field(query,"Find an app",max=80){query=it}
            val apps=Store.installed.filter{it.label.contains(query,true)}
            if(apps.isEmpty())Copy("No matching apps.")
            LazyColumn(Modifier.heightIn(max=360.dp)){
                items(apps,key={it.pkg}){a->
                    Row(Modifier.fillMaxWidth().clickable{app=a;error=""}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                        AppBadge(a.pkg,34)
                        Px(a.label,19)
                    }
                }
            }
        }else Column(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
            Action(target.label.take(24)+" / Change",primary=false,small=true){app=null}
            fun select(n:Int){
                val next=n.coerceIn(1,max)
                if(amount!=next){amount=next;buzz(view)}
            }
            Box(Modifier.size(218.dp).semantics{
                contentDescription="Vault minutes"
                progressBarRangeInfo=ProgressBarRangeInfo(amount.toFloat(),1f..max.toFloat(),(max-2).coerceAtLeast(0))
                setProgress{select(it.roundToInt());true}
            }.pointerInput(max){
                awaitEachGesture{
                    val down=awaitFirstDown()
                    val center=Offset(size.width/2f,size.height/2f)
                    fun update(pos:Offset){
                        val v=pos-center
                        if(v.getDistance()>size.width*.23f)select(ringMinutes(v.x,v.y,max))
                    }
                    down.consume()
                    update(down.position)
                    while(true){
                        val change=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                        if(!change.pressed)break
                        change.consume()
                        update(change.position)
                    }
                }
            },contentAlignment=Alignment.Center){
                Canvas(Modifier.fillMaxSize().padding(15.dp)){
                    val ratio=amount.toFloat()/max
                    val pen=Stroke(10.dp.toPx(),cap=StrokeCap.Round)
                    drawCircle(dim,style=pen)
                    drawArc(ink,-90f,360*ratio,false,style=pen)
                    val angle=ratio*2*PI
                    drawCircle(ink,10.dp.toPx(),center+Offset(sin(angle).toFloat(),-cos(angle).toFloat())*(size.width/2))
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Px("$amount",48,bold=true)
                    Copy("of $max min")
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Action("- 1",primary=false,small=true,enabled=amount>1){select(amount-1)}
                Action("+ 1",primary=false,small=true,enabled=amount<max){select(amount+1)}
            }
            Copy("Vault time can’t be banked again.")
            if(error.isNotEmpty())Copy(error)
            Wide("Go",enabled=amount in 1..max){
                val before=Store.s
                val next=before.spendVault(target.pkg,amount,now())
                if(!canEnforce(c))error="Restore protection in Permissions first."
                else if(next==null)error="Check your balance, active Pass, Focus or cooldown."
                else{
                    Store.put(next)
                    if(openApp(c,target.pkg))close()
                    else{Store.put(before);error="Couldn’t open the app. No time spent."}
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
