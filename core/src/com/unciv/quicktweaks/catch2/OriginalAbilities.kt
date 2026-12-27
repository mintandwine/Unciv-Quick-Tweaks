package com.unciv.quicktweaks.catch2

import com.unciv.logic.GameInfo
import com.unciv.quicktweaks.catch2.extensions.OriginalDefinitions
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.models.ruleset.validation.UniqueValidator
import com.unciv.models.translations.getPlaceholderParameters
import kotlin.math.abs

/** Original slot numbers preserve duplicate effects. Empty replacement means disabled. */
class OriginalAbilityEdit : IsPartOfGameInfoSerialization {
    var scope = "all"
    var kind = "Policy"
    var name = ""
    var originalEffects = ArrayList<String>()
    var changes = LinkedHashMap<String, String>()
    var additions = ArrayList<String>()
    fun copy() = OriginalAbilityEdit().also {
        it.scope=scope;it.kind=kind;it.name=name;it.originalEffects=ArrayList(originalEffects)
        it.changes=LinkedHashMap(changes);it.additions=ArrayList(additions)
    }
    fun isEmpty() = changes.isEmpty() && additions.isEmpty()
    fun effect(index: Int) = changes[index.toString()] ?: originalEffects[index]
    fun set(index: Int, text: String) {
        if (text==originalEffects[index]) changes.remove(index.toString()) else changes[index.toString()]=text
    }
    fun effects(): List<String> = originalEffects.indices.map { effect(it) }.filter { it.isNotEmpty() } + additions
}

