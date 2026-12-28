package to.kryo.hold

import java.net.URI

const val FLAGSHIP="gpt-6.3-astra"
enum class Need{None,Shared,Address}
object Proof {
    private val friend=Regex("""\b(friend|mate|someone|buddy|pal|they|bro|sister|brother|he|she|mom|dad|colleague|person|my group|group chat)\b""")
    private val share=Regex("""\b(sent|shared|sentme|dm['’]?d|messaged|forwarded|linked|tagged|sends?|showed)\b""")
    private val destinations=mapOf(
        "com.google.android.youtube" to listOf("youtube.com","youtu.be"),
        "com.google.android.apps.youtube.music" to listOf("music.youtube.com","youtu.be"),
        "com.instagram.android" to listOf("instagram.com"),
        "com.zhiliaoapp.musically" to listOf("tiktok.com"),
        "com.ss.android.ugc.trill" to listOf("tiktok.com"),
        "com.twitter.android" to listOf("x.com","twitter.com"),
        "com.reddit.frontpage" to listOf("reddit.com","redd.it"),
        "com.facebook.katana" to listOf("facebook.com","fb.watch"),
        "com.snapchat.android" to listOf("snapchat.com"),
        "org.telegram.messenger" to listOf("t.me"),
        "com.spotify.music" to listOf("open.spotify.com"),
        "com.whatsapp" to listOf("whatsapp.com","wa.me"),
        "com.discord" to listOf("discord.com","discord.gg"),
        "com.github.android" to listOf("github.com")
    )
    fun kind(text:String):Need{
        val s=text.lowercase()
        if(share.containsMatchIn(s) && (friend.containsMatchIn(s) || Regex("""\b(sent|shared|forwarded|showed|messaged|linked)\s+(it\s+to\s+)?me\b""").containsMatchIn(s) || Regex("""\b(sent|shared|forwarded)\b.*\b(link|post|clip|video|reel|something)\b""").containsMatchIn(s)))return Need.Shared
        if(Regex("""\b(address|postcode|zip code)\b""").containsMatchIn(s))return Need.Address
        return Need.None
    }
    fun denied()=Verdict(false,0,"No receipt, no detour. Try a different reason.","On-device · proof")
    fun host(url:String):String?=runCatching{
        val u=URI(url)
        require(u.scheme.equals("https",true) && u.userInfo==null && u.port in listOf(-1,443) && !u.host.isNullOrBlank())
        require(u.path.length>1 && u.normalize().path==u.path && !u.path.contains('\\') && !u.path.contains("//"))
        require(u.path.trim('/').substringBefore('/').lowercase() !in setOf("","feed","home","explore","login","search","redirect","redirector","settings","trending","foryou","discover"))
        u.host.lowercase()
    }.getOrNull()
    fun minutes(pkg:String,url:String,verified:Set<String> = emptySet()):Int?{
        val host=host(url)?:return null
        val u=URI(url)
        val path=u.path.trim('/')
        val known=destinations[pkg]
        if(known!=null && known.none{host==it || host.endsWith("."+it)})return null
        if(known==null && host !in verified)return null
        return when(pkg){
            "com.google.android.youtube","com.google.android.apps.youtube.music" -> when{
                host=="youtu.be" && path.matches(Regex("[a-zA-Z0-9_-]{11}")) -> 10
                path=="watch" && u.rawQuery.orEmpty().split('&').any{it.matches(Regex("v=[a-zA-Z0-9_-]{11}"))} -> 10
                path.matches(Regex("shorts/[a-zA-Z0-9_-]{11}")) -> 3
                else -> null
            }
            "com.instagram.android"->if(path.matches(Regex("(reels?|p|tv|share|stories)/[A-Za-z0-9_./-]{4,}")))3 else null
            "com.zhiliaoapp.musically","com.ss.android.ugc.trill"->if(path.matches(Regex("@[^/]+/video/[0-9]{6,}|t/[a-zA-Z0-9]+")) || (host in listOf("vm.tiktok.com","vt.tiktok.com") && path.length>5))3 else null
            "com.twitter.android"->if(path.matches(Regex("[^/]+/status/[0-9]+")))3 else null
            "com.reddit.frontpage"->if(host=="redd.it" || path.contains("comments/") || path.contains("/s/"))5 else null
            else -> if(path.length>=3)4 else null
        }
    }
    fun address(value:String)=value.length in 8..500 && Regex("""\b\d{1,6}\w?\b""").containsMatchIn(value) &&
        Regex("""\b(st|street|rd|road|avenue|ave|lane|ln|blvd|boulevard|square|way|drive|dr|court|place|plaza|rue|quai|straat|laan|plein|weg)\b|\w+(straat|laan|plein|weg)\b""",RegexOption.IGNORE_CASE).containsMatchIn(value)
}
data class Threshold(val quarter:Int,val seconds:Int)
fun threshold(used:Long,minutes:Int):Threshold{
    val length=minutes*MIN
    val current=used.coerceIn(0L,length)
    return Threshold((current*4/length).toInt(),((length-current+999)/1000).toInt())
}
fun State.crossing(pkg:String,t:Long,level:Int):Boolean =
    quarters && pkg !in mutedApps && level in 1..3 && (milestoneDay!=day(t).toString() || (milestones[pkg]?:0)<level)
fun State.seen(pkg:String,t:Long,level:Int):State {
    val date=day(t).toString()
    val prev=if(date==milestoneDay)milestones else emptyMap()
    return copy(milestoneDay=date,milestones=prev+(pkg to maxOf(level,prev[pkg]?:0)))
}
