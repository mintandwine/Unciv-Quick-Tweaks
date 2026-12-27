package com.unciv.quicktweaks.catch3

import com.unciv.logic.GameInfo
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.models.ruleset.GlobalUniques
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unique.*
import com.unciv.models.ruleset.validation.UniqueValidator
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.conditions.RuleConditions
import com.unciv.quicktweaks.eatch1.StoryPopups
import java.util.UUID

/** Data only: no event history, counters or separate reward executor. */
class EventRule : IsPartOfGameInfoSerialization {
    var id=UUID.randomUUID().toString()
    var name="New event rule"
    var event="improvement"
    var target=""
    var scope="my"
    var effect="claim"
    var radius=1
    var tiles="Land"
    var ownership="unowned"
    var stat="Culture"
    var amount=50
    var rewardUnit=""
    var unitCount=1
    var state="Always"
    var technology=""
    var policy=""
    var terrain=""
    var relationship="always"
    var otherNation=""
    var adjacent=""
    var storyText = ""
    var governor: com.unciv.quicktweaks.datch5.GovernorRole? = null
    fun conditions()=RuleConditions(state,technology,policy,terrain,relationship,otherNation,adjacent)
    fun setConditions(c:RuleConditions) {
        state=c.state;technology=c.technology;policy=c.policy;terrain=c.terrain;relationship=c.relationship;otherNation=c.otherNation;adjacent=c.adjacent
    }
    fun copy()=EventRule().also {
        it.id=id;it.name=name;it.event=event;it.target=target;it.scope=scope;it.effect=effect
        it.radius=radius;it.tiles=tiles;it.ownership=ownership;it.stat=stat;it.amount=amount
        it.rewardUnit=rewardUnit;it.unitCount=unitCount;it.setConditions(conditions())
        it.storyText = storyText
        it.governor = governor
    }
}