/** Object adapters plus the engine's own ability parser, filters and validation. */
object OriginalAbilities {
    const val KIND = "OriginalAbilities"
    val kinds = OriginalDefinitions.labels.keys.toList()
    val scopes = linkedMapOf("all" to "All nations", "my" to "My nation")
    fun key(edit: OriginalAbilityEdit) = edit.kind+"/"+edit.name
    fun template(name: String, ruleset: Ruleset, kind: String = "Policy") = OriginalAbilityEdit().apply {
        this.name=name;this.kind=kind;originalEffects=ArrayList(OriginalDefinitions.find(kind,name,ruleset)!!.uniques)
    }
    fun effectProblem(text: String, ruleset: Ruleset, kind: String = "Policy", source: IRulesetObject? = null): String? {
        if (text.isBlank() || text.length>1000) return "Ability text is empty or too long."
        val unique=Unique(text)
        val type=unique.type ?: return "Unrecognized ability; keep this original effect unchanged."
        if (!type.canAcceptUniqueTarget(OriginalDefinitions.target(kind,source))) return "This ability is incompatible with this category or Belief type."
        if (type.targetTypes.any { it==UniqueTarget.Triggerable || it==UniqueTarget.UnitTriggerable } || unique.isTimedTriggerable || unique.hasTriggerConditional()) return "One-time rewards and triggered effects stay unchanged in Catch2."
        if (unique.isHiddenToUsers() || type in setOf(UniqueType.OnlyAvailable,UniqueType.Unavailable,UniqueType.Unbuildable))
            return "Tree requirements, hidden metadata and availability rules stay unchanged."
        if (kind=="Technology" || kind=="Improvement") {
            val numeric=setOf(UniqueType.Stats,UniqueType.StatsPerCity,UniqueType.StatsFromSpecialist,UniqueType.StatsPerPopulation,
                UniqueType.StatsFromBuildings,UniqueType.StatsFromTiles,UniqueType.StatsFromTilesWithout,UniqueType.StatsFromObject,
                UniqueType.StatsFromTradeRoute,UniqueType.StatPercentBonus,UniqueType.StatPercentBonusCities,UniqueType.StatPercentFromObject,
                UniqueType.PercentProductionBuildings,UniqueType.PercentProductionUnits,UniqueType.PercentProductionWonders,
                UniqueType.ImprovementStatsOnTile,UniqueType.Movement,UniqueType.Strength,UniqueType.Range,UniqueType.Sight,
                UniqueType.ScienceFromResearchAgreements,UniqueType.ImprovementTimeIncrease,UniqueType.SpecificImprovementTime,
                UniqueType.GreatPersonPointPercentage,UniqueType.GrowthPercentBonus,UniqueType.BuildingMaintenance)
            if(type !in numeric) return "Only numeric bonuses are editable here. Unlocks, prerequisites and special permissions stay unchanged."
        }
        if (unique.modifiers.any { it.type==null || !it.type!!.canAcceptUniqueTarget(UniqueTarget.Conditional) })
            return "This effect has a modifier outside the persistent-effect editor."
        for ((index,label) in type.text.getPlaceholderParameters().withIndex()) {
            val value=unique.params[index].toDoubleOrNull()
            if (value!=null && (!value.isFinite() || abs(value)>1000)) return "Numeric parameters must be between -1000 and 1000."
            if (label=="relativeAmount" && value!=null && value < -100) return "Percentage parameters must be at least -100."
        }
        if (type in setOf(UniqueType.LessPolicyCostFromCities,UniqueType.LessTechCostFromCities) && unique.params[0].toIntOrNull()?.let { it>100 }==true)
            return "The city cost reduction cannot exceed 100%."
        if (unique.stats.any { !it.value.isFinite() || abs(it.value)>100000 }) return "Each yield must be finite and between -100000 and 100000."
        val errors=UniqueValidator(ruleset).checkUnique(unique,null)
        return if(errors.isNotOK()) errors.getErrorText(unfiltered=true) else null
    }
    fun problem(edit: OriginalAbilityEdit, ruleset: Ruleset): String? {
        if (edit.kind !in kinds) return "Unsupported original-ability category."
        if(edit.scope !in scopes) return "Unsupported scope."
        if(edit.kind=="Improvement" && edit.scope!="all") return "Improvement bonuses currently support All nations only."
        val policy=OriginalDefinitions.find(edit.kind,edit.name,ruleset) ?: return "Entry is missing from this ruleset."
        if (edit.originalEffects!=policy.uniques) return "Original effects changed. Review this edit against the updated ruleset."
        if (edit.isEmpty()) return "This entry has no changes."
        if (edit.changes.size>200 || edit.additions.size>30) return "Too many ability edits."
        for ((slot,text) in edit.changes) {
            val index=slot.toIntOrNull() ?: return "Invalid original effect slot."
            if (index !in policy.uniques.indices || slot!=index.toString()) return "Original effect slot is missing."
            effectProblem(policy.uniques[index],ruleset,edit.kind,policy)?.let { return it }
            if (text.isNotEmpty()) {
                if (Unique(text).type!=Unique(policy.uniques[index]).type || Unique(text).modifiers.map { it.text }!=Unique(policy.uniques[index]).modifiers.map { it.text })
                    return "Keep the original effect type and its conditions when editing parameters."
                effectProblem(text,ruleset,edit.kind,policy)?.let { return it }
            }
        }
        val beforeAdd=edit.originalEffects.indices.map { edit.effect(it) }.filter { it.isNotEmpty() }
        if (edit.additions.distinct().size!=edit.additions.size || edit.additions.any { it in beforeAdd }) return "An added effect is already present."
        for (text in edit.additions) effectProblem(text,ruleset,edit.kind,policy)?.let { return it }
        return null
    }
    fun issues(game: GameInfo, ruleset: Ruleset) = linkedMapOf<String,String>().apply {
        for((key,edit) in game.quickTweaks?.originalAbilities ?: emptyMap()) {
            val error=if(key!=key(edit)) "Saved object key does not match its target." else if(edit.scope=="my" && game.civilizations.count {it.isHuman() && ruleset.nations[it.civName]?.isSpectator!=true}!=1) "My nation requires one human player." else problem(edit,ruleset)
            if(error!=null) put(KIND+"/"+key,error)
        }
    }
    fun description(edit: OriginalAbilityEdit) = edit.kind+": "+edit.name+" | "+(scopes[edit.scope] ?: edit.scope)+" | "+
        (edit.changes.entries.map { (slot,text) -> edit.originalEffects.getOrNull(slot.toIntOrNull() ?: -1).orEmpty()+" -> "+text.ifEmpty { "Disabled" } } + edit.additions.map { "Added: "+it }).joinToString("; ")
    fun library(ruleset: Ruleset, kind: String = "Policy", target: IRulesetObject? = null): List<Pair<String,List<String>>> {
        val entries=linkedMapOf<String,MutableList<String>>()
        for(policy in OriginalDefinitions.objects(kind,ruleset)) for(text in policy.uniques)
            if(effectProblem(text,ruleset,kind,target)==null) entries.getOrPut(text) { arrayListOf() }.add(policy.name)
        return entries.map { it.key to it.value.distinct() }.sortedBy { it.first }
    }
    fun apply(game:GameInfo,ruleset:Ruleset) {
        game.quickTweaksOriginalAbilities.clear()
        val edits=game.quickTweaks?.originalAbilities?.values ?: return
        applyPolicies(game,ruleset)
        OriginalDefinitions.technologies(game,ruleset)
        for(edit in edits.filter {it.scope=="all" && it.kind!="Policy" && it.kind!="Technology"}) {
            val source=OriginalDefinitions.find(edit.kind,edit.name,ruleset) ?: continue
            OriginalDefinitions.put(ruleset,OriginalDefinitions.copy(source,OriginalDefinitions.effects(edit,source)))
        }
        for(edit in edits.filter {it.scope=="my"}) {
            val source=OriginalDefinitions.find(edit.kind,edit.name,ruleset) ?: continue
            val copy=OriginalDefinitions.copy(source,OriginalDefinitions.effects(edit,source))
            if(copy is com.unciv.models.ruleset.nation.Nation)copy.setTransients()
            if(copy is com.unciv.models.ruleset.unit.BaseUnit)copy.setRuleset(ruleset)
            game.quickTweaksOriginalAbilities[key(edit)]=copy
        }
    }
    /** Copy the complete branch graph: picker, lookup and adopted effects must use identical objects. */
    private fun applyPolicies(game: GameInfo, ruleset: Ruleset) {
        val edits=game.quickTweaks?.originalAbilities?.filterValues {it.kind=="Policy" && it.scope=="all"} ?: return
        if(edits.isEmpty()) return
        val oldPolicies=ruleset.policies.toMap();val oldBranches=ruleset.policyBranches.toMap()
        val branches=oldBranches.mapValues { PolicyBranch() }
        fun copyFields(source: Policy, copy: Policy) {
            copy.name=source.name;copy.originRuleset=source.originRuleset;copy.row=source.row;copy.column=source.column
            copy.requires=source.requires?.let { ArrayList(it) };copy.civilopediaText=source.civilopediaText.toList()
            copy.uniques=ArrayList(edits["Policy/"+source.name]?.effects() ?: source.uniques)
            copy.branch=branches.getValue(source.branch.name)
        }
        for((name,source) in oldBranches) {
            val copy=branches.getValue(name);copyFields(source,copy);copy.era=source.era;copy.priorities=HashMap(source.priorities)
        }
        val policies=oldPolicies.mapValues { (name,source) -> branches[name] ?: Policy().also { copyFields(source,it) } }
        for((name,source) in oldBranches) branches.getValue(name).policies=ArrayList(source.policies.map {
            policies[it.name] ?: Policy().also { copy -> copyFields(it,copy) }
        })
        ruleset.policyBranches.clear();ruleset.policyBranches.putAll(branches)
        ruleset.policies.clear();ruleset.policies.putAll(policies)
    }
}