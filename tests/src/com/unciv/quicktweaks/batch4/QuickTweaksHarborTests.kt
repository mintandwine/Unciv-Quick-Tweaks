package com.unciv.logic

import com.unciv.logic.city.City
import com.unciv.logic.civilization.transients.CapitalConnectionsFinder
import com.unciv.quicktweaks.batch4.*
import com.unciv.testing.BaseTestRunner
import com.unciv.testing.TestGame
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksHarborTests {
    private lateinit var test: TestGame
    private lateinit var capital: City
    private lateinit var coast: City
    private lateinit var inland: City
    @Before fun setup() {
        test=TestGame(); test.makeHexagonalMap(12,"Grassland")
        // Connected strip of sea; cities at x=0/8 are separated from it by dry land.
        for(x in 2..6) test.setTileTerrain(test.getTile(x,0).position,"Coast")
        val civ=test.addCiv(isPlayer=true)
        capital=test.addCity(civ,test.getTile(0,0)); coast=test.addCity(civ,test.getTile(7,0)); inland=test.addCity(civ,test.getTile(8,3))
        capital.expansion.takeOwnership(test.getTile(2,0)); inland.expansion.takeOwnership(test.getTile(6,0))
        listOf(capital,coast,inland).forEach { it.cityConstructions.addBuilding("Harbor") }
    }
    private fun connected()=CapitalConnectionsFinder(capital.civ).find().keys
    private fun enable() { test.gameInfo.quickTweaks=QuickTweaks().apply { waterAccess=WaterAccessRule().apply { units=false } } }
    @Test fun inlandHarborConnectsToCoastalAndOtherInlandHarborsFromBothEndpoints() {
        assertFalse(capital.isNaval()); assertTrue(coast.isNaval()); assertFalse(inland.isNaval())
        assertFalse(coast in connected()); assertFalse(inland in connected())
        enable(); assertTrue(coast in connected()); assertTrue(inland in connected())
        // Reverse discovery also works when the capital is the ordinary coastal port.
        capital.civ.cities.forEach { it.cityConstructions.removeBuilding("Palace") }
        coast.cityConstructions.addBuilding("Palace")
        assertTrue(capital in CapitalConnectionsFinder(capital.civ).find()); assertTrue(inland in connected())
    }
    @Test fun endpointIsStableUnderUnitOccupancyAndUsesSameDefaultBirthOrder() {
        enable(); test.gameInfo.quickTweaks!!.waterAccess!!.units=true
        val endpoint=WaterAccess.harborTile(capital)
        assertEquals(WaterAccess.birthTile(capital,test.ruleset.units.getValue("Trireme")),endpoint)
        capital.civ.units.placeUnitNearTile(endpoint.position,"Trireme")!!
        assertEquals(endpoint,WaterAccess.harborTile(capital)); assertTrue(inland in connected())
        assertEquals(coast.getCenterTile(),WaterAccess.harborTile(coast))
    }
    @Test fun realDisconnectedWaterMissingHarborAndResetDoNotCreateConnections() {
        enable(); test.setTileTerrain(test.getTile(4,0).position,"Grassland")
        assertFalse(coast in connected()); assertFalse(inland in connected())
        test.setTileTerrain(test.getTile(4,0).position,"Coast")
        inland.cityConstructions.removeBuilding("Harbor"); assertFalse(inland in connected()); assertTrue(coast in connected())
        test.gameInfo.quickTweaks!!.waterAccess!!.buildings=false
        assertFalse(coast in connected())
        test.gameInfo.quickTweaks!!.waterAccess=null
        assertEquals(capital.getCenterTile(),WaterAccess.harborTile(capital)); assertFalse(coast in connected())
    }
}