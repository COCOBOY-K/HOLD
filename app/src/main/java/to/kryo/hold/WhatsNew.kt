package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

private val highlights=listOf(
    "Shizuku can “Set it up for me”, or you can walk through each permission yourself.",
    "Overlay is now required so Telly can pop over your apps.",
    "Feature explanations in Telly’s voice throughout the app.",
    "Select all apps, sorted most used first.",
    "A new menu on Today.",
    "Pass popup and live Pass notification.",
    "See remaining time in a live notification while using a limited app.",
    "AI gradual decrease plans let Telly taper your limit week by week.",
    "Choose Center, Split, Minimal or Ring during Focus setup in onboarding.",
    "Focus fills the screen, including the notch area.",
    "Boot goes straight into the app when the animation ends.",
    "PiP fix — HOLD// pauses playback and shows Telly over the video when your limit hits.",
    "HOLD// checks daily for new versions. You can turn this off in Settings."
)

@Composable fun WhatsNew(onClose:()->Unit){
    Dialog(onDismissRequest=onClose){
        Panel{
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){Telly("greet",84)}
            Px("What's new in ${BuildConfig.VERSION_NAME}",27,bold=true)
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(9.dp)){
                highlights.forEach{item->
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Box(Modifier.padding(top=6.dp).size(5.dp).background(fg))
                        Copy(item,color=fg)
                    }
                }
            }
            Wide("Got it",click=onClose)
        }
    }
}
