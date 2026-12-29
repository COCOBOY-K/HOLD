package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

val notes=linkedMapOf(
    "Limits" to "One daily budget. Midnight refills it. Telly does not take requests.",
    "Groups" to "Several apps, one clock. Changing feeds won’t buy you time.",
    "Schedules" to "Pick days and hours to close the door. Overnight shifts count too.",
    "Check In" to "Time’s up. Tell Telly what you need, or leave with your dignity.",
    "Pass" to "A timed visit for one job. Pull the ticket to start. The clock pauses when you leave.",
    "Hold" to "A little time outside. Wait for the cooldown before checking in again.",
    "Emergency Pass" to "One pausable 24-hour balance per month. Overrides everything. Pause it to save the rest.",
    "Focus" to "Close selected apps for a work session. Telly naps. You do the work.",
    "Quarter popups" to "A small hello at 25%, 50% and 75%. Swipe it away. Telly can take it.",
    "Countdown" to "Thirty seconds left. That’s your cue to wrap up, not start a trilogy.",
    "Live usage" to "A quiet timer in your notifications. Shared apps all spend the same minutes.",
    "Local AI" to "Low is quick, Mid balances speed and judgement, High needs more RAM. Offline rules cover sick days.",
    "API key" to "Your chosen provider judges the reason you send. It may charge you. Rules cover outages.",
    "Both" to "Cloud first, then your local model, then rules. Three chances for a straight answer.",
    "Evidence" to "Friend sent something? Show the item link. A short Pass pauses on leaving. Address claims need a street and number.",
    "Gradual plans" to "Start with what you use. Trim a little each week. Your floor is final, even for Telly."
)
@Composable fun Explain(vararg keys:String){
    var open by remember{mutableStateOf(false)}
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Telly("look",37)
        Action("What is this?",primary=false,small=true){open=true}
    }
    if(open)Dialog(onDismissRequest={open=false}){
        Panel(Modifier.verticalScroll(rememberScrollState())){
            Telly("wave",60)
            keys.forEach{Tag(it);Copy(notes.getValue(it),color=fg)}
            Wide("Got it"){open=false}
        }
    }
}
@Composable fun Guide(){
    var current by remember{mutableStateOf("")}
    Form{
        Head("Feature guide",::previous)
        Telly("wave",72)
        notes.forEach{(key,text)->
            Panel(click={current=if(current==key)"" else key}){
                Px((if(current==key)"−  " else "+  ")+key,19)
                if(current==key)Copy(text,Modifier.arrive(key),fg)
            }
        }
    }
}
@Composable fun MainMenu(){
    val s=Store.s
    val t=LocalTimeNow.current
    Form{
        Head("Menu",::previous){Telly("greet",52)}
        Panel{
            Wide("Settings"){go("Settings")}
            Wide("AI mode & model   /   ${s.profile.brain}",false){go("Brain")}
            Wide("Permissions   /   ${if(missing(Store.app) in listOf(null,"Choose apps"))"Ready" else "Review"}",false){go("Permissions")}
            Wide("Gradual decrease plans",false){go("Plans")}
            Wide("Export & import",false){go("Data")}
            SwitchRow("Reduce Animation",s.reduced){v->Store.edit{it.copy(reduced=v)}}
        }
        EmergencyCard()
        Wide("What is this?",false){go("Guide")}
        Wide("About HOLD//",false){go("About")}
    }
}
@Composable fun AboutPage(){
    Form{
        Head("About",::previous)
        Panel{
            Mark(Modifier.fillMaxWidth(.7f))
            Px("One question before you scroll.",23,bold=true)
            Px("HOLD// ${BuildConfig.VERSION_NAME}",20)
            Copy("Made by COCOBOY.K// as a Kryoto community project.")
            val uri=androidx.compose.ui.platform.LocalUriHandler.current
            Wide("GitHub releases",false){uri.openUri("https://github.com/COCOBOY-K/HOLD/releases/")}
            Telly("dance",100)
        }
    }
}
