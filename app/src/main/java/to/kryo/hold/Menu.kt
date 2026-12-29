package to.kryo.hold

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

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
