package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.models.Religion
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.models.translations.getPlaceholderParameters
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.batch2.*
import com.unciv.quicktweaks.batch3.AccessRule
import com.unciv.quicktweaks.catch1.TerrainPassage
import com.unciv.quicktweaks.catch2.*
import com.unciv.quicktweaks.catch2.extensions.OriginalDefinitions
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksCatch2ExpandedTests {
    @Before fun setup(){UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings();UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)}
    private fun campaign(params:GameParameters=GameParameters().apply {speed="Standard";numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))}):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        for(civ in game.civilizations.filter {it.isMajorCiv()}){val settler=civ.units.getCivUnits().firstOrNull {it.hasUnique(UniqueType.FoundCity)} ?: continue;civ.addCity(settler.getTile().position);settler.destroy()};return game
    }
    private fun ai(game:GameInfo)=game.civilizations.first {it.isMajorCiv() && !it.isHuman()}
    private fun adopt(game:GameInfo,civ:Civilization,vararg names:String){civ.policies.freePolicies=100;for(name in names)civ.policies.adopt(game.ruleset.policies.getValue(name))}
    private fun change(game:GameInfo,kind:String,name:String,index:Int,values:List<String>,scope:String="my")=OriginalAbilities.template(name,QuickTweaksCatalog.baseline(game),kind).apply {this.scope=scope;set(index,AbilityRules.editValues(originalEffects[index],values))}
    private fun apply(game:GameInfo,vararg edits:OriginalAbilityEdit):GameInfo {val tweaks=game.quickTweaks?.copy() ?: QuickTweaks();for(edit in edits)tweaks.originalAbilities[OriginalAbilities.key(edit)]=edit;return QuickTweaksRules.candidate(json().toJson(game),tweaks)}
    private fun reload(game:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
    private fun research(civ:Civilization,name:String){if(civ.tech.isResearched(name))return;for(pre in civ.gameInfo.ruleset.technologies.getValue(name).prerequisites)research(civ,pre);civ.tech.addTechnology(name,false)}
    private fun religion(game:GameInfo,founder:Civilization,beliefs:List<String>):Religion {
        val religion=Religion("Catch2 faith",game,founder);game.religions[religion.name]=religion;founder.religionManager.religion=religion
        for(name in beliefs)religion.addBelief(name)
        for(city in game.getCities())city.religion.addPressure(religion.name,10000)
        return religion
    }
    @Test fun policyPersonalReplacementLeavesAIDefinitionAndGraphUntouchedAndScopeSwitchesCleanly(){
        var game=campaign();for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game)))adopt(game,civ,"Tradition","Aristocracy")
        val edit=change(game,"Policy","Aristocracy",0,listOf("25","All","in all cities"));game=reload(apply(game,edit))
        fun bonus(civ:Civilization)=civ.getMatchingUniques(UniqueType.PercentProductionWonders).single {it.sourceObjectName=="Aristocracy"}.params[0]
        assertEquals("25",bonus(game.getCurrentPlayerCivilization()));assertEquals("+15",bonus(ai(game)))
        assertEquals("+15",Unique(game.ruleset.policies.getValue("Aristocracy").uniques[0]).params[0]);assertSame(game.ruleset.policies["Aristocracy"],game.getCurrentPlayerCivilization().policies.getPolicyByName("Aristocracy"))
        assertEquals(1,game.getCurrentPlayerCivilization().policies.branchCompletionMap[game.ruleset.policyBranches["Tradition"]])
        edit.scope="all";game=apply(game,edit);assertEquals("25",bonus(ai(game)));edit.scope="my";game=apply(game,edit);assertEquals("+15",bonus(ai(game)))
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());assertEquals("+15",bonus(game.getCurrentPlayerCivilization()))
    }
    @Test fun policyAdoptionAfterPersonalEditUsesOwnValuesWithoutExtraRewards(){
        var game=campaign();val edit=change(game,"Policy","Citizenship",0,listOf("Farm","100"));game=apply(game,edit)
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game)))adopt(game,civ,"Liberty","Citizenship")
        fun rate(civ:Civilization)=civ.getMatchingUniques(UniqueType.ImprovementTimeIncrease).single {it.sourceObjectName=="Citizenship"}.params
        assertEquals(listOf("Farm","100"),rate(game.getCurrentPlayerCivilization()));assertEquals(listOf("all","+25"),rate(ai(game)))
        val workers=game.getCurrentPlayerCivilization().units.getCivUnits().count {it.name=="Worker"};game=reload(apply(game,edit));assertEquals(workers,game.getCurrentPlayerCivilization().units.getCivUnits().count {it.name=="Worker"})
    }
    @Test fun followerBeliefScopeUsesRecipientCityEvenWhenAIFoundedReligion(){
        var game=campaign();val source=game.ruleset.beliefs.getValue("Feed the World").uniques.toList()
        religion(game,ai(game),listOf("Church Property","Feed the World"));game=reload(game)
        val edit=change(game,"Belief","Feed the World",0,listOf("+4 Food","Shrine"));game=apply(game,edit)
        fun food(civ:Civilization)=civ.cities.first().getMatchingUniques(UniqueType.StatsFromObject).single {it.sourceObjectName=="Feed the World" && it.params[1]=="Shrine"}.stats.food
        assertEquals(4f,food(game.getCurrentPlayerCivilization()),0f);assertEquals(1f,food(ai(game)),0f);assertEquals(source,game.ruleset.beliefs.getValue("Feed the World").uniques)
        assertTrue(game.getCurrentPlayerCivilization().cities.first().religion.getMajorityReligionName()!=null)
        game=reload(game);assertEquals(4f,food(game.getCurrentPlayerCivilization()),0f);assertEquals(1f,food(ai(game)),0f)
        edit.scope="all";game=apply(game,edit);assertEquals(4f,food(ai(game)),0f)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());assertEquals(1f,food(game.getCurrentPlayerCivilization()),0f)
    }
    @Test fun founderBeliefPersonalScopeFollowsFounderInsteadOfFollowerCities(){
        for(humanFounder in listOf(false,true)){
            var game=campaign();val founder=if(humanFounder)game.getCurrentPlayerCivilization() else ai(game)
            religion(game,founder,listOf("Church Property","Feed the World"));game=reload(game)
            val edit=change(game,"Belief","Church Property",0,listOf("+8 Gold"));game=reload(apply(game,edit))
            val civ=if(humanFounder)game.getCurrentPlayerCivilization() else ai(game)
            assertEquals(if(humanFounder)8f else 2f,civ.getMatchingUniques(UniqueType.StatsFromGlobalCitiesFollowingReligion).single {it.sourceObjectName=="Church Property"}.stats.gold,0f)
            assertEquals(2,game.getCities().count {it.religion.getMajorityReligionName()=="Catch2 faith"})
        }
    }
    @Test fun technologyPersonalNumericBonusKeepsResearchUnlocksCostsAndBorrowedUnitRules(){
        var game=campaign();val source=game.ruleset.technologies.values.first {it.uniqueObjects.any {u->u.type==UniqueType.Movement}}
        val index=source.uniqueObjects.indexOfFirst {it.type==UniqueType.Movement};val edit=change(game,"Technology",source.name,index,listOf("3"))
        val prereqs=source.prerequisites.toSet();val cost=source.cost
        val access=AccessRule().apply {targets.add("Hoplite")};game.quickTweaks=QuickTweaks().apply {accessRules[access.id]=access}
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game)))research(civ,source.name)
        val researched=game.getCurrentPlayerCivilization().tech.techsResearched.toSet();val culture=game.getCurrentPlayerCivilization().policies.storedCulture
        game=reload(apply(game,edit))
        fun movement(civ:Civilization)=civ.getMatchingUniques(UniqueType.Movement,GameContext.IgnoreConditionals).filter {it.sourceObjectName==source.name}.single().params[0]
        assertEquals("3",movement(game.getCurrentPlayerCivilization()));assertEquals(Unique(source.uniques[index]).params[0],movement(ai(game)))
        assertEquals(prereqs,game.ruleset.technologies.getValue(source.name).prerequisites);assertEquals(cost,game.ruleset.technologies.getValue(source.name).cost)
        assertEquals(researched,game.getCurrentPlayerCivilization().tech.techsResearched);assertEquals(culture,game.getCurrentPlayerCivilization().policies.storedCulture)
        assertEquals(1,game.quickTweaks!!.accessRules.size);assertTrue(game.getCurrentPlayerCivilization().tech.unitsCanEmbark)
        assertNotNull(OriginalAbilities.effectProblem("Enables embarkation for land units",game.ruleset,"Technology",source))
        assertNotNull(OriginalAbilities.effectProblem("[All] units may enter ocean tiles",game.ruleset,"Technology",source))
        edit.scope="all";game=apply(game,edit);assertEquals("3",movement(ai(game)))
        for(column in game.ruleset.techColumns)for(tech in column.techs){assertSame(tech,game.ruleset.technologies[tech.name]);assertSame(column,tech.column)}
    }
    @Test fun linkedImprovementBonusesKeepTechnologyGateAndEarlierStatAbilityEdits(){
        var game=campaign();val base=QuickTweaksCatalog.baseline(game);assertTrue(OriginalDefinitions.relatedImprovements("Civil Service",base).any {it.name=="Farm"})
        val farm=base.tileImprovements.getValue("Farm");val index=farm.uniqueObjects.indexOfFirst {it.getModifiers(UniqueType.ConditionalTech).any {u->u.params[0]=="Civil Service"}}
        val edit=change(game,"Improvement","Farm",index,listOf("+4 Food","Fresh water"),"all")
        val bundle=AbilityRule().apply {kind="Improvement";target="Farm";scope="all";effects.add("[+1 Culture]")}
        game.quickTweaks=QuickTweaks().apply {objects["Improvement/Farm"]=ObjectStatOverride().apply {values["Food"]=5.0};abilityRules[bundle.id]=bundle}
        val civ=game.getCurrentPlayerCivilization();val tile=civ.cities.first().getCenterTile().neighbors.first {it.getUnits().none() && !it.isCityCenter()};tile.baseTerrain="Grassland";tile.naturalWonder=null;tile.tileResource=null;tile.setTerrainFeatures(emptyList());tile.hasBottomRiver=true;tile.setTerrainTransients();civ.cities.first().expansion.takeOwnership(tile);tile.setImprovement("Farm",civ)
        game=reload(apply(game,edit));val before=game.tileMap[tile.position].stats.getTileStats(game.getCurrentPlayerCivilization()).food
        assertEquals(5f,game.ruleset.tileImprovements.getValue("Farm").food,0f);assertEquals(1f,game.tileMap[tile.position].stats.getTileStats(game.getCurrentPlayerCivilization()).culture,0f)
        research(game.getCurrentPlayerCivilization(),"Civil Service");assertEquals(before+4f,game.tileMap[tile.position].stats.getTileStats(game.getCurrentPlayerCivilization()).food,0f)
        assertEquals(Unique(farm.uniques[index]).modifiers.map {it.text},Unique(edit.effect(index)).modifiers.map {it.text})
        edit.scope="my";assertNotNull(OriginalAbilities.problem(edit,base))
    }
    @Test fun promotionPersonalEffectsPreserveExperienceIdentityRemovalAndTree(){
        var game=campaign();val source=game.ruleset.unitPromotions.getValue("Drill I");val original=source.uniques.toList();val edit=change(game,"Promotion","Drill I",0,listOf("40"))
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game))){val unit=civ.units.getCivUnits().first {it.baseUnit.isMilitary};unit.promotions.XP=42;unit.promotions.addPromotion("Drill I",true)}
        game=reload(apply(game,edit))
        fun unit(civ:Civilization)=civ.units.getCivUnits().first {"Drill I" in it.promotions.promotions}
        fun strength(civ:Civilization)=unit(civ).getMatchingUniques(UniqueType.Strength,GameContext.IgnoreConditionals).single {it.sourceObjectName=="Drill I"}.params[0]
        assertEquals("40",strength(game.getCurrentPlayerCivilization()));assertEquals(Unique(original[0]).params[0],strength(ai(game)))
        assertEquals(42,unit(game.getCurrentPlayerCivilization()).promotions.XP);assertEquals(source.prerequisites,game.ruleset.unitPromotions.getValue("Drill I").prerequisites);assertEquals(source.unitTypes,game.ruleset.unitPromotions.getValue("Drill I").unitTypes)
        val personal=unit(game.getCurrentPlayerCivilization());assertSame(game.ruleset.unitPromotions["Drill I"],personal.promotions.getPromotions().first {it.name=="Drill I"})
        personal.promotions.removePromotion("Drill I");assertFalse("Drill I" in personal.promotions.promotions)
        personal.setStatus("Drill I",3)
        assertEquals("40",personal.getMatchingUniques(UniqueType.Strength,GameContext.IgnoreConditionals).single {it.sourceObjectName=="Drill I"}.params[0])
        personal.capturedBy(ai(game))
        assertEquals("+15",personal.getMatchingUniques(UniqueType.Strength,GameContext.IgnoreConditionals).single {it.sourceObjectName=="Drill I"}.params[0])
        assertEquals(3,personal.getStatus("Drill I")!!.turnsLeft)
        assertNotNull(OriginalAbilities.effectProblem("[This Unit] heals [50] HP",game.ruleset,"Promotion",source))
    }
    @Test fun expandedMixedPresetCopiesPersonalScopeAndFollowsHumanInAnotherCampaign(){
        var game=campaign();val tech=game.ruleset.technologies.values.first {it.uniqueObjects.any {u->u.type==UniqueType.Movement}};val index=tech.uniqueObjects.indexOfFirst {it.type==UniqueType.Movement}
        val edits=listOf(change(game,"Policy","Aristocracy",0,listOf("25","All","in all cities")),change(game,"Belief","Feed the World",0,listOf("+4 Food","Shrine")),change(game,"Technology",tech.name,index,listOf("3")),change(game,"Promotion","Drill I",0,listOf("40")))
        game.quickTweaks=QuickTweaks().apply {TileRules.upsert(this,TileRules.oasis());TileRules.upsert(this,TerrainPassage.template())};game=apply(game,*edits.toTypedArray());game=reload(game)
        val preset=QuickTweaksCatalog.capture(game,"Expanded personal");assertEquals(10,preset.formatVersion);assertEquals(1000015,game.version.number);assertEquals(6,preset.entries.size);assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val entry=preset.entries.first {it.originalAbility!=null};assertEquals("My nation",QuickTweaksCatalog.scopeLabel(entry,game));entry.copy().originalAbility!!.scope="all";assertEquals("my",entry.originalAbility!!.scope)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,true));assertEquals(4,game.quickTweaks!!.originalAbilities.size)
        val other=campaign(GameParameters().apply {speed="Standard";numberOfCityStates=0;players.clear();players.add(Player("Egypt",PlayerType.Human));players.add(Player("Greece"))})
        val moved=QuickTweaksRules.candidate(json().toJson(other),QuickTweaksCatalog.applyEntries(other,preset.entries,true));adopt(moved,moved.getCurrentPlayerCivilization(),"Tradition","Aristocracy")
        assertEquals("25",moved.getCurrentPlayerCivilization().getMatchingUniques(UniqueType.PercentProductionWonders).single {it.sourceObjectName=="Aristocracy"}.params[0])
        val reset=moved.quickTweaks!!.copy();QuickTweaksCatalog.remove(reset,entry);assertEquals(3,reset.originalAbilities.size);assertEquals(2,reset.tileRules.size)
    }
    @Test fun beliefSubtypeAndSourceChecksRejectIncompatibleOrChangedEntries(){
        val game=campaign();val follower=game.ruleset.beliefs.getValue("Feed the World");val founder=game.ruleset.beliefs.getValue("Church Property")
        assertNotNull(OriginalAbilities.effectProblem(founder.uniques[0],game.ruleset,"Belief",follower));assertNull(OriginalAbilities.effectProblem(founder.uniques[0],game.ruleset,"Belief",founder))
        val edit=change(game,"Belief",follower.name,0,listOf("+4 Food","Shrine"));edit.scope="none";assertNotNull(OriginalAbilities.problem(edit,game.ruleset));edit.scope="my";edit.originalEffects[0]="Missing old source";assertNotNull(OriginalAbilities.problem(edit,game.ruleset))
        val old=QuickTweaksPreset().apply {formatVersion=9};assertTrue(QuickTweaksCatalog.preview(game,old).isEmpty())
    }
    @Test fun bothDownloadedRulesetsKeepOwnMetadataAndSupportPersonalAvailableCategories(){
        val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")){
            val source=Ruleset().apply {name=folder;load(FileHandle(root).child(folder).child("jsons"))};RulesetCache[folder]=source
            try{
                val params=GameParameters().apply {baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0;players.clear();source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))}}
                var game=campaign(params);var checked=0
                for(kind in listOf("Policy","Belief","Technology","Promotion")){
                    val candidate=OriginalDefinitions.objects(kind,game.ruleset).firstOrNull {obj->obj.uniques.any {OriginalAbilities.effectProblem(it,game.ruleset,kind,obj)==null && Unique(it).params.any {p->p.toIntOrNull()!=null}}} ?: continue
                    val index=candidate.uniques.indexOfFirst {OriginalAbilities.effectProblem(it,game.ruleset,kind,candidate)==null && Unique(it).params.any {p->p.toIntOrNull()!=null}}
                    val original=candidate.uniques.toList();val values=Unique(original[index]).params.map {if(it.toIntOrNull()!=null)(it.toInt()+1).toString() else it}
                    val edit=change(game,kind,candidate.name,index,values);assertNull(folder+"/"+kind,OriginalAbilities.problem(edit,QuickTweaksCatalog.baseline(game)));game=reload(apply(game,edit))
                    assertEquals(original,OriginalDefinitions.find(kind,candidate.name,game.ruleset)!!.uniques);assertEquals(edit.effects(),OriginalDefinitions.forCiv(game.getCurrentPlayerCivilization(),kind,candidate.name)!!.uniques)
                    assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Available categories")).all {it.problem==null});checked++
                }
                assertTrue(folder,checked>=2)
            }finally{RulesetCache.remove(folder)}
        }
    }
}