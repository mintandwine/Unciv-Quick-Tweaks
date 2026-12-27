package com.unciv.quicktweaks.catch5

import com.unciv.logic.QuickTweaks
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.quicktweaks.batch2.AbilityRule
import com.unciv.quicktweaks.catch3.EventRule

/** Small adapters over native filters and the two existing rule kinds. */
object Adjacency {
    const val ALL="@all"
    const val GREAT="@great"
    const val CITY="City center tile"
    fun filters(base:Ruleset)=linkedMapOf(
        "Natural Wonder" to "Natural wonders", CITY to "City centers",
        "{River} {All}" to "River tiles (neighbor is riverside)", "River" to "River edge on this tile",
        "Fresh water" to "Fresh water access", "Coastal" to "Coastal land tiles"
    ).apply {
        for(name in base.terrains.keys.sorted())putIfAbsent(name,name)
        for(name in base.tileImprovements.keys.sorted())putIfAbsent(name,"Improvement: "+name)
    }
    fun targets(base:Ruleset)=linkedMapOf<String,String>().apply {
        if(base.tileImprovements.values.any {TileRules.isRegular(it)})put(ALL,"All regular Improvements")
        if(base.tileImprovements.values.any {TileRules.isRegular(it) && it.isGreatImprovement()})put(GREAT,"Great Improvements")
        base.tileImprovements.keys.sorted().forEach {put(it,it)}
    }
    fun matches(target:String,improvement:TileImprovement)=when(target){
        ALL->TileRules.isRegular(improvement)
        GREAT->TileRules.isRegular(improvement) && improvement.isGreatImprovement()
        else->improvement.name==target
    }
    fun continuous(base:Ruleset)=AbilityRule().apply {
        name="Improvement adjacency yields";kind="Improvement";scope="my"
        target=if(GREAT in targets(base))GREAT else ALL
        effects.add("[+2 Science]");conditions.add("in tiles adjacent to [Natural Wonder] tiles")
    }
    fun completion()=EventRule().apply {
        name="Improvement adjacency reward";target="All";effect="grant";stat="Culture";amount=50
        adjacent="Natural Wonder"
    }
    fun required(t:QuickTweaks)=t.eventRules.values.any {it.adjacent.isNotEmpty()} ||
        t.abilityRules.values.any {rule ->
            rule.kind=="Improvement" && (rule.target in setOf(ALL,GREAT) || rule.scope=="my") ||
                rule.conditions.any {Unique(it).type==UniqueType.ConditionalAdjacentTo} ||
                rule.effects.any {Unique(it).type==UniqueType.ImprovementStatsForAdjacencies}
        }
}
