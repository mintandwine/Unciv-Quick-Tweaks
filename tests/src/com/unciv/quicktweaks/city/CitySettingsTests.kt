package com.unciv.quicktweaks.city

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.*
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.stats.Stat
import com.unciv.quicktweaks.datch2.*
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class CitySettingsTests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files)
        RulesetCache.clear();RulesetCache.loadRulesets(noMods=true)
    }
    private fun cities(g:GameInfo)=g.getCurrentPlayerCivilization().cities.toList()
    private fun order(g:GameInfo,id:String,priority:Boolean?=null,far:Boolean?=null):GameInfo {
        val t=g.quickTweaks!!.copy()
        CitySettings.setOrder(t,CitySettings.find(g,id)!!,CityDeploymentOrder().apply {
            campsFirst=priority;farthestFirst=far
        })
        return DeploymentFixtures.apply(g,t)
    }
    @Test fun independentFieldsAndCitiesInheritChangingGeneralDefaults(){
        var g=DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val ids=cities(g).map {it.id}
        g=order(g,ids[0],far=true);g=order(g,ids[1],priority=false)
        assertEquals("Fort",Deployment.destination(cities(g)[0],g.ruleset.units.getValue("Warrior"))!!.improvement)
        assertEquals(cities(g)[1].getCenterTile(),Deployment.destination(cities(g)[1],g.ruleset.units.getValue("Warrior")))
        g=DeploymentFixtures.apply(g,g.quickTweaks!!.copy().apply {
            deployment!!.campsFirst=false;deployment!!.farthestFirst=true
        })
        assertFalse(Deployment.effective(cities(g)[0])!!.campsFirst)
        assertTrue(Deployment.effective(cities(g)[1])!!.farthestFirst)
        assertEquals(1,g.quickTweaks!!.units.size)
    }
    @Test fun actualPurchasesUseLocalOrderAndTurningOffKeepsOverridesAndExistingUnits(){
        var g=DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val id=cities(g)[0].id
        g=order(g,id,far=true)
        val made=g.ruleset.units.getValue("Warrior").construct(cities(g)[0].cityConstructions,Stat.Gold)!!
        assertEquals("Fort",made.currentTile.improvement)
        val unitId=made.id;val position=made.currentTile.position.cpy()
        g=DeploymentFixtures.apply(g,g.quickTweaks!!.copy().apply {deployment=null})
        assertNull(Deployment.effective(cities(g)[0]));assertNotNull(CitySettings.record(cities(g)[0]))
        assertEquals(1000023,DeploymentFixtures.reload(g).version.number)
        assertEquals(position,cities(g)[0].civ.units.getCivUnits().first {it.id==unitId}.currentTile.position)
        assertEquals(cities(g)[1].getCenterTile(),g.ruleset.units.getValue("Warrior").construct(cities(g)[1].cityConstructions,null)!!.currentTile)
        g=DeploymentFixtures.enabled(g)
        assertTrue(Deployment.effective(cities(g)[0])!!.farthestFirst)
    }
    @Test fun scopeStillGatesCityOverrideAndNativeOwnershipChangeDeactivatesIt(){
        var g=DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val ai=g.civilizations.first {it.isMajorCiv() && !it.isHuman()}.cities.first()
        g=order(g,ai.id,far=true)
        var city=CitySettings.find(g,ai.id)!!
        assertNull(Deployment.effective(city))
        g=DeploymentFixtures.apply(g,g.quickTweaks!!.copy().apply {deployment!!.scope="all"})
        city=CitySettings.find(g,ai.id)!!
        assertTrue(Deployment.effective(city)!!.farthestFirst)
        city.moveToCiv(g.getCurrentPlayerCivilization())
        assertNull(CitySettings.record(city))
        assertFalse(Deployment.effective(city)!!.farthestFirst)
        assertNotNull(CitySettings.presetProblem(g,g.quickTweaks!!.citySettings.getValue(city.id)))
        DeploymentFixtures.reload(g)
    }
    @Test fun renameUsesStableIdAndRemovedCityRecordIsInactiveButResettable(){
        var g=DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val id=cities(g)[0].id;g=order(g,id,far=true)
        val city=cities(g)[0];city.name="Renamed test City"
        assertTrue(Deployment.effective(city)!!.farthestFirst)
        val entry=QuickTweaksCatalog.entries(g).first {it.citySetting?.cityId==id}
        assertEquals(city.name,entry.name)
        val missing=entry.copy().apply {citySetting!!.cityId="missing-city"}
        val t=g.quickTweaks!!.copy();t.citySettings["missing-city"]=missing.citySetting!!
        g=DeploymentFixtures.apply(g,t)
        assertTrue(g.quickTweaks!!.citySettings.containsKey("missing-city"))
        assertNotNull(QuickTweaksCatalog.validationError(g,QuickTweaksCatalog.baseline(g),missing))
        QuickTweaksCatalog.remove(t,missing);assertFalse(t.citySettings.containsKey("missing-city"))
    }
    @Test fun mixedPresetCopiesAndResetsIntegrateWithoutRebindingOtherCampaigns(){
        var g=DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val id=cities(g)[0].id;g=order(g,id,far=true)
        val preset=QuickTweaksCatalog.capture(g,"City mixed")
        assertEquals(18,preset.formatVersion);assertEquals(3,preset.entries.size)
        assertTrue(QuickTweaksCatalog.preview(g,preset).all {it.problem==null})
        val entry=preset.entries.first {it.citySetting!=null}
        val copy=entry.copy();copy.citySetting!!.deploymentOrder!!.farthestFirst=false
        assertTrue(entry.citySetting!!.deploymentOrder!!.farthestFirst!!)
        val t=QuickTweaksCatalog.applyEntries(g,preset.entries,false)
        assertEquals(1,t.citySettings.size)
        QuickTweaksCatalog.remove(t,entry);assertTrue(t.citySettings.isEmpty());assertNotNull(t.deployment)
        val foreign=DeploymentFixtures.create()
        val preview=QuickTweaksCatalog.preview(foreign,preset)
        assertNotNull(preview.first {it.entry.citySetting!=null}.problem)
        assertTrue(preview.filter {it.entry.citySetting==null}.all {it.problem==null})
        g=order(g,id)
        assertTrue(g.quickTweaks!!.citySettings.isEmpty())
        assertEquals(1000022,DeploymentFixtures.reload(g).version.number)
        g=DeploymentFixtures.apply(g,QuickTweaks());assertFalse(g.quickTweaks?.hasChanges()==true)
    }
    @Test fun preferredTileIsTriedFirstAndFallsBackWhenUnavailable() {
        val baseline = DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val first = cities(baseline).first()
        val fortPosition = first.getTiles().first { it.improvement == "Fort" }.position
        val tweaks = baseline.quickTweaks!!.copy()
        CitySettings.setOrder(tweaks, first, CityDeploymentOrder().apply {
            campsFirst = false
            preferredTile = fortPosition
        })
        val game = DeploymentFixtures.apply(baseline, tweaks)
        val city = cities(game).first()
        val fort = game.tileMap[fortPosition]
        val warrior = game.ruleset.units.getValue("Warrior")
        assertTrue(city.cityConstructions.purchaseConstruction("Warrior", -1, false))
        val placed = fort.militaryUnit!!
        assertEquals("Warrior", placed.name)
        assertEquals(city.getCenterTile(), Deployment.destination(city, warrior))
        placed.destroy()

        fort.improvementIsPillaged = true
        assertEquals(city.getCenterTile(), Deployment.destination(city, warrior))
        fort.improvementIsPillaged = false
        assertEquals(fort, Deployment.destination(city, warrior))

        val otherCity = cities(game)[1]
        otherCity.expansion.takeOwnership(fort)
        assertEquals(city.getCenterTile(), Deployment.destination(city, warrior))
        assertEquals("Citadel", Deployment.destination(otherCity, warrior)!!.improvement)
    }

    @Test fun preferredOnlySettingSurvivesColdLoadAndMixedPreset() {
        val baseline = DeploymentFixtures.enabled(CitySettingsFixtures.create())
        val city = cities(baseline).first()
        val position = city.getTiles().first { it.improvement == "Fort" }.position
        val tweaks = baseline.quickTweaks!!.copy()
        CitySettings.setOrder(tweaks, city, CityDeploymentOrder().apply { preferredTile = position })
        val game = DeploymentFixtures.apply(baseline, tweaks)
        val text = UncivFiles.gameInfoToString(game)
        RulesetCache.clear()
        RulesetCache.loadRulesets(noMods = true)
        val loaded = UncivFiles.gameInfoFromString(text)
        assertEquals(1000024, loaded.version.number)
        assertEquals(position, Deployment.destination(cities(loaded).first(), loaded.ruleset.units.getValue("Warrior"))!!.position)

        val preset = QuickTweaksCatalog.capture(loaded, "City preferred tile")
        assertEquals(19, preset.formatVersion)
        assertEquals(3, preset.entries.size)
        val cityEntry = preset.entries.single { it.citySetting != null }
        assertNull(QuickTweaksCatalog.preview(baseline, preset).first { it.entry.key() == cityEntry.key() }.problem)
        val applied = QuickTweaksCatalog.applyEntries(baseline, preset.entries, false)
        assertEquals(position, applied.citySettings.getValue(city.id).deploymentOrder!!.preferredTile)

        val disabled = DeploymentFixtures.apply(loaded, applied.copy().apply { deployment = null })
        assertNull(Deployment.destination(cities(disabled).first(), disabled.ruleset.units.getValue("Warrior")))
        assertEquals(position, CitySettings.record(cities(disabled).first())!!.deploymentOrder!!.preferredTile)
        CitySettings.setOrder(applied, cities(loaded).first(), CityDeploymentOrder())
        assertTrue(applied.citySettings.isEmpty())
        assertEquals(1000022, DeploymentFixtures.reload(DeploymentFixtures.apply(loaded, applied)).version.number)
    }

    @Test fun storedInactiveAndActiveOrdersLoadWithFreshRulesetDefinitions(){
        for(enabled in listOf(false,true)){
            var g=CitySettingsFixtures.create()
            if(enabled)g=DeploymentFixtures.enabled(g)
            g=order(g,cities(g)[0].id,far=true)
            val text=UncivFiles.gameInfoToString(g)
            RulesetCache.clear();RulesetCache.loadRulesets(noMods=true)
            val loaded=UncivFiles.gameInfoFromString(text)
            assertEquals(1000023,loaded.version.number)
            assertTrue(CitySettings.record(cities(loaded)[0])!!.deploymentOrder!!.farthestFirst!!)
            if(enabled)assertEquals("Fort",Deployment.destination(cities(loaded)[0],loaded.ruleset.units.getValue("Warrior"))!!.improvement)
            else assertNull(Deployment.effective(cities(loaded)[0]))
        }
    }
}