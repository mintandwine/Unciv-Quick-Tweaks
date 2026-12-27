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
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.models.translations.getPlaceholderParameters
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.batch1.preservation.FeaturePreservation
import com.unciv.quicktweaks.batch2.*
import com.unciv.quicktweaks.batch3.AccessRule
import com.unciv.quicktweaks.batch4.WaterAccessRule
import com.unciv.quicktweaks.catch1.TerrainPassage
import com.unciv.quicktweaks.catch2.*
import com.unciv.quicktweaks.testmode.TestModeRule
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import org.junit.Assert.*
import kotlin.math.roundToInt
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksCatch2Tests {
    @Before fun setup(){UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings();UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)}
    private fun campaign(params:GameParameters=GameParameters().apply {speed="Standard";numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))}):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        for(civ in game.civilizations.filter {it.isMajorCiv()}) {
            val settler=civ.units.getCivUnits().firstOrNull {it.hasUnique(UniqueType.FoundCity)} ?: continue
            civ.addCity(settler.getTile().position);settler.destroy()
        }
        return game
    }
    private fun adopt(game:GameInfo,civ:Civilization,vararg names:String){civ.policies.freePolicies=100;for(name in names)civ.policies.adopt(game.ruleset.policies.getValue(name))}
    private fun edit(game:GameInfo,name:String,index:Int,values:List<String>)=OriginalAbilities.template(name,QuickTweaksCatalog.baseline(game)).apply {set(index,AbilityRules.editValues(originalEffects[index],values))}
    private fun apply(game:GameInfo,vararg edits:OriginalAbilityEdit):GameInfo {
        val tweaks=game.quickTweaks?.copy() ?: QuickTweaks();for(edit in edits)tweaks.originalAbilities[OriginalAbilities.key(edit)]=edit
        return QuickTweaksRules.candidate(json().toJson(game),tweaks)
    }
    @Test fun adoptedNumericEffectReplacesInsteadOfStackingForHumanAndAI() {
        var game=campaign();val base=QuickTweaksCatalog.baseline(game);val original=base.policies.getValue("Aristocracy").uniques.toList()
        for(civ in game.civilizations.filter {it.isMajorCiv()})adopt(game,civ,"Tradition","Aristocracy")
        val draft=edit(game,"Aristocracy",0,listOf("+25","All","in all cities"));game=apply(game,draft)
        for(civ in game.civilizations.filter {it.isMajorCiv()}) {
            val bonus=civ.getMatchingUniques(UniqueType.PercentProductionWonders).filter {it.sourceObjectName=="Aristocracy"}.toList()
            assertEquals(1,bonus.size);assertEquals("+25",bonus.single().params[0])
            val city=civ.cities.first();city.cityConstructions.constructionQueue.clear();city.cityConstructions.constructionQueue.add("Stonehenge");city.cityStats.update()
            assertTrue(city.cityStats.statPercentBonusTree.totalStats.production>=25f)
        }
        assertEquals(original,base.policies.getValue("Aristocracy").uniques)
        game=apply(game,draft);assertEquals(1,game.getCurrentPlayerCivilization().getMatchingUniques(UniqueType.PercentProductionWonders).count {it.sourceObjectName=="Aristocracy"})
    }
    @Test fun openerDoesNotActivateBeforeAdoptionAndCityYieldUpdatesAfterAdoption() {
        var game=campaign();val city=game.getCurrentPlayerCivilization().cities.first();city.cityStats.update();val before=city.cityStats.baseStatTree.totalStats.culture
        game=apply(game,edit(game,"Tradition",0,listOf("+7 Culture","in capital")))
        var civ=game.getCurrentPlayerCivilization();assertFalse(civ.policies.isAdopted("Tradition"));assertEquals(before,civ.cities.first().cityStats.baseStatTree.totalStats.culture,0.001f)
        adopt(game,civ,"Tradition");assertEquals(before+7,civ.cities.first().cityStats.baseStatTree.totalStats.culture,0.001f)
        game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));civ=game.getCurrentPlayerCivilization();assertEquals(before+7,civ.cities.first().cityStats.baseStatTree.totalStats.culture,0.001f)
    }
    @Test fun finisherAndOpenerGraphAreFreshConsistentAndCompleteNormally() {
        var game=campaign();val source=QuickTweaksCatalog.baseline(game);val draft=edit(game,"Tradition Complete",0,listOf("+30","in all cities"));game=apply(game,draft)
        val branch=game.ruleset.policyBranches.getValue("Tradition");assertSame(branch,game.ruleset.policies["Tradition"]);assertSame(branch,branch.branch);assertNotSame(source.policyBranches["Tradition"],branch)
        for(policy in branch.policies){assertSame(branch,policy.branch);assertSame(policy,game.ruleset.policies[policy.name])}
        val civ=game.getCurrentPlayerCivilization();adopt(game,civ,"Tradition","Aristocracy","Legalism","Oligarchy","Landed Elite","Monarchy")
        assertTrue(civ.policies.isAdopted("Tradition Complete"));assertEquals("+30",civ.getMatchingUniques(UniqueType.GrowthPercentBonus).single {it.sourceObjectName=="Tradition Complete"}.params[0])
        assertTrue(civ.cities.first().cityConstructions.getBuiltBuildings().any {it.name=="Aqueduct"})
        assertEquals(source.policies.getValue("Aristocracy").requires,game.ruleset.policies.getValue("Aristocracy").requires)
    }
    @Test fun workerRateAndFilterUseNativeBuildTimeAndFreeWorkerIsNeverReplayed() {
        var game=campaign();val draft=edit(game,"Citizenship",0,listOf("Farm","+100"));game=apply(game,draft)
        var civ=game.getCurrentPlayerCivilization();adopt(game,civ,"Liberty");val before=civ.units.getCivUnits().count {it.name=="Worker"};adopt(game,civ,"Citizenship")
        assertEquals(before+1,civ.units.getCivUnits().count {it.name=="Worker"})
        val worker=civ.units.getCivUnits().first {it.name=="Worker"};val farm=game.ruleset.tileImprovements.getValue("Farm");val mine=game.ruleset.tileImprovements.getValue("Mine")
        assertEquals((farm.turnsToBuild/2f).roundToInt(),farm.getTurnsToBuild(civ,worker));assertEquals(mine.turnsToBuild,mine.getTurnsToBuild(civ,worker))
        val culture=civ.policies.storedCulture;val free=civ.policies.freePolicies;val count=civ.units.getCivUnits().count();val adopted=civ.policies.getAdoptedPolicies().toSet()
        val preset=QuickTweaksCatalog.capture(game,"Worker rate")
        repeat(2){game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaksCatalog.applyEntries(game,preset.entries,true));game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))}
        civ=game.getCurrentPlayerCivilization();assertEquals(count,civ.units.getCivUnits().count());assertEquals(culture,civ.policies.storedCulture);assertEquals(free,civ.policies.freePolicies);assertEquals(adopted,civ.policies.getAdoptedPolicies())
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());civ=game.getCurrentPlayerCivilization();assertEquals(count,civ.units.getCivUnits().count());assertEquals((farm.turnsToBuild/1.25f).roundToInt(),game.ruleset.tileImprovements.getValue("Farm").getTurnsToBuild(civ,civ.units.getCivUnits().first {it.name=="Worker"}))
    }
    @Test fun qualitativeEffectsCanBeDisabledBorrowedAndResetWithoutChangingPolicyOwnership() {
        var game=campaign();adopt(game,game.getCurrentPlayerCivilization(),"Tradition","Oligarchy")
        val draft=OriginalAbilities.template("Oligarchy",game.ruleset).apply {set(0,"");additions.add("Notified of new Barbarian encampments")}
        assertTrue(game.getCurrentPlayerCivilization().hasUnique(UniqueType.UnitsInCitiesNoMaintenance));game=apply(game,draft)
        assertFalse(game.getCurrentPlayerCivilization().hasUnique(UniqueType.UnitsInCitiesNoMaintenance));assertTrue(game.getCurrentPlayerCivilization().hasUnique(UniqueType.NotifiedOfBarbarianEncampments))
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());assertTrue(game.getCurrentPlayerCivilization().hasUnique(UniqueType.UnitsInCitiesNoMaintenance));assertFalse(game.getCurrentPlayerCivilization().hasUnique(UniqueType.NotifiedOfBarbarianEncampments));assertTrue(game.getCurrentPlayerCivilization().policies.isAdopted("Oligarchy"))
    }
    @Test fun conditionsAndUntouchedOneTimeEffectsStayExactAndUnsafeEditsAreRejected() {
        val game=campaign();val draft=OriginalAbilities.template("Discipline",game.ruleset);val original=draft.originalEffects[0]
        draft.set(0,AbilityRules.editValues(original,listOf("+30")));assertNull(OriginalAbilities.problem(draft,game.ruleset));assertEquals(Unique(original).modifiers.map {it.text},Unique(draft.effect(0)).modifiers.map {it.text})
        assertNotNull(OriginalAbilities.effectProblem("Free [Worker] appears",game.ruleset));assertNotNull(OriginalAbilities.effectProblem("[+1 Culture] <upon entering a Golden Age>",game.ruleset))
        assertNotNull(OriginalAbilities.effectProblem("[+1 Culture] per [0] population [in all cities]",game.ruleset));assertNotNull(OriginalAbilities.effectProblem("[NaN]% growth [in all cities]",game.ruleset))
        val citizenship=OriginalAbilities.template("Citizenship",game.ruleset).apply {set(1,"")};assertNotNull(OriginalAbilities.problem(citizenship,game.ruleset))
        draft.set(0,"[+30]% Strength");assertNotNull(OriginalAbilities.problem(draft,game.ruleset))
        val worker=edit(game,"Citizenship",0,listOf("all","+50"));assertEquals("Free [Worker] appears",worker.effects()[1]);assertTrue(OriginalAbilities.library(game.ruleset).none {Unique(it.first).type!!.targetTypes.any { target -> target==UniqueTarget.Triggerable || target==UniqueTarget.UnitTriggerable }})
    }
    @Test fun duplicateOriginalSlotsDoNotTargetWrongOccurrenceAndSourceChangesNeedReview() {
        val test=TestGame();val policy=test.createPolicy("[+1 Culture] [in all cities]","[+1 Culture] [in all cities]");test.createPolicyBranch(policy=policy)
        val draft=OriginalAbilities.template(policy.name,test.ruleset).apply {set(1,"[+3 Culture] [in all cities]")};assertNull(OriginalAbilities.problem(draft,test.ruleset));test.gameInfo.quickTweaks=QuickTweaks().apply {originalAbilities[OriginalAbilities.key(draft)]=draft}
        OriginalAbilities.apply(test.gameInfo,test.ruleset);assertEquals(listOf("[+1 Culture] [in all cities]","[+3 Culture] [in all cities]"),test.ruleset.policies.getValue(policy.name).uniques);assertEquals(listOf("[+1 Culture] [in all cities]","[+1 Culture] [in all cities]"),policy.uniques)
        assertNotNull(OriginalAbilities.problem(draft,test.ruleset))
    }
    @Test fun mixedPresetAllFeatureFamiliesCopyPreviewReapplyIndividualAndAllReset() {
        var game=campaign();val source=game.ruleset.units.getValue("Warrior");val ability=AbilityRule().apply {effects.add("[1] Movement")};val access=AccessRule().apply {targets.add("Hoplite")}
        val draft=edit(game,"Aristocracy",0,listOf("+25","All","in all cities"));val tweaks=QuickTweaks().apply {
            units["Warrior"]=UnitStatOverride().apply {strength=9;sourceFingerprint=QuickTweaksRules.fingerprint(source)};objects["Building/Granary"]=ObjectStatOverride().apply {values["Gold"]=2.0}
            TileRules.upsert(this,TileRules.oasis());TileRules.upsert(this,FeaturePreservation.template(game.ruleset));TileRules.upsert(this,TerrainPassage.template())
            abilityRules[ability.id]=ability;accessRules[access.id]=access;waterAccess=WaterAccessRule();testMode=TestModeRule();originalAbilities[OriginalAbilities.key(draft)]=draft
        }
        game=QuickTweaksRules.candidate(json().toJson(game),tweaks);game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game));assertEquals(1000014,game.version.number)
        val preset=QuickTweaksCatalog.capture(game,"All waves");assertEquals(9,preset.formatVersion);assertEquals(10,preset.entries.size);assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val entry=preset.entries.single {it.originalAbility!=null};val copy=entry.copy();copy.originalAbility!!.changes.clear();assertFalse(entry.originalAbility!!.changes.isEmpty())
        val again=QuickTweaksCatalog.applyEntries(game,preset.entries,true);assertEquals(1,again.originalAbilities.size);game=QuickTweaksRules.candidate(json().toJson(game),again);assertEquals(10,QuickTweaksCatalog.entries(game).size)
        QuickTweaksCatalog.remove(again,entry);assertTrue(again.originalAbilities.isEmpty());assertEquals(3,again.tileRules.size);assertNotNull(again.waterAccess)
        game=QuickTweaksRules.candidate(json().toJson(game),QuickTweaks());UncivFiles.gameInfoToString(game);assertEquals(CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION,game.version)
        val folder=FileHandle("../../build/quick-tweaks-tests/tools/catch2/preset-fixture");val store=QuickTweaksPresetStore(folder);val name=store.save(preset);assertEquals(9,store.list().single().preset!!.formatVersion);store.delete(store.list().single())
    }
    @Test fun missingPolicyAndUpdatedOriginalEffectAreSkippedInPreview() {
        val game=campaign();val draft=edit(game,"Aristocracy",0,listOf("+25","All","in all cities"));val entry=QuickTweakEntry().apply {kind=OriginalAbilities.KIND;name=draft.name;originalAbility=draft}
        val missing=entry.copy().apply {name="Missing Policy";originalAbility!!.name=name};assertNotNull(QuickTweaksCatalog.validationError(game,game.ruleset,missing))
        entry.originalAbility!!.originalEffects[0]="Old version text";assertNotNull(QuickTweaksCatalog.validationError(game,game.ruleset,entry))
        entry.kind="Unit";assertNotNull(QuickTweaksCatalog.validationError(game,game.ruleset,entry))
        val old=QuickTweaksPreset().apply {formatVersion=8};assertTrue(QuickTweaksCatalog.preview(game,old).isEmpty())
    }
    @Test fun downloadedRulesetsUseTheirOwnPolicyEffectsAndUnmodifiedDefinitions() {
        val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")) {
            val source=Ruleset().apply {name=folder;load(FileHandle(root).child(folder).child("jsons"))};RulesetCache[folder]=source
            try {
                val params=GameParameters().apply {baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name;speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0;players.clear();source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))}}
                var game=campaign(params);val policy=game.ruleset.policies.values.first {p->p.uniques.any {OriginalAbilities.effectProblem(it,game.ruleset)==null && Unique(it).params.any {param->param.toDoubleOrNull()!=null || com.unciv.models.stats.Stats.isStats(param)}}}
                val originals=policy.uniques.toList();val index=originals.indexOfFirst {OriginalAbilities.effectProblem(it,game.ruleset)==null && Unique(it).params.any {p->p.toDoubleOrNull()!=null || com.unciv.models.stats.Stats.isStats(p)}}
                val unique=Unique(originals[index]);val values=unique.params.map {if(it.toIntOrNull()!=null)(it.toInt()+1).toString() else if(com.unciv.models.stats.Stats.isStats(it)) "+4 Culture" else it}
                val draft=edit(game,policy.name,index,values);assertNull(folder,OriginalAbilities.problem(draft,game.ruleset));game=apply(game,draft);game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
                assertEquals(draft.effects(),game.ruleset.policies.getValue(policy.name).uniques);assertEquals(originals,policy.uniques);assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Mod Policy")).all {it.problem==null})
                for(branch in game.ruleset.policyBranches.values) {assertSame(branch,game.ruleset.policies[branch.name]);for(p in branch.policies) assertSame(branch,p.branch)}
            } finally {RulesetCache.remove(folder)}
        }
    }
}