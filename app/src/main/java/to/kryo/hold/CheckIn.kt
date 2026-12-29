package to.kryo.hold

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.semantics.*
import kotlin.math.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun Bubble(text:String,mine:Boolean) {
    Row(Modifier.fillMaxWidth().arrive(text,0,if(mine)1 else 0),horizontalArrangement=if(mine)Arrangement.End else Arrangement.Start){
        Box(Modifier.fillMaxWidth(.87f).background(if(mine)fg else card,RoundedCornerShape(20.dp)).border(1.dp,if(mine)fg else edge,RoundedCornerShape(20.dp)).padding(horizontal=16.dp,vertical=12.dp)){
            Copy(text,color=if(mine)bg else fg,size=16)
        }
    }
}
@Composable fun Ticket(v:Verdict,until:Long,pkg:String,start:()->Unit) {
    val t=LocalTimeNow.current
    val back=if(v.pass)Color.Black else Color.White
    val ink=if(v.pass)Color.White else Color.Black
    val line=Color(0xff939393)
    val base=bg
    val live=motion
    val view=LocalView.current
    val scope=rememberCoroutineScope()
    var pull by remember{mutableFloatStateOf(0f)}
    var released by remember{mutableStateOf(false)}
    val latest by rememberUpdatedState(start)
    val offset by animateFloatAsState(if(released)1.65f else pull,if(!live)snap() else if(released)tween(190) else spring(.61f,600f),label="perforation")
    val bits=remember{".+*:/#".toCharArray()}
    val paint=remember{android.graphics.Paint().apply{typeface=android.graphics.Typeface.MONOSPACE;color=0xfff2f2f2.toInt()}}
    fun tear(){
        if(released)return
        released=true
        buzz(view,Pulse.Done)
        if(live)scope.launch{delay(200);latest()}else latest()
    }
    LaunchedEffect(v){if(live){delay(165);buzz(view,Pulse.Stamp)}}
    Box(Modifier.fillMaxWidth().arrive(v,0,if(v.pass)2 else 1).graphicsLayer{
        if(live){translationY=offset*19*density;rotationZ=offset*1.65f;scaleX=1f-offset*.02f}
    }.clip(cardShape).background(back).border(1.dp,line,cardShape)){
        Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Tag(if(v.pass)"Pass" else "Hold",color=ink)
                Px(label(pkg).take(22),16,ink,lines=1)
            }
            Px(if(v.videoMs>0)left(v.budget()) else if(v.pass)"${v.minutes} min" else "Not right now",33,ink,true)
            if(v.pass){
                Px("Bank  /  ${left(Store.s.bank(t))}",17,ink)
                if(v.video){
                    if(v.videoMs>0)Px("Video ${left(v.videoMs)} + 2:00 margin",17,ink)
                    else if(youtube(pkg) && notices(Store.app) && mediaAllowed(Store.app))Copy("Video length + 2:00 margin once playback reports it.",color=ink)
                    Copy(if(notices(Store.app) && mediaAllowed(Store.app))"One video. 60s grace, 120s total. Two other titles in a row end it. Missing details? Timed Pass + End." else "No media access. Timed Pass + End button.",color=ink,size=14)
                }
                if(v.spend>0)Copy("Uses ${v.spend} bank min when started.",color=ink)
            }
            else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                val began=Store.s.cooldown(pkg,t)?.began?:t
                ProgressRing((until-t).toFloat()/(until-began).coerceAtLeast(1),ink)
                Flap(left(until-t),22,ink)
                Px("until ${clock(until)}",17,ink)
            }
            Canvas(Modifier.fillMaxWidth().height(16.dp)){
                val f=if(live)offset else 0f
                val count=(size.width/(9*density)).toInt().coerceAtLeast(1)
                val width=size.width/count
                paint.textSize=10*density
                for(i in 0 until count){
                    val x=i*width
                    if(i>=count*f)drawLine(line,Offset(x,center.y),Offset(x+width*.57f,center.y),density)
                    else {
                        val j=hash(i,7,0)
                        val d=(f-i.toFloat()/count).coerceAtLeast(0f)
                        paint.alpha=((1-d).coerceAtLeast(0f)*225).toInt()
                        drawContext.canvas.nativeCanvas.drawText(bits,i%bits.size,1,x+sin(11*j)*d*10*density,center.y+(j-.6f)*d*76*density,paint)
                    }
                }
            }
            if(v.pass)Box(Modifier.fillMaxWidth().height(52.dp).graphicsLayer{
                if(live){translationY=offset*density*12;alpha=(1f-max(0f,offset-1f)*1.5f).coerceAtLeast(0f)}
            }.clip(tagShape).background(ink).semantics{role=Role.Button;onClick("Start Pass"){tear();true}}
                .pointerInput(v,live){awaitEachGesture{
                    val d=awaitFirstDown()
                    d.consume()
                    var dragging=false
                    var crossed=false
                    while(true){
                        val c=awaitPointerEvent().changes.firstOrNull{it.id==d.id}?:break
                        if(c.isConsumed)break
                        val delta=c.position-d.position
                        if(delta.getDistance()>viewConfiguration.touchSlop)dragging=true
                        pull=max(delta.y/56.dp.toPx(),delta.x/104.dp.toPx()).coerceIn(0f,1.14f)
                        if(pull>=1 && !crossed){buzz(view);crossed=true}
                        c.consume()
                        if(!c.pressed){
                            if(!dragging || pull>=1f)tear()
                            break
                        }
                    }
                    if(!released)pull=0f
                }},contentAlignment=Alignment.Center){
                Px(if(pull>=1)"Release" else "Pull to start  v",18,back,true)
            }else Copy("The app stays closed while this timer runs.",color=ink)
        }
        listOf(Alignment.CenterStart,Alignment.CenterEnd).forEachIndexed{i,a->
            Box(Modifier.align(a).offset(x=if(i==0)(-8).dp else 8.dp,y=20.dp).size(16.dp).background(base,CircleShape).border(1.dp,line,CircleShape))
        }
    }
}

