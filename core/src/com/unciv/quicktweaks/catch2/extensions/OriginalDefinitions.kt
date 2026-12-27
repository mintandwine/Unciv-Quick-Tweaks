package com.unciv.quicktweaks.catch2.extensions

import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaksObjects
import com.unciv.logic.civilization.Civilization
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.tech.*
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unit.Promotion
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.catch2.*
import yairm210.purity.annotations.Readonly

/** Small category adapters; metadata and native unlock requirements are never edited. */
object OriginalDefinitions {
    val labels=linkedMapOf("Policy" to "Policies", "Belief" to "Beliefs", "Technology" to "Technologies", "Promotion" to "Promotions", "Improvement" to "Improvement bonuses", "Unit" to "Units", "Building" to "Buildings / Wonders", "Nation" to "Nations")
    fun objects(kind:String,ruleset:Ruleset):Collection<IRulesetObject> = when(kind){
        "Policy"->ruleset.policies.values;"Belief"->ruleset.beliefs.values;"Technology"->ruleset.technologies.values
        "Promotion"->ruleset.unitPromotions.values;"Improvement"->ruleset.tileImprovements.values
        "Unit"->ruleset.units.values;"Building"->ruleset.buildings.values;"Nation"->ruleset.nations.values;else->emptyList()
    }
    fun find(kind:String,name:String,ruleset:Ruleset)=objects(kind,ruleset).firstOrNull {it.name==name}
    fun target(kind:String,source:IRulesetObject?)=when(kind){
        "Belief"->source?.getUniqueTarget() ?: UniqueTarget.FollowerBelief
        "Unit"->UniqueTarget.Unit;"Building"->UniqueTarget.Building;"Nation"->UniqueTarget.Nation
        "Technology"->UniqueTarget.Tech;"Promotion"->UniqueTarget.Promotion;"Improvement"->UniqueTarget.Improvement;else->UniqueTarget.Policy
    }
    fun subtitle(source:IRulesetObject)=when(source){
        is Policy->source.branch.name+" | "+source.policyBranchType.name
        is com.unciv.models.ruleset.unit.BaseUnit->source.unitType+" | "+(source.uniqueTo ?: "Shared unit")
        is Building->if(source.isWonder) "Wonder" else "Building"
        is com.unciv.models.ruleset.nation.Nation->"Nation"
        is Belief->source.type.name;is Technology->source.column?.era ?: "Technology";is Promotion->"Promotion";else->"Numeric bonuses only"
    }
    fun copy(source:IRulesetObject,effects:List<String>)=QuickTweaksObjects.copyDefinition(source).also {
        it.uniques=ArrayList(effects);it.civilopediaText=source.civilopediaText.toList()
    }
    fun put(ruleset:Ruleset,copy:IRulesetObject){when(copy){
        is com.unciv.models.ruleset.unit.BaseUnit->ruleset.units[copy.name]=copy
        is Building->ruleset.buildings[copy.name]=copy
        is com.unciv.models.ruleset.nation.Nation->{copy.setTransients();ruleset.nations[copy.name]=copy}
        is Belief->ruleset.beliefs[copy.name]=copy;is Promotion->ruleset.unitPromotions[copy.name]=copy
        is TileImprovement->ruleset.tileImprovements[copy.name]=copy;is Technology->ruleset.technologies[copy.name]=copy
    }}
    fun effects(edit:OriginalAbilityEdit,source:IRulesetObject)=edit.effects()+source.uniques.drop(edit.originalEffects.size)
    /** Keep column lists and dictionary entries coherent without changing cached source columns. */
    fun technologies(game:GameInfo,ruleset:Ruleset){
        val edits=game.quickTweaks?.originalAbilities?.values?.filter {it.kind=="Technology" && it.scope=="all"} ?: return
        if(edits.isEmpty())return
        val originals=ruleset.technologies.toMap()
        val columns=ruleset.techColumns.associateWith {source->TechColumn().also {
            it.columnNumber=source.columnNumber;it.era=source.era;it.techCost=source.techCost;it.buildingCost=source.buildingCost;it.wonderCost=source.wonderCost
        }}
        for((name,source) in originals){
            val edit=edits.firstOrNull {it.name==name};val copy=copy(source,edit?.let {effects(it,source)} ?: source.uniques) as Technology
            copy.prerequisites=HashSet(source.prerequisites);copy.column=columns[source.column] ?: source.column
            ruleset.technologies[name]=copy
        }
        for((source,column) in columns)column.techs=ArrayList(source.techs.mapNotNull {ruleset.technologies[it.name]})
        ruleset.techColumns.clear();ruleset.techColumns.addAll(columns.values)
    }
    @Readonly
    fun forCiv(civ:Civilization,kind:String,name:String):IRulesetObject? =
        if(civ.isHuman())civ.gameInfo.quickTweaksOriginalAbilities[kind+"/"+name] else null
    @Readonly
    fun policyUniques(civ:Civilization,policy:Policy)=forCiv(civ,"Policy",policy.name)?.uniqueObjects ?: policy.uniqueObjects
    @Readonly
    fun techUniques(civ:Civilization,tech:Technology)=forCiv(civ,"Technology",tech.name)?.uniqueObjects ?: tech.uniqueObjects
    @Readonly
    fun belief(civ:Civilization,source:Belief)=forCiv(civ,"Belief",source.name) as? Belief ?: source
    @Readonly
    fun promotion(civ:Civilization,source:Promotion)=forCiv(civ,"Promotion",source.name) as? Promotion ?: source
    @Readonly
    fun building(civ:Civilization,source:Building)=forCiv(civ,"Building",source.name) as? Building ?: source
    fun relatedImprovements(tech:String,ruleset:Ruleset)=ruleset.tileImprovements.values.filter {improvement->
        improvement.uniqueObjects.any {u->u.getModifiers(UniqueType.ConditionalTech).any {it.params[0]==tech} && OriginalAbilities.effectProblem(u.text,ruleset,"Improvement")==null}
    }.sortedBy {it.name}
}