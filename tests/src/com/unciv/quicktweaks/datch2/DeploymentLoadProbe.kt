package com.unciv.quicktweaks.datch2

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Files
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.*
import com.unciv.logic.files.UncivFiles
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.stats.Stat
import kotlin.system.exitProcess

/** New JVM, raw save first: intentionally never creates a game or warms cached unit definitions. */
object DeploymentLoadProbe {
    @JvmStatic fun main(args:Array<String>){
        val source=FileHandle(args[0]);val output=FileHandle(args[1]).apply {mkdirs()}
        try{
            Gdx.files=Lwjgl3Files()
            val app=UncivGame();UncivGame.Current=app
            app.settings=GameSettings().apply {
                showTutorials=false;musicVolume=0f;soundEffectsVolume=0f;citySoundsVolume=0f;voicesVolume=0f
            }
            app.files=UncivFiles(Gdx.files,output.child("data").path())
            RulesetCache.loadRulesets(noMods=true)
            var game=UncivFiles.gameInfoFromString(source.readString())
            val demo=source.name()=="Datch2 deployment demo"
            if(!demo)game=QuickTweaksRules.candidate(json().toJson(game),
                game.quickTweaks!!.copy().apply {deployment=DeploymentRule()})
            game=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
            app.gameInfo=game
            check(game.quickTweaks?.deployment!=null && game.version.number==1000022)
            val civ=game.getCurrentPlayerCivilization()
            val report=StringBuilder("PASS: fresh JVM loaded "+source.name()+"; deployment enabled and reloaded.\n")
            if(demo){
                val city=civ.cities.first();val unit=game.ruleset.units.getValue("Warrior")
                for(expected in listOf("Citadel","Fort","City center")){
                    val target=Deployment.destination(city,unit)!!
                    check((target.improvement ?: if(target.isCityCenter())"City center" else "")==expected)
                    val ids=civ.units.getCivUnits().map {it.id}.toSet()
                    val price=unit.getStatBuyCost(city,Stat.Gold)!!
                    check(city.cityConstructions.isConstructionPurchaseAllowed(unit,Stat.Gold,price))
                    check(city.cityConstructions.purchaseConstruction(unit,-1,false))
                    val made=civ.units.getCivUnits().single {it.id !in ids}
                    check(made.currentTile==target)
                    report.append("Purchased Warrior -> "+expected+"\n")
                }
            }else{
                val jaguar=game.ruleset.units.getValue("Jaguar")
                val rule=game.quickTweaks!!.deployment!!
                for(city in civ.cities){
                    val camps=Deployment.camps(city,rule)
                    report.append(city.name+": "+camps.size+" Citadel(s); next="+
                        Deployment.destination(city,jaguar)?.let {it.improvement ?: "City center"}+"\n")
                }
                var city=civ.cities.firstOrNull {c->
                    Deployment.destination(c,jaguar)?.let {!it.isCityCenter()}==true
                }
                if(city==null){
                    // Free a friendly occupied camp only in this in-memory test copy, retaining unit IDs.
                    val campCity=civ.cities.first {Deployment.camps(it,rule).isNotEmpty()}
                    for(tile in Deployment.camps(campCity,rule)){
                        val unit=tile.militaryUnit ?: continue
                        if(unit.civ!=civ)continue
                        val exit=tile.getTilesInDistance(3).firstOrNull {it!=tile && unit.movement.canMoveTo(it)} ?: continue
                        unit.currentMovement=100f;unit.movement.moveToTile(exit)
                    }
                    city=campCity
                }
                val target=Deployment.destination(city,jaguar)!!
                check(!target.isCityCenter()) {"No legal free camp in the test copy"}
                val ids=civ.units.getCivUnits().map {it.id}.toSet()
                val price=jaguar.getStatBuyCost(city,Stat.Gold)!!
                check(city.cityConstructions.isConstructionPurchaseAllowed(jaguar,Stat.Gold,price))
                check(city.cityConstructions.purchaseConstruction(jaguar,-1,false))
                val made=civ.units.getCivUnits().single {it.id !in ids}
                check(made.name=="Jaguar" && made.currentTile==target)
                report.append("Purchased Jaguar in "+city.name+" -> "+target.improvement+" "+target.position+"\n")
            }
            UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game))
            output.child("result.txt").writeString(report.toString()+"Final reload PASS. No player file written.",false)
            exitProcess(0)
        }catch(ex:Throwable){
            output.child("result.txt").writeString(ex.stackTraceToString(),false);exitProcess(1)
        }
    }
}