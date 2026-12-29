package to.kryo.hold

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*

@Composable fun FocusBuilder() {
    val s=Store.s
    val t=LocalTimeNow.current
    val c=LocalContext.current
    var names by rememberSaveable{mutableStateOf((s.focusApps?:s.apps()).toTypedArray())}
    var duration by rememberSaveable{mutableStateOf("25")}
    var rest by rememberSaveable{mutableStateOf("5")}
    var rounds by rememberSaveable{mutableStateOf("4")}
    var pomo by rememberSaveable{mutableStateOf(false)}
    var title by rememberSaveable{mutableStateOf("")}
    val minutes=duration.toIntOrNull()?:0
    val breakTime=if(pomo)rest.toIntOrNull()?:0 else 5
    val count=if(pomo)rounds.toIntOrNull()?:0 else 1
    val plan=Setup(title.trim(),names.toSet(),minutes,breakTime,count)
    val valid=names.isNotEmpty() && minutes in 1..1440 && breakTime in 1..120 && count in 1..24
    val start:()->Unit={
        if(Store.startFocus(plan))go("Session") else msg("Grant Usage Access and Accessibility first.")
    }
    Form {
        Head("Focus",::previous)
        if(s.focus!=null){Wide("Return to session"){go("Session")};return@Form}
        if(!canEnforce(c))Panel{Px("Not protecting yet",21,bold=true);Copy("Grant Usage Access and connect Accessibility before starting.");Wide("Permissions"){go("Permissions")}}
        if(s.emergency.active(t))Panel{Px("Emergency Pass is active",21,bold=true);Copy("It overrides Focus. Pause it to restore blocking.");Wide("Pause Emergency Pass"){Store.edit{it.emergencyToggle(now())}}}
        if(s.favorites.isNotEmpty()){
            Tag("Favourites")
            s.favorites.forEach{item->
                Panel {
                    Px(item.name,21,bold=true)
                    Copy("${item.rounds} × ${item.minutes} min · ${item.apps.size} apps")
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Action("Load",small=true){title=item.name;duration=item.minutes.toString();pomo=item.rounds>1;rest=item.rest.toString();rounds=item.rounds.toString();names=item.apps.toTypedArray()}
                        Action("Remove",primary=false,small=true){Store.edit{it.copy(favorites=it.favorites-item)}}
                    }
                }
            }
        }
        Panel {
            Tag("Session")
            Chips(listOf("5 min","15 min","25 min","Pomodoro"),{if(pomo)it=="Pomodoro" else it=="$duration min"}){
                pomo=it=="Pomodoro"
                duration=if(pomo)"25" else it.substringBefore(" ")
            }
            Field(duration,"Focus minutes",number=true,max=4){duration=it}
            if(pomo)Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Box(Modifier.weight(1f)){Field(rest,"Break · min",number=true,max=3){rest=it}}
                Box(Modifier.weight(1f)){Field(rounds,"Rounds",number=true,max=2){rounds=it}}
            }
            if(!valid)Copy("Pick apps, 1–1,440 minutes, a 1–120 min break and 1–24 rounds.")
            SwitchRow("Keep screen on",s.keepOn){b->Store.edit{it.copy(keepOn=b)}}
        }
        Copy("${names.size} apps · Focus overrides earlier Passes. An Emergency Pass always takes priority.")
        Wide("Start Focus",enabled=valid && canEnforce(c) && !s.emergency.active(t),click=start)
        Panel {
            Field(title,"Favourite name",max=60){title=it}
            Wide("Save favourite",false,valid && title.isNotBlank()){Store.edit{it.copy(favorites=it.favorites.filterNot{a->a.name==plan.name}+plan)};msg("Favourite saved")}
        }
        Wide("All limited apps",false){names=s.apps().toTypedArray()}
        LaunchedEffect(names.toSet()){Store.edit{it.copy(focusApps=names.toSet())}}
        AppPicker(names.toSet()){names=it.toTypedArray()}
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Session() {
    val s=Store.s
    val f=s.focus
    val t=LocalTimeNow.current
    var confirm by rememberSaveable{mutableStateOf(Store.route=="Stop")}
    var showApps by remember{mutableStateOf(false)}
    val c=LocalContext.current
    BackHandler{go("Today")}
    if(f==null){
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
            Telly("wave",135,true)
            Px(if(s.events.lastOrNull{it.result.startsWith("Focus")}?.result=="Focus complete")"Session complete." else "No active session.",30,bold=true)
            Spacer(Modifier.height(18.dp))
            Action("Done"){go("Today")}
        }
        return
    }
    val status=when{
        !canEnforce(c)->"Protection offline"
        s.emergency.active(t)->"Emergency Pass active"
        f.paused!=null->"Paused"
        f.resting->"Break"
        else -> "Focus"
    }
    Box(Modifier.fillMaxSize().background(Color.Black)){
        Flux(Field.Focus,Modifier.matchParentSize())

        val safeControls=WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
        Box(Modifier.fillMaxSize().windowInsetsPadding(safeControls).padding(horizontal=14.dp,vertical=10.dp)){
            Column(Modifier.fillMaxSize()){
            if(s.coach && f.coachAt(t)){
                Box(Modifier.align(Alignment.CenterHorizontally).background(Color.Black,cardShape).padding(10.dp)){Px(coaching(s.profile.style),16,Color.White,center=true)}
            }
            Box(Modifier.weight(1f)){FocusSessionView(f,t,s.selectedFocusView(),status,{showApps=true},{confirm=true})}}
        }
    }
    if(confirm)Confirm("End Focus?","Protected time will stop now. Your daily limits still apply.","End early",{confirm=false;go("Session")}){Store.stopFocus();go("Today")}
    if(showApps)Confirm("Focus apps",f.plan.apps.joinToString(", "){label(it)},"Done",{showApps=false}){showApps=false}
}
