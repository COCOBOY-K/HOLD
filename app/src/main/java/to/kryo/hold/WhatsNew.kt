package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

private val highlights=listOf(
    "Made by COCOBOY.K// as a Kryoto community project.",
    "Exit and Back play the goodbye wave once, then return home.",
    "Downloads show an ASCII meter, size, speed, Pause and Cancel.",
    "Live timers use plain text and only changed countdown digits flip in the app.",
    "Passes pause when you leave and resume when you return.",
    "Repeated or empty Check Ins trigger a Hold. Cooldowns block retries.",
    "Firm and Very firm require a specific task and evidence when needed.",
    "Focus remembers your app selection. Pick all limited apps in one tap.",
    "Updates now come from github.com/COCOBOY-K/HOLD."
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
