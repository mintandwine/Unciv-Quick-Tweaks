package com.unciv.quicktweaks.zatch1

import com.unciv.logic.*
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.batch3.AccessRules
import com.unciv.quicktweaks.catch3.EventRules
import com.unciv.quicktweaks.datch3.CanalPassage
import com.unciv.quicktweaks.datch3.TerrainWork
import com.unciv.quicktweaks.datch4.Redeployment
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork

/** Read-only adapter over the same catalog, validators and native conditional evaluator as gameplay. */
object RuleDiagnostics {
    data class Line(val status: String, val text: String)
    fun conditions(tags: List<String>, context: GameContext): List<Line> = tags.map { tag ->
        val u=Unique(tag)
        val tileTypes=setOf(UniqueType.ConditionalInTiles,UniqueType.ConditionalInTilesNot,UniqueType.ConditionalNearTiles,
            UniqueType.ConditionalNeighborTiles,UniqueType.ConditionalFightingInTiles,UniqueType.ConditionalAdjacentTo)
        val status=when {
            u.type==null -> "UNKNOWN"
            u.type in tileTypes && context.relevantTile==null -> "NEEDS TILE"
            u.type?.targetTypes?.any {it.modifierType==UniqueTarget.ModifierType.Other}==true -> "EVENT / MODIFIER"
            u.type?.canAcceptUniqueTarget(UniqueTarget.Conditional)!=true -> "UNKNOWN"
            Conditionals.conditionalApplies(null,u,context) -> "MET"
            else -> "NOT MET"
        }
        Line(status,tag)
    }
    fun explain(info:GameInfo,entry:QuickTweakEntry,context:GameContext,base:com.unciv.models.ruleset.Ruleset=QuickTweaksCatalog.baseline(info)):List<Line> = buildList {
        val error=QuickTweaksCatalog.validationError(info,base,entry)
        add(Line(if(error==null)"VALID" else "REVIEW",error ?: "Content and saved values pass the same editor / preset validator."))
        val civ=context.relevantCiv
        val scope=entry.deployment?.scope ?: entry.navalSlot?.scope ?: entry.garrison?.scope ?: entry.eventRule?.scope ?: entry.abilityRule?.scope ?: entry.accessRule?.scope ?: entry.originalAbility?.scope ?:
            entry.waterAccess?.scope ?: entry.testMode?.let {"my"} ?: entry.tileRule?.let {if(it.type=="placement")"all" else if(it.type=="protection")it.workers else it.builders} ?: entry.scope
        val matches=civ!=null && when(scope){"my","human"->civ.isHuman();"ai"->!civ.isHuman();"cityStates"->civ.isCityState;"nation"->civ.civName==entry.nation;else->true}
        add(Line(if(matches)"SCOPE MET" else "SCOPE NOT MET",QuickTweaksCatalog.scopeLabel(entry,info)+"; selected: "+(civ?.civName ?: "none")))
        add(Line("SOURCE",QuickTweaksCatalog.description(entry,base)))
        entry.eventRule?.let { rule ->
            add(Line("WAITING FOR EVENT",EventRules.events[rule.event].orEmpty()+
                (if(EventRules.needsSource(rule.event))": "+rule.target else "")+
                ". Checking conditions does not trigger a reward."))
            addAll(conditions(rule.conditions().tags(),context))
            if(rule.effect=="unit" && civ!=null) {
                val unit=info.ruleset.units[rule.rewardUnit]
                add(Line("PLACEMENT",if(unit==null)"Reward Unit is missing." else
                    "Native equivalent: "+civ.getEquivalentUnit(unit).name+". Requires legal room; native unit caps still apply."))
            }
        }
        entry.abilityRule?.let { rule ->
            val unit=context.relevantUnit
            val target=when(rule.kind) {
                "Unit" -> unit?.let {AbilityRules.matchesUnit(rule.target,it)}
                "Promotion" -> unit?.let {u->u.promotions.getPromotions().any {it.name==rule.target}}
                "Nation" -> civ?.let {it.civName==rule.target}
                "Building" -> context.relevantCity?.cityConstructions?.isBuilt(rule.target)
                "Improvement" -> context.relevantTile?.getUnpillagedTileImprovement()?.let {com.unciv.quicktweaks.catch5.Adjacency.matches(rule.target,it)}
                else -> null
            }
            add(Line(if(target==null)"NEEDS CONTEXT" else if(target)"TARGET MET" else "TARGET NOT MET",
                "Target: "+AbilityRules.targetLabel(rule,base)+". Select the relevant Unit / City to check possession."))
            addAll(conditions(rule.conditions,context))
            for(effect in rule.effects) {
                val own=Unique(effect).modifiers.filter {it.type?.targetTypes?.any {t->t.modifierType==UniqueTarget.ModifierType.Conditional}==true}.map {it.text}
                if(own.isNotEmpty()){add(Line("EFFECT CONDITIONS",effect));addAll(conditions(own,context))}
            }
        }
        entry.accessRule?.let { rule ->
            addAll(conditions(rule.conditions.selection().tags(),context))
            if(rule.type!="unit") {
                val unit=context.relevantUnit
                val target=unit?.let {if(rule.type=="upgrade")it.name==rule.source else AccessRules.matches(it,rule.source)}
                add(Line(if(target==null)"NEEDS UNIT" else if(target)"TARGET MET" else "TARGET NOT MET","Receiving Unit: "+rule.source))
            }
            add(Line("NATIVE REQUIREMENTS","Adds choices only. Technology, resources, Gold, XP and legal upgrade placement are still checked by the game."))
        }
        entry.originalAbility?.let { edit ->
            val active=when(edit.kind) {
                "Nation" -> civ?.let {it.civName==edit.name}
                "Unit" -> context.relevantUnit?.let {it.name==edit.name}
                "Building" -> context.relevantCity?.cityConstructions?.isBuilt(edit.name)
                "Promotion" -> context.relevantUnit?.let {u->u.promotions.getPromotions().any {it.name==edit.name}}
                "Technology" -> civ?.tech?.isResearched(edit.name)
                "Policy" -> civ?.policies?.isAdopted(edit.name)
                else -> null
            }
            add(Line(if(active==null)"NEEDS CONTEXT" else if(active)"SOURCE HELD" else "SOURCE NOT HELD",
                edit.kind+": "+edit.name+". Native eligibility still applies; changing a Belief does not grant that Belief."))
            for(text in edit.effects()) {
                val tags=Unique(text).modifiers.filter {it.type?.targetTypes?.any {t->t.modifierType==UniqueTarget.ModifierType.Conditional}==true}.map {it.text}
                if(tags.isNotEmpty()){add(Line("EFFECT CONDITIONS",text));addAll(conditions(tags,context))}
            }
        }
        entry.citySetting?.let {setting ->
            val city=com.unciv.quicktweaks.city.CitySettings.find(info,setting.cityId)
            val problem = com.unciv.quicktweaks.city.CitySettings.presetProblem(info, setting)
            if (problem != null) add(Line("CITY UNAVAILABLE", problem))
            else {
                setting.governor?.let { add(Line("GOVERNOR", it.label)) }
                if (city != null && setting.deploymentOrder != null)
                    add(Line("CITY SETTINGS", com.unciv.quicktweaks.city.CityQuickTweaks.deploymentStatus(city)))
            }
        }
        entry.deployment?.let {
            val city=context.relevantCity
            val unit=context.relevantUnit
            val next=if(city!=null && unit!=null)com.unciv.quicktweaks.datch2.Deployment.destination(city,unit.baseUnit) else null
            add(Line(if(city==null)"NEEDS CITY" else "DEPLOYMENT",
                if(city==null)"Select the producing City to inspect deployment." else
                    "Tiles in order: "+(com.unciv.quicktweaks.datch2.Deployment.effective(city)?.let { rule ->
                        com.unciv.quicktweaks.datch2.Deployment.candidates(city, rule).joinToString { it.position.toPrettyString() }
                    } ?: "deployment inactive")+
                    "; next new "+(unit?.name ?: "Unit (select a Unit to preview)")+": "+(next?.position?.toString() ?: "native fallback / unavailable")+
                    ". Preview only; no Unit created."))
        }
        entry.navalSlot?.let {
            val tile=context.relevantTile ?: context.relevantCity?.getCenterTile()
            add(Line(if(tile==null)"NEEDS TILE" else "SLOTS",
                if(tile==null)"Select a City or water tile to inspect its military slots." else
                    com.unciv.quicktweaks.datch1.navalslot.NavalSlots.military(tile).joinToString {it.name}+
                        "; extra slot available here: "+(civ!=null && com.unciv.quicktweaks.datch1.navalslot.NavalSlots.allows(tile,civ))+
                        "; separate affected military stacks before disabling or narrowing."))
        }
        entry.garrison?.let {
            val city=context.relevantCity
            val unit=city?.getGarrison()
            add(Line(if(city==null)"NEEDS CITY" else if(unit==null)"NO GARRISON" else "GARRISON",
                if(city==null)"Select a City to inspect its eligible garrison." else
                    "Policy garrison: "+(unit?.name ?: "none")+"; city strength unit: "+
                    (com.unciv.quicktweaks.datch1.GarrisonEligibility.defenseUnit(city)?.name ?: "none")))
        }
        val tileRule = entry.tileRule
        if (tileRule != null && TerrainWork.isRule(tileRule.type) && error == null) {
            val unit = context.relevantUnit
            if (unit == null) add(Line("NEEDS UNIT", "Select a Unit to check terrain work on its current tile."))
            else for (feature in tileRule.allowed) {
                val reason = TerrainWork.explain(tileRule, unit, feature)
                add(Line(if (reason == null) "AVAILABLE" else "UNAVAILABLE",
                    (if (tileRule.type == ShorelineWork.TYPE) feature else TerrainWork.title(tileRule.type, feature)) +
                        " — " + (reason ?: if (tileRule.type == ShorelineWork.TYPE) "Choose an adjacent target."
                        else TerrainWork.duration(TerrainWork.workTurns(tileRule, unit, unit.currentTile, feature)))))
            }
        }
        if (tileRule?.type == Redeployment.TYPE && error == null) {
            val unit = context.relevantUnit
            if (unit == null) add(Line("NEEDS UNIT", "Select a Unit to check Redeploy from its current tile."))
            else {
                val problem = Redeployment.explain(unit, tileRule)
                add(Line(if (problem == null) "AVAILABLE" else "UNAVAILABLE",
                    "Redeploy — " + (problem ?: "An eligible destination is available.")))
            }
        } else if (tileRule?.type == CanalPassage.TYPE) {
            val tile = context.relevantTile
            add(when {
                tile == null || civ == null -> Line("NEEDS TILE", "Select a tile and nation to check canal passage.")
                CanalPassage.matches(tileRule, tile, civ) ->
                    Line("CANAL ACTIVE", "Ships use normal border, occupancy and movement checks here.")
                else -> Line("CANAL INACTIVE", "This tile or nation falls outside the saved canal rule.")
            })
        } else if (tileRule != null || entry.waterAccess != null || entry.testMode != null)
            add(Line("RULE CHECK","Configuration and Scope shown above. This page does not simulate a tile action, purchase or construction."))
        if(entry.eventRule==null && entry.abilityRule==null && entry.accessRule==null && entry.originalAbility==null && entry.garrison==null && entry.navalSlot==null && entry.deployment==null && entry.citySetting==null)
            add(Line("VALUES","These are configured base values. Native bonuses and requirements are calculated separately by the game."))
    }
}
