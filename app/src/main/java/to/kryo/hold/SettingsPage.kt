package to.kryo.hold

import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

@Composable fun SettingsPage() {
    val s=Store.s
    val t=LocalTimeNow.current
    var whatsNew by remember{mutableStateOf(false)}
    Form {
        Head("Settings",::previous)
        Wide("What’s new",false){whatsNew=true}
        SwitchRow("Check daily for updates",Updates.automatic){Updates.enable(it)}
        Wide(if(Updates.checking)"Checking..." else "Check for updates",false,!Updates.checking){Store.scope.launch{Updates.check(true)}}
        if(Updates.manualError){
            Copy("GitHub is unreachable. Check your connection or open Releases directly.")
            val uri=androidx.compose.ui.platform.LocalUriHandler.current
            Wide("Open Releases",false){runCatching{uri.openUri("https://github.com/COCOBOY-K/HOLD/releases/")}}
        }
        if(Updates.checkedTag.isNotEmpty())Copy("Latest on COCOBOY-K/HOLD - ${Updates.checkedTag}")
        Wide("What is this?  /  Feature guide",false){go("Guide")}
        Wide("Gradual decrease plans",false){go("Plans")}
        Panel {
            Tag("Protection")
            val missing=missing(Store.app)
            Px(if(missing==null)if(s.emergency.active(t))"Emergency override" else "Connected" else "Not protecting yet",22,bold=true)
            if(missing!=null)Copy("Needed · $missing")
            Wide("Permissions",false){go("Permissions")}
        }
        Panel {
            Tag("Appearance")
            Chips(listOf("System","Light","Dark"),{s.theme==it}){v->Store.edit{it.copy(theme=v)}}
            SwitchRow("Reduce Animation",s.reduced){v->Store.edit{it.copy(reduced=v)}}
            SwitchRow("Haptics",s.haptics){v->Store.edit{it.copy(haptics=v)}}
            Copy("Reduce Animation stops effects and haptics. Timers and protection keep working.")
            SwitchRow("Keep screen on during Focus",s.keepOn){v->Store.edit{it.copy(keepOn=v)}}
        }
        Panel {
            Px("Focus view",22,bold=true)
            FocusViewPicker()
        }
        OverlayAccess(true)
        EmergencyCard()
        Panel {
            Tag("AI & privacy")
            Copy("Usage stays on your phone. The cloud receives your reason or chat message, personality, strictness and the context you approve. Local mode sends none of this.")
            Wide("AI settings   /   ${s.profile.brain}",false){go("Brain")}
            Wide("Backup & data",false){go("Data")}
        }
        Panel {
            Mark(Modifier.width(136.dp),false)
            Px("One question before you scroll.",19,bold=true)
            Copy("Made by COCOBOY.K// as a Kryoto community project.   /   ${BuildConfig.VERSION_NAME}\nFree. No account, ads or subscriptions.")
        }
    }
    if(whatsNew)WhatsNew{whatsNew=false}
}
@Composable fun DataPage(){
    val scope=rememberCoroutineScope()
    var message by remember{mutableStateOf("")}
    var wipe by remember{mutableStateOf(false)}
    var restore by remember{mutableStateOf<State?>(null)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri:Uri?->
        if(uri!=null)scope.launch {
            val data=Store.backup()
            message=try{
                withContext(Dispatchers.IO){
                    checkNotNull(Store.app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(data)}
                }
                "Backup saved."
            }catch(_:Exception){"Couldn't write your backup."}
        }
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri:Uri?->
        if(uri!=null)scope.launch {
            try{
                restore=withContext(Dispatchers.IO){
                    val bytes=ByteArrayOutputStream()
                    checkNotNull(Store.app.contentResolver.openInputStream(uri)).use{stream->
                        val buf=ByteArray(8192)
                        while(true){val n=stream.read(buf);if(n<0)break;require(bytes.size()+n<=32*1024*1024);bytes.write(buf,0,n)}
                    }
                    validateBackup(bytes.toString("UTF-8"))
                }
            }catch(_:Exception){message="Unreadable or invalid HOLD// backup (32 MB maximum). Nothing changed."}
        }
    }
    Form {
        Head("Backup & data",::previous)
        Panel {
            Tag("JSON backup")
            Copy("Your unencrypted file includes app names or identifiers, usage, reasons, history, notes and memory. Keep it private. API keys and model files are excluded.")
            Wide("Export JSON"){export.launch("hold-${day(now())}.json")}
            Wide("Import JSON",false){load.launch(arrayOf("application/json","text/plain","application/octet-stream"))}
            if(message.isNotEmpty())Copy(message,color=fg)
        }
        Panel {
            Tag("Start again")
            Copy("Deletes HOLD// history, limits, keys, settings and downloaded models. Android's system usage records, permissions and files you exported are separate.")
            Wide("Delete my data",false){wipe=true}
        }
    }
    if(wipe)Confirm("Delete all data?","This cannot be undone. You will return to setup.","Delete everything",{wipe=false}){
        Tiers.cancel()
        Tiers.all.forEach{Tiers.remove(it)}
        LocalModel.remove()
        Store.app.getSharedPreferences("permission",0).edit().clear().apply()
        Store.app.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        Store.replace(State(since=now()))
    }
    restore?.let{s->Confirm("Replace local data?","Restore ${s.limits.size} limits and ${s.events.size} history entries. The saved API key will be removed. AI will be Local.","Restore",{restore=null}){
        Store.replace(s)
        msg("Backup restored")
    }}
}