/** Context-checked registries compile into native uniques; only unit-only events live on units. */
object EventRules {
    const val KIND="EventRule"
    val events=linkedMapOf("improvement" to "Complete Improvement","building" to "Complete Building",
        "adopt" to "Adopt Policy / Belief","research" to "Research Technology","golden" to "Enter Golden Age",
        "found" to "Found City","conquer" to "Conquer City","defeat" to "Defeat Unit","expend" to "Expend Unit")
    val effects=linkedMapOf("claim" to "Culture bomb","grant" to "Gain stored yield","unit" to "Gain Unit",
        "heal" to "Heal triggering Unit","xp" to "Grant XP to triggering Unit",StoryPopups.EFFECT to "Story popup")
    val scopes=linkedMapOf("my" to "My nation","all" to "All nations")
    val ownership=linkedMapOf("unowned" to "Unowned tiles only","foreign" to "Include foreign territory (native diplomacy)")
    val yields=listOf("Gold","Culture","Faith","Science")
    fun located(event:String)=event in setOf("improvement","building","found")
    fun hasTile(event:String)=located(event) || event in setOf("conquer","defeat")
    fun hasUnit(event:String)=event=="defeat" // other native paths may not provide a surviving Unit
    fun needsSource(event:String)=event in setOf("improvement","building","adopt","research","defeat","expend")
    val governorEvents = setOf("building", "improvement")
    private val governorEffects = setOf("grant", "unit", StoryPopups.EFFECT)
    fun allowedEffects(event:String, governedCity: Boolean = false)=effects.filterKeys {
        if (governedCity) it in governorEffects else (it!="claim" || located(event)) && (it !in setOf("heal","xp") || hasUnit(event))
    }
    fun targets(event:String,ruleset:Ruleset):List<String> = when(event){
        "improvement"->listOf("All","Great Improvement")+ruleset.tileImprovements.values.filter {TileRules.isRegular(it) || it.isRoad()}.map {it.name}.sorted()
        "building"->listOf("All")+ruleset.buildings.keys.sorted()
        "adopt"->(ruleset.policies.keys+ruleset.beliefs.keys).distinct().sorted()
        "research"->listOf("All")+ruleset.technologies.keys.sorted()
        "defeat","expend"->listOf("All","Military","Civilian","Land","Water","Great Person")+ruleset.units.keys.sorted()
        else->emptyList()
    }.distinct()
    fun trigger(rule:EventRule)=when(rule.event){
        "improvement"->"upon building a ["+rule.target+"] improvement"
        "building"->"upon constructing ["+rule.target+"]"
        "adopt"->"upon adopting ["+rule.target+"]"
        "research"->"upon discovering ["+rule.target+"] technology"
        "found"->"upon founding a city"
        "conquer"->"upon conquering a city"
        "defeat"->"upon defeating a ["+rule.target+"] unit"
        "expend"->"upon expending a ["+rule.target+"] unit"
        else->"upon entering a Golden Age"
    }
    fun text(rule:EventRule, storiesEnabled: Boolean = false):String {
        val filter=if(rule.ownership=="unowned") "{"+rule.tiles+"} {Unowned}" else rule.tiles
        val effect=when(rule.effect){
            StoryPopups.EFFECT -> "Show Quick Tweaks story [" + rule.id + "]"
            "claim"->"Gain control over ["+filter+"] tiles in a ["+rule.radius+"]-tile radius"
            "unit"->"["+rule.unitCount+"] free ["+rule.rewardUnit+"] units appear"
            "heal"->"[This Unit] heals ["+rule.amount+"] HP"
            "xp"->"[This Unit] gains ["+rule.amount+"] XP"
            else->"Gain ["+rule.amount+"] ["+rule.stat+"]"
        }
        val tags=arrayListOf(trigger(rule))
        if(rule.scope=="my" || rule.effect==StoryPopups.EFFECT)tags.add("for [Human player] Civilizations")
        if (storiesEnabled && rule.effect != StoryPopups.EFFECT && rule.storyText.isNotBlank())
            tags.add("with Quick Tweaks story [" + rule.id + "]")
        rule.governor?.let { tags.add("in a city governed by [" + it.name + "]") }
        tags.addAll(rule.conditions().tags())
        return AbilityRules.compose(effect,tags)
    }
    fun description(rule:EventRule)=
        (events[rule.event] ?: rule.event)+(if(needsSource(rule.event)) ": "+rule.target else "")+
        " | "+(scopes[rule.scope] ?: rule.scope)+" | "+
        when(rule.effect){
            "claim"->"Culture bomb: radius "+rule.radius+", "+rule.tiles+", "+ownership[rule.ownership]+
                (if(rule.event in setOf("building","found")) ", centered on the City" else ", centered on the Improvement")
            "unit"->"Gain "+rule.unitCount+" "+rule.rewardUnit+" (native civilization equivalent / legal placement)"
            StoryPopups.EFFECT -> "Story popup"
            "heal"->"Triggering Unit heals "+rule.amount+" HP"
            "xp"->"Triggering Unit gains "+rule.amount+" XP"
            else->"+"+rule.amount+" "+rule.stat+" (fixed amount)"
        }+" | "+rule.conditions().description() +
            (rule.governor?.let { " | Active " + it.name + " in the event City" } ?: "") +
            (if (rule.effect != StoryPopups.EFFECT && rule.storyText.isNotBlank()) " | Story popup after reward" else "")
    fun problem(rule:EventRule,ruleset:Ruleset):String? {
        if(rule.id.isBlank() || rule.id.length>100)return "Invalid event rule ID."
        if(rule.name.isBlank() || rule.name.length>80 || rule.name.any {it.isISOControl()})return "Enter a name from 1 to 80 characters."
        if(rule.event !in events)return "Unsupported event."
        if(!needsSource(rule.event)){if(rule.target.isNotEmpty())return "This event does not take a source."}
        else if(rule.target !in targets(rule.event,ruleset))return "Choose a source from this ruleset."
        if (rule.governor != null && rule.event !in governorEvents)
            return "Choose Complete Building or Complete Improvement for a Governor rule."
        if(rule.scope !in scopes || rule.effect !in allowedEffects(rule.event, rule.governor != null))return "Choose an effect supported by this event context."
        if(rule.effect=="claim" && (rule.radius !in 0..5 || rule.tiles !in listOf("Land","Water","All") || rule.ownership !in ownership))return "Choose valid Culture bomb options (radius 0 to 5)."
        if(rule.effect=="grant" && (rule.stat !in yields || rule.amount !in 1..100000))return "Choose a stored yield and an amount from 1 to 100000."
        if(rule.effect=="unit" && (rule.rewardUnit !in ruleset.units || rule.unitCount !in 1..10))return "Choose a Unit from this ruleset and a count from 1 to 10."
        if(rule.effect in setOf("heal","xp") && rule.amount !in 1..1000)return "Heal / XP amount must be from 1 to 1000."
        rule.conditions().problem(ruleset,hasTile(rule.event))?.let {return it}
        StoryPopups.problem(rule)?.let { return it }
        val unique=Unique(text(rule, storiesEnabled = true),if(rule.event=="defeat")UniqueTarget.Unit else UniqueTarget.GlobalUniques,"Quick Tweaks: "+rule.name)
        val errors=UniqueValidator(ruleset).checkUnique(unique,null)
        return if(errors.isNotOK())errors.getErrorText(unfiltered=true) else null
    }
    fun issues(game:GameInfo,ruleset:Ruleset)=linkedMapOf<String,String>().apply {
        val rules=game.quickTweaks?.eventRules ?: return@apply
        if(rules.size>100)for(id in rules.keys)put(KIND+"/"+id,"Keep at most 100 event rules.")
        for((id,rule) in rules){
            val error=if(id!=rule.id)"Event rule ID does not match its key." else problem(rule,ruleset)
            if(error!=null)put(KIND+"/"+id,error)
        }
    }
    fun source(game:GameInfo)=GlobalUniques().apply {
        val stories = StoryPopups.enabled(game)
        for (rule in game.quickTweaks?.eventRules?.values.orEmpty()) {
            if (rule.event != "defeat" && (stories || rule.effect != StoryPopups.EFFECT)) uniques.add(text(rule, stories))
        }
    }
    fun unitUniques(unit:MapUnit): Sequence<Unique> {
        val game = unit.civ.gameInfo
        val stories = StoryPopups.enabled(game) && unit.civ.isHuman()
        return game.quickTweaks?.eventRules?.values.orEmpty().asSequence()
            .filter { it.event == "defeat" && (stories || it.effect != StoryPopups.EFFECT) }
            .map { Unique(text(it, stories), UniqueTarget.Unit, "Quick Tweaks: " + it.name) }
    }
}
