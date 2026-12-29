package to.kryo.hold

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private var editing:String?=null
private fun editor(rule:String?,schedule:Boolean=false){
    editing=rule
    go(if(schedule)"Schedule" else if(rule==null)"New limit" else "Edit limit")
}
val week=(1..7).map{DayOfWeek.of(it).getDisplayName(TextStyle.SHORT,Locale.US)}
fun <T> Set<T>.toggle(v:T)=if(v in this)this-v else this+v
fun two(time:String):Int? {
    val split=time.split(':')
    if(split.size!=2)return null
    val h=split[0].toIntOrNull()?:return null
    val m=split[1].toIntOrNull()?:return null
    return if(h in 0..23 && m in 0..59 && split[1].length==2) h*60+m else null
}
@Composable fun AppPicker(selected:Set<String>,set:(Set<String>)->Unit) {
    var search by rememberSaveable{mutableStateOf("")}
    var sort by rememberSaveable{mutableStateOf("Most used")}
    val list=Store.installed
    val s=Store.s
    val t=LocalTimeNow.current
    val date=day(t)
    val today=s.totals(t)
    val can=usagePermission(Store.app)
    LaunchedEffect(list.size,can,date){WeekData.load(true)}
    val week=remember(s.usage,date){s.weekTotals(date)}
    val history=WeekData.status
    val matches=remember(list,sort,week,today,history,search){
        ranked(list.filter{it.label.contains(search,true)||it.pkg.contains(search,true)},sort,week,today,history.recent)
    }
    val packages=matches.map{it.pkg}.toSet()
    val scroll=rememberLazyListState()
    LaunchedEffect(search,sort,WeekData.loading){if(!WeekData.loading)scroll.scrollToItem(0)}
    Panel {
        Tag("Choose apps")
        Field(search,"Find an app",max=80){search=it}
        Chips(listOf("Most used","A–Z","Recent"),{sort==it}){sort=it}
        if(!can)Copy("Allow Usage Access for real times and usage sorting.")
        else Copy(if(WeekData.loading)"Reading Android usage…" else "Last 7 days · ${(0..6).count{s.usage.containsKey(date.minusDays(it.toLong()).toString())}} days recorded")
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Action(if(search.isEmpty())"Select all" else "Select matches",Modifier.weight(1f),small=true){set(selected+packages)}
            Action("Deselect all",Modifier.weight(1f),false,small=true){set(emptySet())}
        }
        s.limits.filter{it.apps.size>1}.forEach{group->
            val on=selected.containsAll(group.apps)
            Action((if(on)"− " else "+ ")+group.title.take(23),primary=on,small=true){set(if(on)selected-group.apps else selected+group.apps)}
        }
        if(matches.isEmpty())Copy("No matching apps.")
        if(list.isNotEmpty())selected.filter{p->list.none{it.pkg==p}}.forEach{pkg->
            Action("Remove ${pkg.take(20)}",primary=false,small=true){set(selected-pkg)}
        }
        val view=androidx.compose.ui.platform.LocalView.current
        Tag("${selected.size} selected  /  ${matches.size} shown")
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=300.dp),state=scroll){
            itemsIndexed(matches,key={_,app->app.pkg}){i,app->
                val on=app.pkg in selected
                Row(Modifier.fillMaxWidth().clickable{buzz(view);set(selected.toggle(app.pkg))}.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    PickerBadge(on,app.pkg,i)
                    Column(Modifier.weight(1f)){
                        Copy(app.label,color=fg,size=16)
                        Copy(if(!can || week.isEmpty())"Usage unavailable" else "${span(week[app.pkg]?:0)} this week",size=12)
                    }
                    Box(Modifier.size(25.dp).background(if(on)fg else card,tagShape).border(1.dp,if(on)fg else muted,tagShape),contentAlignment=Alignment.Center){CheckPixel(on)}
                }
            }
        }
    }
}
@Composable fun LimitRow(rule:Limit,compact:Boolean=false) {
    val used=rule.used(Store.s.totals(LocalTimeNow.current))
    val ratio=used.toFloat()/(rule.minutes*MIN)
    val title=if(rule.apps.size==1)label(rule.apps.first()) else rule.title
    Panel(click={if(Store.s.plans.any{it.key==rule.key})go("Plans") else editor(rule.key)}) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            if(rule.apps.size==1)AppBadge(rule.apps.first())
            Px(title,20,bold=true,modifier=Modifier.weight(1f),lines=2)
            Px("${(ratio*100).toInt()}%",19)
        }
        if(!compact && rule.apps.size>1)Faces(rule.apps)
        Bar(ratio)
        Copy("${span(used)} of ${span(MIN*rule.minutes)}${if(rule.apps.size>1)" shared" else ""} · ${if(ratio>=1)"Reached" else "Daily"}")
    }
}
@Composable fun Limits() {
    val s=Store.s
    val t=LocalTimeNow.current
    Form {
        Head("Limits"){SettingsShortcut()}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Action("+ Limit",Modifier.weight(1f)){editor(null)}
            Action("+ Schedule",Modifier.weight(1f),false){editor(null,true)}
        }
        Wide("Gradual decrease plans",false){go("Plans")}
        Copy("Daily limits reset at local midnight. Tap a limit to change it.")
        if(s.effective(t).isEmpty()){
            EmptySignal(FieldType.Door,"One door. You set the hours.")

        }
        s.effective(t).forEachIndexed{i,l->
            if(s.plans.any{it.key==l.key})LimitRow(l) else Box(Modifier.arrive(l.key,i)){SwipeEdit(l.key,{editor(l.key)}){LimitRow(l)}}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            Px("Schedules",24,bold=true)

        }
        if(s.schedules.isEmpty())EmptySignal(FieldType.Fragments,"Protect work hours, evenings or an overnight stretch.")
        s.schedules.forEach{rule->
            Panel(click={editor(rule.key,true)}) {
                Tag(if(rule.active(local(t))) "Active now" else if(rule.enabled)"Scheduled" else "Off")
                Px(rule.title,22,bold=true)
                Faces(rule.apps)
                Px("${hhmm(rule.from)} – ${hhmm(rule.to)}${if(rule.from>=rule.to)"  +1 day" else ""}",20)
                Copy(if(rule.days.size==7)"Every day" else rule.days.sorted().joinToString(" · "){week[it-1]})
            }
        }
        if(s.passes.isNotEmpty())Copy("Edits apply immediately. A Pass already issued keeps its original apps until expiry.")
    }
}
@Composable fun RuleEditor(schedule:Boolean) {
    val limit=Store.s.limits.find{it.key==editing}
    val hours=Store.s.schedules.find{it.key==editing}
    var confirm by remember{mutableStateOf(false)}
    Form {
        Head(if(schedule)"Schedule" else if(limit==null)"New limit" else "Edit limit",::previous)
        RuleFields(limit,hours,false,schedule){l,h->
            Store.edit{s->if(l!=null)s.copy(limits=s.limits.filterNot{it.key==l.key}+l) else s.copy(schedules=s.schedules.filterNot{it.key==h!!.key}+h!!)}
            go("Limits")
        }
        if(editing!=null)Wide("Delete ${if(schedule)"schedule" else "limit"}",false){confirm=true}
    }
    if(confirm)Confirm("Delete rule?","Active tickets keep their original expiry.","Delete",{confirm=false}){
        Store.edit{s->s.copy(limits=s.limits.filterNot{it.key==editing},schedules=s.schedules.filterNot{it.key==editing})}
        go("Limits")
    }
}
@Composable fun RuleFields(l:Limit?,h:Schedule?,first:Boolean,schedule:Boolean=false,save:(Limit?,Schedule?)->Unit) {
    val original=if(first) Store.s.limits.firstOrNull() else l
    var names by rememberSaveable{mutableStateOf((original?.apps?:h?.apps?:emptySet()).toTypedArray())}
    val apps=names.toSet()
    var name by rememberSaveable{mutableStateOf(original?.title?:h?.title?:"")}
    var mins by rememberSaveable{mutableStateOf((original?.minutes?:30).toString())}
    var from by rememberSaveable{mutableStateOf(hhmm(h?.from?:540))}
    var to by rememberSaveable{mutableStateOf(hhmm(h?.to?:1020))}
    var days by rememberSaveable{mutableStateOf((h?.days?:(1..7).toSet()).toIntArray())}
    var enabled by rememberSaveable{mutableStateOf(h?.enabled?:true)}
    val valid=apps.isNotEmpty() && if(schedule)two(from)!=null && two(to)!=null && days.isNotEmpty() && name.isNotBlank() else (mins.toIntOrNull()?:0) in 1..1440
    Panel {
        if(schedule || apps.size>1)Field(name,if(schedule)"Schedule name" else "Group name · optional",max=80){name=it}
        if(schedule) {
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Box(Modifier.weight(1f)){Field(from,"From · 24h",max=5){from=it}}
                Box(Modifier.weight(1f)){Field(to,"Until · 24h",max=5){to=it}}
            }
            if(two(from)==null || two(to)==null) Copy("Enter times like 09:00.")
            else if(two(from)!!>=two(to)!!)Copy("Ends the next day. Pick the days it starts.")
            Chips(week,{week.indexOf(it)+1 in days}){days=days.toSet().toggle(week.indexOf(it)+1).toIntArray()}
            SwitchRow("Enabled",enabled){enabled=it}
        }else{
            Field(mins,if(apps.size>1)"Shared minutes per day" else "Minutes per day",number=true,max=4){mins=it}
            MinuteWheel(mins){mins=it}
            Chips(listOf("15","30","45","60","90"),{it==mins}){mins=it}
            if((mins.toIntOrNull()?:0) !in 1..1440)Copy("Choose 1 to 1,440 minutes.")
        }
    }
    val apply:()->Unit={
        val title=name.trim().ifBlank{apps.joinToString(" + "){label(it)}.take(80)}
        if(schedule)save(null,Schedule(h?.key?:id(),title,apps,two(from)!!,two(to)!!,days.toSet(),enabled))
        else save(Limit(original?.key?:id(),title,apps,mins.toInt()),null)
    }
    if(valid)Wide(if(first)"Continue" else "Save",click=apply)
    AppPicker(apps){names=it.toTypedArray()}
    Wide(if(first)"Continue" else "Save",enabled=valid,click=apply)
}
