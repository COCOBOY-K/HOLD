package to.kryo.hold

import android.app.ActivityManager
import androidx.compose.runtime.*
import dev.ffmpegkit.llama.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex

data class Tier(val id:String,val name:String,val label:String,val info:String,val ram:Long,val repo:String,val revision:String,val asset:String,val bytes:Long,val digest:String){
    val file get()=File(Store.app.filesDir,asset)
    val partial get()=File(Store.app.filesDir,asset+".tmp")
    val ready get()=file.length()==bytes
    val url get()="https://huggingface.co/unsloth/$repo/resolve/$revision/$asset"
    fun issue():String?{
        val mem=ActivityManager.MemoryInfo()
        Store.app.getSystemService(ActivityManager::class.java).getMemoryInfo(mem)
        return when{
            !android.os.Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a") || !android.os.Process.is64Bit()->"Requires 64-bit ARM."
            mem.totalMem<ram*1000000L->"This phone has too little RAM for this model."
            !ready && Store.app.filesDir.usableSpace<bytes-partial.length()+200000000L->"Free more storage first."
            else->null
        }
    }
}
object Tiers {
    val all=listOf(
        Tier("low","Qwen3 0.6B","Low · 397 MB","Around 2 GB RAM. Fast, basic decisions and short replies.",1550,"Qwen3-0.6B-GGUF","50968a4468ef4233ed78cd7c3de230dd1d61a56b","Qwen3-0.6B-Q4_K_M.gguf",396705472L,"ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a"),
        Tier("mid","Gemma 3 1B IT","Mid · 592 MB · Default","Around 3–4 GB RAM. Balanced speed and personality.",2450,"gemma-3-1b-it-GGUF","f0b45be0aac41bd6a100a4b5734cad5f67255bfb","gemma-3-1b-it-UD-IQ3_XXS.gguf",591648032L,"63507241df3c4912dbcb52719886ff1cfdb0fa5f02d7d3e5223ecd7ad74ef1f2"),
        Tier("high","Gemma 3 4B IT","High · 2.49 GB","8 GB+ phones. More nuanced replies. Slower, with extra heat and battery use.",7000,"gemma-3-4b-it-GGUF","5a3566e716d80f709ed7b79817eaf7733d2a1fce","gemma-3-4b-it-Q4_K_M.gguf",2489894016L,"04a43a22e8d2003deda5acc262f68ec1005fa76c735a9962a8c77042a74a7d19")
    )
    private val lock=Mutex()
    private var running:Job?=null
    var loading by mutableStateOf("")
    var message by mutableStateOf("")
    var version by mutableIntStateOf(0)
    var progress by mutableIntStateOf(0)
    var lastModel by mutableStateOf("")
    private var discard=false
    fun download(t:Tier){
        if(loading!="" || LocalModel.busy || t.issue()!=null)return
        discard=false
        lastModel=t.id
        progress=(t.partial.length()*100/t.bytes).toInt()
        loading=t.id
        message="Connecting…"
        running=Store.scope.launch {
            try{
                withContext(Dispatchers.IO){LocalModel.fetch(t.url,t.file,t.bytes,t.digest){message=it;progress=(t.partial.length()*100/t.bytes).toInt()}}
                message="Verified. Ready offline."
            }catch(_:CancellationException){
                if(discard)t.partial.delete()
                message=if(discard)"Download cancelled." else "Paused"
            }
            catch(_:Exception){message="Download or integrity check failed. Rules are active."}
            finally{version++;loading=""}
        }
    }
    fun pause(){message="Pausing…";running?.cancel()}
    fun cancel(){discard=true;running?.cancel()}
    fun remove(t:Tier){t.file.delete();t.partial.delete();message="";version++}
    suspend fun reply(p:Profile,input:String,chat:Boolean):Verdict?{
        val t=all.find{it.id==p.tier}?:return null
        if(!t.ready || t.issue()!=null || !lock.tryLock())return null
        try{
            val m=ActivityManager.MemoryInfo()
            Store.app.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
            if(m.lowMemory || m.availMem<t.bytes*3/4)return null
            val task=if(chat)"Give one brief helpful reflection. No decisions." else """Permit bounded purposeful tasks and hold aimless scrolling. Return only JSON like {"video":false,"decision":"pass","minutes":5,"reply":"Five minutes. Then out."} or {"decision":"hold","minutes":0,"reply":"The feed can wait."} Set video true only for watching one specific video. Choose appropriate minutes. No markdown."""
            val prompt="You are Telly, a ${p.style} screen-time coach. Strictness ${p.strict}/5. ${Rules.instruction}$task User data: "+Store.gson.toJson(input.take(480))+(if(t.id=="low")" /no_think" else "")
            return withContext(NonCancellable){
                val model=Llama.loadModel(t.file.absolutePath,LlamaConfig(1024,3,0,.2f,.9f,40,42))
                try{
                    val text=Llama.complete(model,prompt,"",112).text.substringAfter("</think>").trim().removePrefix("```json").removeSuffix("```").trim()
                    require(text.isNotBlank() && !text.contains("<think>"))
                    val v=if(chat)Verdict(false,0,text.take(400),"") else Brain.parse(text)
                    v.copy(source="On-device · ${t.name}")
                }finally{Llama.releaseModel(model)}
            }
        }catch(_:LinkageError){return null}
        catch(_:Exception){return null}
        finally{lock.unlock()}
    }
}
