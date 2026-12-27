package com.unciv.quicktweaks.datch2

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.*
import com.unciv.models.ruleset.*
import com.unciv.models.stats.Stat
import com.unciv.quicktweaks.datch1.navalslot.NavalSlotRule
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class DeploymentTests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files);RulesetCache.loadRulesets(noMods=true)
    }
    private fun city(g:GameInfo)=g.getCurrentPlayerCivilization().cities.first()
    private fun base(g:GameInfo)=g.ruleset.units.getValue("Warrior")
    @Test fun fourOrdersAreStableAndProbesHaveNoSideEffects(){
        for(campsFirst in listOf(false,true))for(far in listOf(false,true)){
            val g=DeploymentFixtures.enabled(DeploymentFixtures.create()){this.campsFirst=campsFirst;farthestFirst=far}
            val c=city(g);val rule=g.quickTweaks!!.deployment!!
            val camps=Deployment.camps(c,rule);assertEquals(2,camps.size)
            assertEquals(if(far)"Fort" else "Citadel",camps.first().improvement)
            val before=json().toJson(g);val expected=if(campsFirst)camps.first() else c.getCenterTile()
            repeat(3){assertEquals(expected,Deployment.destination(c,base(g)));assertTrue(c.canPlaceNewUnit(base(g)))}
            assertEquals("Probe must not register units or consume IDs",before,json().toJson(g))
        }
    }
    @Test fun equalDistanceUsesCoordinatesAndBlockedCandidatesAreSkipped(){
        val g=DeploymentFixtures.enabled(DeploymentFixtures.create());val c=city(g);val rule=g.quickTweaks!!.deployment!!
        val tie=c.getCenterTile().getTilesInDistance(2).first {it.aerialDistanceTo(c.getCenterTile())==2 && it.getOwner()==null}
        c.expansion.takeOwnership(tie);tie.setImprovementBasic("Fort")
        val camps=Deployment.camps(c,rule)
        val near=camps.filter {it.aerialDistanceTo(c.getCenterTile())==2}
        assertEquals(near.sortedWith(compareBy({it.position.x},{it.position.y})),near)
        val first=Deployment.destination(c,base(g))!!
        c.civ.units.placeUnitNearTile(first.position,base(g))!!
        assertEquals(camps[1],Deployment.destination(c,base(g)))
        camps[1].improvementIsPillaged=true
        assertEquals(camps[2],Deployment.destination(c,base(g)))
    }
    @Test fun productionAndPurchaseUseCampsEvenWithCityOccupied(){
        val g=DeploymentFixtures.enabled(DeploymentFixtures.create());val c=city(g);val unit=base(g)
        c.civ.units.placeUnitNearTile(c.location,unit)!!
        val camps=Deployment.camps(c,g.quickTweaks!!.deployment!!)
        assertTrue(c.canPlaceNewUnit(unit));assertTrue(c.cityConstructions.completeConstruction(unit))
        assertEquals(unit.name,camps[0].militaryUnit!!.name)
        c.civ.addGold(20000);val gold=c.civ.gold;val cost=unit.getStatBuyCost(c,Stat.Gold)!!
        assertTrue(c.cityConstructions.isConstructionPurchaseAllowed(unit,Stat.Gold,cost))
        assertTrue(c.cityConstructions.purchaseConstruction(unit,-1,false))
        assertEquals(gold-cost,c.civ.gold);assertNotNull(camps[1].militaryUnit)
        assertEquals(0f,camps[1].militaryUnit!!.currentMovement,0f)
        assertFalse(c.canPlaceNewUnit(unit))
    }
    @Test fun cityBonusesAndTestModePurchaseMovementStayNative(){
        var g=DeploymentFixtures.enabled(DeploymentFixtures.create());var c=city(g)
        c.cityConstructions.addBuilding("Barracks");c.cityConstructions.addBuilding("Alhambra")
        val unit=base(g).construct(c.cityConstructions,null)!!
        assertEquals("Citadel",unit.currentTile.improvement)
        assertTrue(unit.promotions.XP>=15);assertTrue("Drill I" in unit.promotions.promotions)
        g=DeploymentFixtures.apply(g,g.quickTweaks!!.copy().apply {
            testMode=com.unciv.quicktweaks.testmode.TestModeRule()
        })
        c=city(g);val purchased=base(g).construct(c.cityConstructions,Stat.Gold)!!
        assertTrue(purchased.currentMovement>0);assertEquals("Fort",purchased.currentTile.improvement)
        assertTrue("Drill I" in purchased.promotions.promotions)
    }
    @Test fun freeUnitsCiviliansAndDisabledRuleKeepNativePlacement(){
        var g=DeploymentFixtures.enabled(DeploymentFixtures.create());var c=city(g)
        val free=c.civ.units.addUnit(base(g),c)!!
        assertEquals(c.getCenterTile(),free.currentTile)
        val worker=g.ruleset.units.getValue("Worker").construct(c.cityConstructions,null)!!
        assertEquals(c.getCenterTile(),worker.currentTile)
        free.destroy()
        g=DeploymentFixtures.apply(g,g.quickTweaks!!.copy().apply {deployment=null});c=city(g)
        assertEquals(c.getCenterTile(),base(g).construct(c.cityConstructions,null)!!.currentTile)
    }
    @Test fun scopeAndCityTerritoryPreventBorrowingOtherCitiesCamps(){
        var g=DeploymentFixtures.enabled(DeploymentFixtures.create())
        var other=g.civilizations.first {it.isMajorCiv() && !it.isHuman()}.cities.first()
        assertNull(Deployment.destination(other,base(g)))
        g=DeploymentFixtures.apply(g,g.quickTweaks!!.copy().apply {deployment!!.scope="all"})
        other=g.civilizations.first {it.isMajorCiv() && !it.isHuman()}.cities.first()
        assertEquals("Citadel",Deployment.destination(other,base(g))!!.improvement)
        val c=city(g);val oldCamp=Deployment.camps(c,g.quickTweaks!!.deployment!!).first()
        other.expansion.takeOwnership(oldCamp)
        assertFalse(oldCamp in Deployment.camps(c,g.quickTweaks!!.deployment!!))
    }
    @Test fun noLegalDestinationDoesNotChargePurchaseOrLoseUnits(){
        val g=DeploymentFixtures.enabled(DeploymentFixtures.create());val c=city(g);val unit=base(g)
        val camps=Deployment.camps(c,g.quickTweaks!!.deployment!!)
        for(t in listOf(c.getCenterTile())+camps)c.civ.units.placeUnitNearTile(t.position,unit)!!
        for(t in g.tileMap.values)if(!t.isCityCenter() && t !in camps){t.baseTerrain="Coast";t.setTerrainTransients()}
        c.civ.addGold(20000);val gold=c.civ.gold;val ids=c.civ.units.getCivUnits().map {it.id}.toSet()
        assertNull(Deployment.destination(c,unit));assertFalse(c.canPlaceNewUnit(unit))
        assertFalse(c.cityConstructions.purchaseConstruction(unit,-1,false))
        assertEquals(gold,c.civ.gold);assertEquals(ids,c.civ.units.getCivUnits().map {it.id}.toSet())
    }
    @Test fun ownedWaterAndNavalSlotUseTheSameNativeLegality(){
        var g=DeploymentFixtures.create();val c0=city(g)
        val water=c0.getCenterTile().getTilesInDistance(2).first {it.aerialDistanceTo(c0.getCenterTile())==2 && it.getOwner()==null}
        c0.expansion.takeOwnership(water)
        water.baseTerrain="Coast";water.setTerrainTransients();water.setTileResource("Fish");water.setImprovementBasic("Fishing Boats")
        g=DeploymentFixtures.apply(g,QuickTweaks().apply {
            deployment=DeploymentRule().apply {improvements=arrayListOf("Fishing Boats");unitTarget="@waterMilitary"}
            navalSlot=NavalSlotRule().apply {area="cityWater"}
            waterAccess=com.unciv.quicktweaks.batch4.WaterAccessRule()
        })
        val c=city(g);c.civ.tech.addTechnology("Optics",false)
        val target=g.tileMap[water.position]
        val land=c.civ.units.placeUnitNearTile(target.position,g.ruleset.units.getValue("Warrior"))!!
        assertEquals(target,land.currentTile)
        val ship=g.ruleset.units.getValue("Trireme").construct(c.cityConstructions,null)!!
        assertEquals(target,ship.currentTile);assertSame(land,target.militaryUnit);assertSame(ship,target.extraNavalUnit)
        DeploymentFixtures.reload(g)
    }
    @Test fun presetCopyReviewSaveAndResetPreservePreviousEdits(){
        var g=DeploymentFixtures.enabled(DeploymentFixtures.demo())
        val preset=QuickTweaksCatalog.capture(g,"Deployment mixed")
        assertEquals(17,preset.formatVersion);assertEquals(2,preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(g,preset).all {it.problem==null})
        val entry=preset.entries.first {it.deployment!=null};val copy=entry.copy()
        copy.deployment!!.improvements.clear();assertTrue(entry.deployment!!.improvements.isNotEmpty())
        g=DeploymentFixtures.apply(g,QuickTweaksCatalog.applyEntries(g,preset.entries,false))
        assertEquals(1000022,DeploymentFixtures.reload(g).version.number)
        val made=base(g).construct(city(g).cityConstructions,null)!!;val position=made.currentTile.position;val id=made.id
        val t=g.quickTweaks!!.copy();QuickTweaksCatalog.remove(t,entry);g=DeploymentFixtures.apply(g,t)
        assertNull(g.quickTweaks!!.deployment);assertNotNull(g.quickTweaks!!.units["Warrior"])
        assertEquals(position,g.getCurrentPlayerCivilization().units.getCivUnits().first {it.id==id}.currentTile.position)
        assertTrue(DeploymentFixtures.reload(g).version.number<1000022)
        val bad=entry.copy();bad.deployment!!.improvements=arrayListOf("Missing Improvement")
        assertNotNull(QuickTweaksCatalog.validationError(g,QuickTweaksCatalog.baseline(g),bad))
    }
    @Test fun downloadedRulesetsSupportTheirOwnCampAndMilitaryUnitDefinitions(){
        val root=FileHandle(System.getProperty("quickTweaks.projectRoot"))
        for(folder in listOf("DeCiv-Redux-7.4","Fantasia-3.2")){
            val source=Ruleset().apply {name=folder;load(root.child(folder).child("jsons"))};RulesetCache[folder]=source
            try{
                val p=GameParameters().apply {
                    baseRuleset=folder;startingEra=source.eras.values.minBy {it.eraNumber}.name
                    speed=source.speeds.keys.first();difficulty=source.difficulties.keys.first();numberOfCityStates=0
                    players.clear();source.nations.values.filter {it.isMajorCiv}.take(2).forEachIndexed {i,n->
                        players.add(Player(n.name,if(i==0)PlayerType.Human else PlayerType.AI))
                    }
                }
                val g=DeploymentFixtures.enabled(DeploymentFixtures.create(p))
                val c=city(g);val chosen=g.ruleset.units.values.filter {it.isMilitary && it.isLandUnit && it.movement>0}.minBy {it.strength}
                val original=source.units.getValue(chosen.name).uniques.toList()
                val tweak=g.quickTweaks!!.copy()
                com.unciv.quicktweaks.city.CitySettings.setOrder(tweak,c,com.unciv.quicktweaks.city.CityDeploymentOrder().apply {
                    preferredTile = c.getTiles().first { it.improvement == "Fort" }.position
                })
                val local=DeploymentFixtures.apply(g,tweak)
                val localCity=local.getCurrentPlayerCivilization().cities.first()
                val localUnit=local.ruleset.units.getValue(chosen.name)
                val localMade=localUnit.construct(localCity.cityConstructions,null)!!
                assertEquals(folder,"Fort",localMade.currentTile.improvement)
                val made=chosen.construct(c.cityConstructions,null)!!
                assertEquals(folder,"Citadel",made.currentTile.improvement)
                assertEquals(original,source.units.getValue(chosen.name).uniques)
                assertTrue(QuickTweaksCatalog.preview(g,QuickTweaksCatalog.capture(g,"Mod deployment")).all {it.problem==null})
                DeploymentFixtures.reload(g)
            }finally{RulesetCache.remove(folder)}
        }
    }
}