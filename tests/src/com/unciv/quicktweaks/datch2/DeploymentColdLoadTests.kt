package com.unciv.quicktweaks.datch2

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.logic.*
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.unit.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.unciv.testing.BaseTestRunner

@RunWith(BaseTestRunner::class)
class DeploymentColdLoadTests {
    @Before fun setup(){
        UncivGame.Current=UncivGame();UncivGame.Current.settings=GameSettings()
        UncivGame.Current.files=UncivFiles(Gdx.files)
        RulesetCache.clear();RulesetCache.loadRulesets(noMods=true)
    }
    private fun file(name:String) = FileHandle(System.getProperty("quickTweaks.projectRoot")).child("fixtures/"+name).also { org.junit.Assume.assumeTrue("Optional local save fixture", it.exists()) }
    @Test fun targetValidationWorksBeforeBaseUnitRulesetIsInitialized(){
        val definitions=Ruleset()
        for((name,domain) in listOf("Ground" to "Land","Boat" to "Water","Plane" to "Air")){
            definitions.unitTypes[name]=UnitType(name,domain)
            definitions.units[name]=BaseUnit().apply {this.name=name;unitType=name;strength=5}
        }
        val targets=Deployment.targets(definitions)
        assertTrue("@landMilitary" in targets);assertTrue("@waterMilitary" in targets)
        assertTrue("unit:Ground" in targets);assertTrue("unit:Boat" in targets);assertFalse("unit:Plane" in targets)
        assertTrue(Deployment.matches("@landMilitary",definitions.units.getValue("Ground"),definitions))
        assertFalse(Deployment.matches("@waterMilitary",definitions.units.getValue("Ground"),definitions))
    }
    @Test fun deliveredDemoLoadsWithoutStartingAnotherGameFirst(){
        val g=UncivFiles.gameInfoFromString(file("Datch2 deployment demo").readString())
        assertNotNull(g.quickTweaks!!.deployment);assertEquals(1000022,g.version.number)
        val city=g.getCurrentPlayerCivilization().cities.first()
        assertEquals("Citadel",Deployment.destination(city,g.ruleset.units.getValue("Warrior"))!!.improvement)
    }
    @Test fun aztecSaveCanEnableAndReloadDeploymentFromAColdCache(){
        val original=UncivFiles.gameInfoFromString(file("Aztecs fixture").readString())
        val enabled=DeploymentFixtures.apply(original,original.quickTweaks!!.copy().apply {deployment=DeploymentRule()})
        val reloaded=DeploymentFixtures.reload(enabled)
        assertNotNull(reloaded.quickTweaks!!.deployment)
        assertEquals(1000022,reloaded.version.number)
        assertEquals(original.civilizations.sumOf {it.units.getCivUnits().count()},
            reloaded.civilizations.sumOf {it.units.getCivUnits().count()})
    }
}