@Composable fun CheckIn(g:Gate,activity:MainActivity,exit:()->Unit) {
    val t=LocalTimeNow.current
    val s=Store.s
    val p=s.profile
    val cooldown=s.cooldown(g.pkg,t)
    var requestBank by rememberSaveable{mutableStateOf(false)}
    var draft by rememberSaveable{mutableStateOf("")}
    var sent by rememberSaveable{mutableStateOf(cooldown?.reason?:"")}
    var editing by rememberSaveable{mutableStateOf(false)}
    var argued by rememberSaveable{mutableStateOf(cooldown?.appeal==true)}
    var need by rememberSaveable{mutableStateOf(Need.None)}
    var proof by remember{mutableStateOf("")}
    var item by remember{mutableStateOf("")}
    var issue by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var verdict by remember{mutableStateOf<Verdict?>(null)}
    val shown=verdict?:cooldown?.let{Verdict(false,0,it.reply,it.source)}
    val scope=rememberCoroutineScope()
    val keyboard=LocalSoftwareKeyboardController.current
    val scroll=rememberScrollState()
    val hold=shown?.pass==false && !editing
    val live=motion
    LaunchedEffect(cooldown?.until){
        if(cooldown==null && verdict?.pass==false && !busy){sent="";editing=false;argued=false;verdict=null}
    }
    fun done(base:Verdict){
        val receipt=if(!base.pass || proof.isBlank())"" else {
            val value=proof.trim()
            val uri=android.net.Uri.parse(value)
            val key=when{
                need==Need.Address->value.lowercase().filter{it.isLetterOrDigit()}
                g.pkg.contains("youtube")->uri.getQueryParameter("v")?:uri.lastPathSegment?:value
                else->value.substringBefore("?").substringBefore("#").trimEnd('/')
            }
            fingerprint(key)
        }
        val watch=videoDecision(sent,item,base.video)
        var v=Store.s.review(g.pkg,sent,base,now(),receipt,requestBank && !watch,watch)
        if(v.pass && watch && youtube(g.pkg)){
            val f=media(Store.app,g.pkg)
            val linked=if(item.isEmpty())null else android.net.Uri.parse(item).let{it.getQueryParameter("v")?:it.lastPathSegment}
            val budget=videoBudget(f.duration)
            if(!f.ad && f.key.isNotEmpty() && budget>0 && (linked==null || linked==f.mediaId)){
                v=v.copy(minutes=ceilMinutes(budget),videoMs=f.duration,reply="One video. I added two minutes to wrap up.")
            }else v=v.copy(reply="One video. I'll set the exact timer when YouTube gives me the length.")
        }
        if(Store.gate!=g)return
        verdict=v
        if(!v.pass)Store.decide(g,sent,v,argued)
        busy=false
        need=Need.None
        proof=""
        issue=""
        scope.launch{delay(120);if(live)scroll.animateScrollTo(0) else scroll.scrollTo(0)}
    }
    fun submit(){
        if(busy || Store.s.cooldown(g.pkg,now())!=null || verdict!=null)return
        keyboard?.hide()
        if(need!=Need.None){
            val text=proof.trim()
            if(need==Need.Address){
                if(!Proof.address(text)){issue="Paste a street and number, or give another reason.";return}
                done(Verdict(true,3,"Three minutes. Get the address, then out.","On-device · address check"))
            }else{
                val minutes=validatedTime(g.pkg,text)
                if(minutes==null){issue="Use a direct HTTPS item link that ${label(g.pkg)} can open. Home and feed links don't count.";return}
                item=text
                done(Verdict(true,minutes,"$minutes minutes for this one item. Leaving pauses the Pass.","On-device · app link"))
            }
            return
        }
        val reason=draft.trim()
        val time=now()
        val spam=Store.s.spam(g.pkg,reason,time)
        Store.edit{it.log(Entry(time,g.pkg,reason,"Attempt"))}
        if(spam || Rules.vague(reason,p.strict)){
            sent=reason
            done(Verdict(false,0,if(spam)"Take a break. Give me one clear reason next time." else "Tell me the specific task next time.","Local rules"))
            return
        }
        val prior=sent
        sent=reason
        draft=""
        argued=editing
        editing=false
        verdict=null
        item=""
        issue=""
        need=Proof.kind(reason)
        if(need!=Need.None)return
        busy=true
        scope.launch{
            val start=android.os.SystemClock.elapsedRealtime()
            val v=Brain.ask(s,reason,g,argued,prior)
            if(live)delay((510-(android.os.SystemClock.elapsedRealtime()-start)).coerceAtLeast(0))
            done(v)
        }
    }
    Flux(when{hold->Field.Quiet;shown?.pass==true->Field.Settled;else->Field.Gate},Modifier.fillMaxSize())
    Column(Modifier.widthIn(max=550.dp).fillMaxSize().verticalScroll(scroll).padding(horizontal=21.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            key(hold){Mark(Modifier.width(90.dp))}
            Px("Ask ${p.name}",22,bold=true,lines=1,modifier=Modifier.weight(1f),center=true)
            Action("Exit",primary=false,small=true,click=exit)
        }
        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
            Telly(when{busy->"think";need!=Need.None->"look";shown?.pass==true && !editing->"love";hold->"sleep";else->"wave"},94)
        }
        GuidanceFor(g.pkg)
        Bubble("What are you opening ${label(g.pkg)} for?",false)
        if(sent.isNotBlank())Bubble(sent,true)
        if(issue.isNotBlank())Copy(issue,color=fg)
        if(busy)Thinking()
        else if(need!=Need.None){
            val address=need==Need.Address
            TypeLine(if(address)"Show me the address." else "Show me.",24)
            Copy(if(address)"Paste the relevant line only. It stays here." else "Paste the item link. Checked on your phone. The timer pauses on leaving. Android can't restrict scrolling inside the app.")
            Composer(proof,if(address)"Street and number" else "Paste item link",{proof=it;issue=""},::submit)
            Wide("I don't have it",false){keyboard?.hide();done(Proof.denied())}
        }else if(shown==null || editing){
            FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Friend sent me something","Need one thing","Just bored").forEach{chip->
                    Action(chip,primary=draft==chip,small=true){draft=chip}
                }
            }
            if(s.bank(t)>=MIN)SwitchRow("Ask to use bank · ${left(s.bank(t))}",requestBank){requestBank=it}
            Copy(bankTerms,size=13)
            Composer(draft,if(editing)"One reply" else "Your reason",{draft=it},::submit)
        }else{
            Box(Modifier.fillMaxWidth(.94f).clip(cardShape).background(card).border(1.dp,edge,cardShape).padding(13.dp).arrive(shown.reply)){
                TypeLine(shown.reply,18,duration=560)
            }
            Copy(shown.source,size=12)
            if(!shown.pass)Copy("Pass bank  /  ${left(s.bank(t))}")
            key(shown,issue){
                Ticket(shown,cooldown?.until?:t,g.pkg){
                    if(Store.gate==g && shown.pass) {
                        if(shown.spend*MIN>Store.s.bank(now())){issue="Bank time expired. Ask again.";verdict=null}
                        else if(item.isNotBlank()){
                            val success=runCatching{activity.startActivity(itemIntent(g.pkg,item))}.isSuccess
                            if(success){
                                Store.decide(g,sent,shown,argued,true)
                                Store.gate=null
                            }else {issue="That link couldn't open. No Pass started.";verdict=null;need=Need.Shared;item=""}
                        }else if(Store.decide(g,sent,shown,argued)!=null)activity.release(g.pkg) else exit()
                    }
                }
            }
            if(!shown.pass)Wide("Done",click=exit)

        }
        if(!busy)EmergencyCard{activity.release(g.pkg)}
    }
}
