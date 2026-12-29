package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable fun Personality() {
    val p=Store.s.profile
    Panel {
        Field(p.name,"Name",max=24){v->if(!Store.s.ready || v.isNotBlank())Store.profile{it.copy(name=v)}}
        Tag("Personality")
        Chips(personalities,{it==p.style}){v->Store.profile{it.copy(style=v)}}
        Strictness(p)
    }
}
@Composable fun Goals(){
    val p=Store.s.profile
    Panel {
        Field(p.goals,"Goals",multi=true,max=1600){v->Store.profile{it.copy(goals=v)}}
        Field(p.notes,"Notes",multi=true,max=1600){v->Store.profile{it.copy(notes=v)}}
    }
}
@Composable fun TellyPage() {
    val p=Store.s.profile
    Form {
        Head("Ask ${p.name.ifBlank{"Telly"}}"){SettingsShortcut()}
        Panel {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Telly("wave",88)
                Column(Modifier.weight(1f)) {
                    Px("One question.",21,bold=true)
                    Copy("${p.style} · ${levels.getOrNull(p.strict-1)?:"Choose strictness"}")
                }
            }
            Wide("Chat now"){go("Chat")}
        }
        Wide("AI settings   /   ${p.brain}",false){go("Brain")}
        Wide("Memory   /   ${p.memory.size}",false){go("Memory")}
        Personality()
        Panel {
            Field(p.custom,"Custom instructions",multi=true,max=1400){v->Store.profile{it.copy(custom=v)}}
            Copy("Offline, “stricter” and “lenient” adjust the threshold. Approve Instructions in AI settings to share the full text with your provider.")
        }
        Goals()

    }
}
@Composable fun Memory(){
    val entries=Store.s.profile.memory
    var value by rememberSaveable{mutableStateOf("")}
    Form {
        Head("Memory",::previous)
        Copy("Only notes you save here are remembered. Delete them one at a time.")
        Panel {
            Field(value,"Remember this",multi=true){value=it}
            Wide("Remember",enabled=value.isNotBlank()){Store.profile{it.copy(memory=it.memory+value.trim())};value=""}
        }
        if(entries.isEmpty())EmptySignal(FieldType.Static,"No saved notes.")
        entries.forEachIndexed{i,line->Panel{Copy(line,color=fg);Action("Forget",primary=false,small=true){Store.profile{it.copy(memory=entries.filterIndexed{j,_->i!=j})}}}}
    }
}
@Composable fun Chat() {
    val p=Store.s.profile
    val scope=rememberCoroutineScope()
    var text by rememberSaveable{mutableStateOf("")}
    var transcript by remember{mutableStateOf(listOf<Pair<Boolean,String>>())}
    var busy by remember{mutableStateOf(false)}
    var source by remember{mutableStateOf("")}
    val keyboard=LocalSoftwareKeyboardController.current
    val scroll=rememberScrollState()
    LaunchedEffect(transcript,busy){delay(60);if(Store.s.reduced)scroll.scrollTo(scroll.maxValue) else scroll.animateScrollTo(scroll.maxValue)}
    Column(Modifier.padding(20.dp).fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Head("Ask ${p.name}",::previous)
        Copy("Reflection only. No access decisions. Messages disappear when you leave.")
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Telly(if(busy)"think" else "wave",85)
            Bubble("What's on your mind?",false)
            transcript.forEach{(mine,line)->Bubble(line,mine)}
            if(busy)Thinking() else if(source.isNotBlank())Copy(source,size=12)
        }
        Field(text,"Message",multi=true,max=1200){text=it}
        Wide(if(busy)"Thinking…" else "Send",enabled=text.isNotBlank() && !busy){
            keyboard?.hide()
            val input=text.trim()
            text=""
            busy=true
            transcript=transcript+(true to input)
            scope.launch {
                val r=Brain.ask(Store.s,input,null)
                transcript=transcript+(false to r.reply)
                source=r.source
                busy=false
            }
        }
    }
}
@Composable fun BrainEditor() {
    val p=Store.s.profile
    var url by remember(p.endpoint){mutableStateOf(p.endpoint)}
    var model by remember(p.model){mutableStateOf(p.model)}
    var secret by remember{mutableStateOf("")}
    var saved by remember{mutableStateOf(Vault.has(p.endpoint))}
    var status by remember{mutableStateOf("")}
    var remove by remember{mutableStateOf(false)}
    Panel {
        Tag("Decision mode")
        Chips(modes,{p.brain==it}){v->Store.profile{it.copy(brain=v)}}
        Copy(when(p.brain){
            "Local"->"Offline rules work immediately. Choose an optional model below."
            "API key"->"Cloud first. Any timeout, quota error or invalid reply falls back to offline rules."
            else -> "Cloud first, then the selected local model. Offline rules cover missing or unavailable models."
        },color=fg)
        if(p.brain!="Local")Copy("App usage stays on your phone. In cloud mode, your reason or chat message goes to your provider with personality, strictness and only the extra context you approve. Local mode sends no decisions or data.")
    }
    if(p.brain!="API key"){
        TierPicker()
        val progress=LocalModel.status
        val busy=LocalModel.busy
        val reason=LocalModel.unavailable()
        var legacy by remember{mutableStateOf(p.tier=="mini" || busy)}
        Action(if(legacy)"Hide legacy model" else "Other option · MiniLM",primary=false,small=true){legacy=!legacy}
        if(legacy)Panel {
            Tag("Optional · legacy")
            Wide(if(p.tier=="mini")"Selected" else "Choose MiniLM",p.tier=="mini",!busy && Tiers.loading==""){Store.profile{it.copy(tier="mini")}}
            Px("MiniLM · 23.2 MB",22,bold=true)
            Copy("A compact English model that judges the meaning of your reason. It helps the rules choose an answer. One download from Hugging Face, then fully offline.")
            if(busy)Signal(Modifier.fillMaxWidth().height(40.dp),FieldType.Refresh)
            if(progress.isNotBlank())AnimatedLabel(progress){Copy(it,color=fg)}
            if(reason!=null)Copy("$reason Using offline rules.")
            if(LocalModel.ready){
                if(reason==null)Copy("Installed · ready offline",color=fg)
                Wide("Remove model",false){remove=true}
            }else if(reason==null)Wide(if(busy)"Downloading…" else "Download 23.2 MB",false,!busy && Tiers.loading==""){Store.profile{it.copy(tier="mini")};LocalModel.download()}
        }
    }
    if(remove)Confirm("Remove MiniLM?","You can download it again. Offline rules stay available.","Remove",{remove=false}){LocalModel.remove();remove=false}
    if(p.brain!="Local"){
        Panel {
            Tag("OpenAI-compatible endpoint")
            Copy("Your provider may charge per request or enforce quotas. HOLD// cannot see your remaining allowance. Use a provider you trust.",color=fg)
            Copy("One request per cloud decision or chat send. A short exchange might use 300 input and 100 output tokens. Context and reasoning can add substantially more. Your provider reports actual usage.")
            if(model==FLAGSHIP && url=="https://api.openai.com/v1/chat/completions")Copy("GPT-6.3 Astra · about USD 0.0064 for that example at standard rates. Check current prices before enabling.")
            if(model!=FLAGSHIP && url=="https://api.openai.com/v1/chat/completions")Wide("Choose GPT-6.3 Astra",false){model=FLAGSHIP}
            Field(url,"HTTPS chat completions URL",max=1500){url=it}
            Field(model,"Model",max=200){model=it}
            Field(secret,"API key",secret=true,max=1024){secret=it}
            val present=saved && Vault.has(url)
            if(!present && secret.isEmpty())Copy("No key for this URL. Decisions will stay on this phone.")
            else if(present)Copy("Encrypted key stored on this device. Leave blank to keep it.")
            if(!validEndpoint(url))Copy("Enter the full HTTPS chat completions URL without credentials or a query string.")
            Wide("Save cloud settings",enabled=validEndpoint(url) && model.isNotBlank() && (present || secret.isNotBlank())){
                runCatching{
                    if(secret.isNotBlank())Vault.save(url,secret.trim())
                    Store.profile{it.copy(endpoint=url,model=model.trim())}
                }.onSuccess{secret="";saved=true;status="Saved locally. The first request will test your key."}
                    .onFailure{status="Couldn't store the key. Check Android Keystore and try again."}
            }
            if(saved)Wide("Forget key",false){Vault.remove();saved=false;secret="";status="Key deleted."}
            if(status.isNotBlank())Copy(status)
        }
        Panel {
            Tag("Approved context")
            Copy("Recent reasons includes up to three prior messages. No app usage totals or app identifiers are sent.")
            contexts.forEach{v->SwitchRow(v,v in p.approved){Store.profile{it.copy(approved=it.approved.toggle(v))}}}
        }
    }else if(saved)Wide("Forget saved API key",false){Vault.remove();saved=false}
}
