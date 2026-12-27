package com.unciv.quicktweaks.catch4

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.*
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unique.*
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.batch2.*
import com.unciv.quicktweaks.batch3.*
import com.unciv.quicktweaks.catch2.*
import com.unciv.quicktweaks.catch2.extensions.OriginalDefinitions
import com.unciv.quicktweaks.catch3.*
import com.unciv.quicktweaks.conditions.RuleConditions
import com.unciv.quicktweaks.zatch1.RuleDiagnostics
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksCatch4Tests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)
    }
    private fun campaign(params:GameParameters=GameParameters().apply {
        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
    }):GameInfo {
        val game=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
        for(civ in game.civilizations.filter {it.isMajorCiv()}){
            val settler=civ.units.getCivUnits().first {it.hasUnique(UniqueType.FoundCity)}
            civ.addCity(settler.currentTile.position);settler.destroy()
        }
        return game
    }
    private fun ai(game:GameInfo)=game.civilizations.first {it.isMajorCiv() && !it.isHuman()}
    private fun apply(game:GameInfo,tweaks:QuickTweaks)=QuickTweaksRules.candidate(json().toJson(game),tweaks)
    private fun reload(game:GameInfo)=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
    private fun extra(game:GameInfo,kind:String,name:String,effect:String,scope:String="my")=
        OriginalAbilities.template(name,QuickTweaksCatalog.baseline(game),kind).apply {this.scope=scope;additions.add(effect)}
    private fun event(kind:String,target:String="",effect:String="grant")=EventRule().apply {
        event=kind;this.target=target;this.effect=effect;stat="Gold";amount=17
    }
    private fun tweak(vararg edits:OriginalAbilityEdit)=QuickTweaks().apply {for(e in edits)originalAbilities[OriginalAbilities.key(e)]=e}

    @Test fun personalUnitAbilitiesComposeWithPersonalStatsAndBundlesAcrossLoadAndCapture(){
        var game=campaign();val baseline=QuickTweaksCatalog.baseline(game);val original=baseline.units.getValue("Warrior").uniques.toList()
        val edit=extra(game,"Unit","Warrior","Can move after attacking")
        val tweaks=tweak(edit).apply {
            units["Warrior"]=UnitStatOverride().apply {movement=7;targetCiv=game.getCurrentPlayerCivilization().civID;sourceFingerprint=QuickTweaksRules.fingerprint(baseline.units.getValue("Warrior"))}
            val bundle=AbilityRule().apply {target="unit:Warrior";effects.add("[1] Range")}
            abilityRules[bundle.id]=bundle
        }
        game=reload(apply(game,tweaks))
        val human=game.getCurrentPlayerCivilization();val warrior=human.units.getCivUnits().first {it.name=="Warrior"}
        val enemy=ai(game).units.getCivUnits().first {it.name=="Warrior"}
        assertTrue(warrior.hasUnique(UniqueType.CanMoveAfterAttacking));assertFalse(enemy.hasUnique(UniqueType.CanMoveAfterAttacking))
        assertEquals(7,warrior.baseUnit.movement);assertTrue(warrior.hasUnique(UniqueType.Range))
        assertEquals(original,baseline.units.getValue("Warrior").uniques)
        assertEquals(original,game.ruleset.units.getValue("Warrior").uniques)
        warrior.capturedBy(ai(game))
        assertFalse(warrior.hasUnique(UniqueType.CanMoveAfterAttacking));assertEquals(baseline.units.getValue("Warrior").movement,warrior.baseUnit.movement)
    }
    @Test fun allUnitEditComposesWithMyNumericOverrideAndReset(){
        var game=campaign();val base=QuickTweaksCatalog.baseline(game)
        val edit=extra(game,"Unit","Warrior","Can move after attacking","all")
        val tweaks=tweak(edit).apply {units["Warrior"]=UnitStatOverride().apply {
            movement=6;targetCiv=game.getCurrentPlayerCivilization().civID;sourceFingerprint=QuickTweaksRules.fingerprint(base.units.getValue("Warrior"))
        }}
        game=apply(game,tweaks)
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game)))assertTrue(civ.units.getCivUnits().first {it.name=="Warrior"}.hasUnique(UniqueType.CanMoveAfterAttacking))
        val reset=tweaks.copy().apply {originalAbilities.clear()};game=apply(game,reset)
        assertEquals(6,QuickTweaksRules.unitFor(game.getCurrentPlayerCivilization(),"Warrior")!!.movement)
        assertFalse(game.getCurrentPlayerCivilization().units.getCivUnits().first {it.name=="Warrior"}.hasUnique(UniqueType.CanMoveAfterAttacking))
    }
    @Test fun buildingPersonalAbilitiesWorkForExistingAndNewBuildingsWithoutLeaking(){
        var game=campaign()
        for(civ in listOf(game.getCurrentPlayerCivilization(),ai(game)))civ.cities.first().cityConstructions.addBuilding("Monument")
        val edit=extra(game,"Building","Monument","[+3 Science]")
        val tweaks=tweak(edit).apply {objects["Building/Monument"]=ObjectStatOverride().apply {values["Culture"]=7.0}}
        game=reload(apply(game,tweaks))
        fun effects(c:Civilization)=c.cities.first().getMatchingUniques(UniqueType.Stats).filter {it.sourceObjectName=="Monument"}.map {it.text}.toList()
        assertTrue(effects(game.getCurrentPlayerCivilization()).contains("[+3 Science]"));assertFalse(effects(ai(game)).contains("[+3 Science]"))
        val human=game.getCurrentPlayerCivilization()
        assertEquals(7f,human.cities.first().cityConstructions.getBuiltBuildings().first {it.name=="Monument"}.culture,0f)
        val cityTile=human.cities.first().getCenterTile().getTilesAtDistance(4).first {it.isLand && it.getOwner()==null && !it.isCityCenter()}
        val city=human.addCity(cityTile.position);city.cityConstructions.addBuilding(game.ruleset.buildings.getValue("Monument"))
        assertTrue(city.cityConstructions.getBuiltBuildings().first {it.name=="Monument"}.uniques.contains("[+3 Science]"))
        assertFalse(game.ruleset.buildings.getValue("Monument").uniques.contains("[+3 Science]"))
    }
    @Test fun nationEditsKeepMetadataAndNumericBonusAndBundle(){
        var game=campaign();val original=QuickTweaksCatalog.baseline(game).nations.getValue("Rome")
        val edit=extra(game,"Nation","Rome","[2] Movement")
        val tweaks=tweak(edit).apply {
            objects["Nation/Rome"]=ObjectStatOverride().apply {values["Science"]=10.0}
            val b=AbilityRule().apply {kind="Nation";target="Rome";scope="all";effects.add("[20]% Strength")};abilityRules[b.id]=b
        }
        game=reload(apply(game,tweaks))
        val civ=game.getCurrentPlayerCivilization()
        assertTrue(civ.nation.uniques.contains("[2] Movement"));assertTrue(civ.nation.uniques.contains("[10]% [Science]"));assertTrue(civ.nation.uniques.contains("[20]% Strength"))
        assertEquals(original.cities,civ.nation.cities);assertEquals(original.leaderName,civ.nation.leaderName)
        assertEquals(original.uniques,game.ruleset.nations.getValue("Rome").uniques.take(original.uniques.size))
        assertFalse(game.ruleset.nations.getValue("Rome").uniques.contains("[2] Movement"))
    }
    @Test fun sharedPolicyAndDiplomacyConditionsSwitchLiveInBundleAccessAndEvents(){
        var game=campaign();val conditions=RuleConditions(policy="Tradition",relationship="friendship",otherNation="Greece")
        val bundle=AbilityRule().apply {target="unit:Warrior";effects.add("Can move after attacking");this.conditions=ArrayList(conditions.tags())}
        val access=AccessRule().apply {targets.add("Hoplite");this.conditions.set(conditions)}
        val rule=event("building","Monument").apply {setConditions(conditions)}
        val tweaks=QuickTweaks().apply {abilityRules[bundle.id]=bundle;accessRules[access.id]=access;eventRules[rule.id]=rule}
        game=apply(game,tweaks);val human=game.getCurrentPlayerCivilization();val other=ai(game)
        human.diplomacyFunctions.makeCivilizationsMeet(other)
        val warrior=human.units.getCivUnits().first {it.name=="Warrior"}
        assertFalse(warrior.hasUnique(UniqueType.CanMoveAfterAttacking));assertFalse(UnitAccess.canTrain(human,"Hoplite"))
        val gold=human.gold;human.cities.first().cityConstructions.triggerNewBuildingUniques(game.ruleset.buildings.getValue("Monument"));assertEquals(gold,human.gold)
        human.policies.freePolicies=10;human.policies.adopt(game.ruleset.policies.getValue("Tradition"))
        assertFalse(warrior.hasUnique(UniqueType.CanMoveAfterAttacking))
        other.getDiplomacyManager(human)!!.setFlag(DiplomacyFlags.DeclarationOfFriendship,20)
        assertTrue(warrior.hasUnique(UniqueType.CanMoveAfterAttacking));assertTrue(UnitAccess.canTrain(human,"Hoplite"))
        human.cities.first().cityConstructions.triggerNewBuildingUniques(game.ruleset.buildings.getValue("Monument"));assertEquals(gold+17,human.gold)
        other.getDiplomacyManager(human)!!.removeFlag(DiplomacyFlags.DeclarationOfFriendship)
        assertFalse(warrior.hasUnique(UniqueType.CanMoveAfterAttacking));assertFalse(UnitAccess.canTrain(human,"Hoplite"))
    }
    @Test fun unitRewardUsesNativeEquivalentAndDoesNotReplayOnReloadOrPreset(){
        var game=campaign();val rule=event("building","Monument","unit").apply {rewardUnit="Swordsman";unitCount=2}
        val tweaks=QuickTweaks().apply {eventRules[rule.id]=rule}
        game=apply(game,tweaks);val human=game.getCurrentPlayerCivilization();val count=human.units.getCivUnits().count()
        human.cities.first().cityConstructions.completeConstruction(game.ruleset.buildings.getValue("Monument"))
        assertEquals(2,human.units.getCivUnits().count {it.name=="Legion"});assertEquals(count+2,human.units.getCivUnits().count())
        game=reload(game);val preset=QuickTweaksCatalog.capture(game,"Unit reward")
        game=apply(game,QuickTweaksCatalog.applyEntries(game,preset.entries,false))
        assertEquals(count+2,game.getCurrentPlayerCivilization().units.getCivUnits().count())
        game=apply(game,QuickTweaks());assertEquals(count+2,game.getCurrentPlayerCivilization().units.getCivUnits().count())
    }
    @Test fun foundingAndExpendingUseRealNativeEventsOnlyOnce(){
        var game=campaign()
        val founding=event("found");val expend=event("expend","Great Person","unit").apply {rewardUnit="Worker"}
        game=apply(game,QuickTweaks().apply {eventRules[founding.id]=founding;eventRules[expend.id]=expend})
        val human=game.getCurrentPlayerCivilization();val gold=human.gold
        val tile=human.cities.first().getCenterTile().getTilesAtDistance(4).first {it.isLand && it.getOwner()==null && !it.isCityCenter()}
        human.addCity(tile.position);assertEquals(gold+17,human.gold)
        val workers=human.units.getCivUnits().count {it.name=="Worker"}
        val person=human.units.addUnit("Great Scientist",human.cities.first())!!
        person.consume();assertEquals(workers+1,human.units.getCivUnits().count {it.name=="Worker"})
        game=reload(game);assertEquals(workers+1,game.getCurrentPlayerCivilization().units.getCivUnits().count {it.name=="Worker"})
    }
    @Test fun nativeDefeatEventRewardsOnlyWinnerOnceIncludingHealXPAndUnit(){
        var game=campaign()
        val rules=listOf(event("defeat","All"),event("defeat","All","xp").apply {amount=9},
            event("defeat","All","heal").apply {amount=20},event("defeat","All","unit").apply {rewardUnit="Worker"})
        game=apply(game,QuickTweaks().apply {for(r in rules)eventRules[r.id]=r})
        val human=game.getCurrentPlayerCivilization();val other=ai(game)
        human.diplomacyFunctions.makeCivilizationsMeet(other)
        val origin=game.tileMap.values.first {t->t.isLand && !t.isCityCenter() && t.getUnits().none() && t.neighbors.any {it.isLand && !it.isCityCenter() && it.getUnits().none()}}
        val near=origin.neighbors.first {it.isLand && !it.isCityCenter() && it.getUnits().none()}
        val attacker=human.units.placeUnitNearTile(origin.position,game.ruleset.units.getValue("Rifleman"))!!
        val defender=other.units.placeUnitNearTile(near.position,game.ruleset.units.getValue("Warrior"))!!
        defender.health=1;attacker.health=60;val xp=attacker.promotions.XP;val gold=human.gold;val enemyGold=other.gold;val workers=human.units.getCivUnits().count {it.name=="Worker"}
        Battle.attack(MapUnitCombatant(attacker),MapUnitCombatant(defender))
        assertTrue(defender.isDestroyed);assertEquals(gold+17,human.gold);assertEquals(enemyGold,other.gold)
        assertTrue(attacker.promotions.XP>=xp+9);assertTrue(attacker.health>60)
        assertEquals(workers+1,human.units.getCivUnits().count {it.name=="Worker"})
        assertEquals(0,human.getTriggeredUniques(UniqueType.TriggerUponDefeatingUnit).count())
    }
    @Test fun capturedOrGiftedCityRebindsPersonalBuildingWithoutConstructionRewards(){
        var game=campaign()
        val edit=extra(game,"Building","Monument","[+3 Science]")
        val rule=event("building","Monument")
        val tweaks=tweak(edit).apply {eventRules[rule.id]=rule}
        game=apply(game,tweaks);val human=game.getCurrentPlayerCivilization();val other=ai(game)
        val city=human.cities.first();city.cityConstructions.addBuilding("Monument")
        val gold=other.gold
        city.moveToCiv(other)
        assertEquals(gold,other.gold)
        assertFalse(city.cityConstructions.getBuiltBuildings().first {it.name=="Monument"}.uniques.contains("[+3 Science]"))
        val before=human.gold;city.moveToCiv(human);assertEquals(before,human.gold)
        assertTrue(city.cityConstructions.getBuiltBuildings().first {it.name=="Monument"}.uniques.contains("[+3 Science]"))
    }
    @Test fun actualCityConquestUsesNativeEventExactlyOnce(){
        var game=campaign()
        val rule=event("conquer").apply {stat="Faith";amount=17}
        game=apply(game,QuickTweaks().apply {eventRules[rule.id]=rule})
        val human=game.getCurrentPlayerCivilization();val other=ai(game);val city=other.cities.first()
        human.diplomacyFunctions.makeCivilizationsMeet(other)
        val tile=city.getCenterTile().neighbors.first {it.isLand && it.getUnits().none() && !it.isCityCenter()}
        val attacker=human.units.placeUnitNearTile(tile.position,game.ruleset.units.getValue("Modern Armor"))!!
        val faith=human.religionManager.storedFaith;city.health=1
        Battle.attack(MapUnitCombatant(attacker),com.unciv.logic.battle.CityCombatant(city))
        assertEquals(human,city.civ);assertEquals(faith+17,human.religionManager.storedFaith)
    }
    @Test fun contextValidationRejectsUnsafeEffectsAndCachedConditionalTraits(){
        val game=campaign()
        for(kind in EventRules.events.keys){
            val r=event(kind,if(EventRules.needsSource(kind))EventRules.targets(kind,game.ruleset).first() else "")
            assertNull(kind,EventRules.problem(r,game.ruleset))
        }
        assertNotNull(EventRules.problem(event("research","Mining","heal"),game.ruleset))
        assertNotNull(EventRules.problem(event("defeat","All","claim"),game.ruleset))
        assertNotNull(EventRules.problem(event("golden").apply {terrain="Forest"},game.ruleset))
        assertNotNull(EventRules.problem(event("building","Monument","unit").apply {rewardUnit="Missing";unitCount=11},game.ruleset))
        val tags=RuleConditions(relationship="friendship",otherNation="Greece").tags()
        assertNotNull(AbilityRules.effectProblem("Ignores terrain cost","Unit",tags,game.ruleset))
        assertNotNull(RuleConditions.validate(listOf("when our relationship with [Missing] is [peace]"),game.ruleset,true))
        assertNotNull(OriginalAbilities.effectProblem("Unbuildable",game.ruleset,"Unit",game.ruleset.units["Warrior"]))
    }
    @Test fun newMixedPresetKeepsOldEntriesDeepCopiesAndUsesNewCompatibilityMarker(){
        var game=campaign();val edit=extra(game,"Unit","Warrior","Can move after attacking")
        val r=event("found","", "unit").apply {rewardUnit="Worker";setConditions(RuleConditions(policy="Tradition"))}
        val tweaks=tweak(edit).apply {eventRules[r.id]=r;TileRules.upsert(this,TileRules.oasis())}
        game=reload(apply(game,tweaks));assertEquals(1000017,game.version.number)
        val preset=QuickTweaksCatalog.capture(game,"Catch4 mixed");assertEquals(12,preset.formatVersion);assertEquals(3,preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(game,preset).all {it.problem==null})
        val copy=preset.entries.first {it.eventRule!=null}.copy();copy.eventRule!!.rewardUnit="Warrior"
        assertEquals("Worker",preset.entries.first {it.eventRule!=null}.eventRule!!.rewardUnit)
        val merged=QuickTweaksCatalog.applyEntries(game,preset.entries,false);assertEquals(1,merged.eventRules.size)
        QuickTweaksCatalog.remove(merged,preset.entries.first {it.originalAbility!=null});assertTrue(merged.originalAbilities.isEmpty());assertEquals(1,merged.eventRules.size)
        val old=QuickTweaksPreset().apply {formatVersion=11};assertTrue(QuickTweaksCatalog.preview(game,old).isEmpty())
    }
    @Test fun zatchIsReadOnlyAndDistinguishesMissingContextUnmetScopeAndFutureEvents(){
        var game=campaign();val rule=event("found").apply {policy="Tradition"}
        val bundle=AbilityRule().apply {effects.add("Can move after attacking");conditions.add("in [Forest] tiles")}
        game=apply(game,QuickTweaks().apply {eventRules[rule.id]=rule;abilityRules[bundle.id]=bundle})
        val before=json().toJson(game)
        val entries=QuickTweaksCatalog.entries(game)
        val eventLines=RuleDiagnostics.explain(game,entries.first {it.eventRule!=null},game.getCurrentPlayerCivilization().state)
        assertTrue(eventLines.any {it.status=="WAITING FOR EVENT"});assertTrue(eventLines.any {it.status=="NOT MET"})
        val aiLines=RuleDiagnostics.explain(game,entries.first {it.eventRule!=null},ai(game).state)
        assertTrue(aiLines.any {it.status=="SCOPE NOT MET"})
        val unitLines=RuleDiagnostics.explain(game,entries.first {it.abilityRule!=null},game.getCurrentPlayerCivilization().state)
        assertTrue(unitLines.any {it.status=="NEEDS TILE"});assertTrue(unitLines.any {it.status=="NEEDS CONTEXT"})
        assertEquals(before,json().toJson(game))
        val bad=entries.first {it.eventRule!=null}.copy();bad.eventRule!!.event="Missing"
        assertTrue(RuleDiagnostics.explain(game,bad,game.getCurrentPlayerCivilization().state).any {it.status=="REVIEW"})
    }
    @Test fun zatchChecksLegacyNestedScopesRatherThanCatalogWrapperScope(){
        var game=campaign()
        val tweaks=QuickTweaks().apply {
            waterAccess=com.unciv.quicktweaks.batch4.WaterAccessRule()
            testMode=com.unciv.quicktweaks.testmode.TestModeRule()
            TileRules.upsert(this,com.unciv.quicktweaks.catch1.TerrainPassage.template())
        }
        game=apply(game,tweaks)
        for(entry in QuickTweaksCatalog.entries(game)){
            assertTrue(entry.name,RuleDiagnostics.explain(game,entry,ai(game).state).any {it.status=="SCOPE NOT MET"})
            assertTrue(entry.name,RuleDiagnostics.explain(game,entry,game.getCurrentPlayerCivilization().state).any {it.status=="SCOPE MET"})
        }
    }
    @Test fun bothDownloadedRulesetsSupportNewCategoryAdaptersConditionsAndUnitRewardWithNativeNames(){
        val root=FileHandle("../../..").file().canonicalFile
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")){
            val source=Ruleset().apply {name=folder;load(FileHandle(root).child(folder).child("jsons"))};RulesetCache[folder]=source
            try {
                val params=GameParameters().apply {
                    baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name
                    speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0;players.clear()
                    source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))}
                }
                var game=campaign(params);val human=game.getCurrentPlayerCivilization()
                val unit=game.ruleset.units.values.first {it.isMilitary}
                val building=game.ruleset.buildings.values.first()
                val edits=listOf(extra(game,"Unit",unit.name,"Can move after attacking"),
                    extra(game,"Building",building.name,"[+3 Science]"),extra(game,"Nation",human.civName,"[1] Movement"))
                val reward=game.ruleset.units.values.first {it.isCivilian() && !it.isCityFounder()}
                val rule=event("found","", "unit").apply {rewardUnit=reward.name}
                val originalUnit=source.units.getValue(unit.name).uniques.toList()
                val tweaks=tweak(*edits.toTypedArray()).apply {eventRules[rule.id]=rule}
                game=reload(apply(game,tweaks))
                for(edit in edits)assertNotNull(folder+"/"+edit.kind,OriginalDefinitions.forCiv(game.getCurrentPlayerCivilization(),edit.kind,edit.name))
                val count=game.getCurrentPlayerCivilization().units.getCivUnits().count()
                val trigger=game.getCurrentPlayerCivilization().getTriggeredUniques(UniqueType.TriggerUponFoundingCity).first {it.sourceObjectName==null || it.text==EventRules.text(rule)}
                assertTrue(UniqueTriggerActivation.triggerUnique(trigger,game.getCurrentPlayerCivilization(),game.getCurrentPlayerCivilization().cities.first()))
                assertEquals(count+1,game.getCurrentPlayerCivilization().units.getCivUnits().count())
                assertEquals(originalUnit,source.units.getValue(unit.name).uniques)
                assertTrue(QuickTweaksCatalog.preview(game,QuickTweaksCatalog.capture(game,"Mod Catch4")).all {it.problem==null})
            } finally {RulesetCache.remove(folder)}
        }
    }
}
