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
    "Bank unused Pass time. Open the vault, pick an app and turn the dial to spend it.",
    "I choose one video or a timer. YouTube gets two extra minutes when I can read the length.",
    "Two other videos end a Pass. Expired tickets can’t pay out twice.",
    "I remember early finishes, repeat reasons, night hours and your daily snooze.",
    "Halfway Focus coaching, a smarter widget and a private Sunday recap in Insights.",
    "Settings replaces Menu. Setup explains privacy, checks notifications and moves on when Shizuku finishes."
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
