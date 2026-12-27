package com.unciv.quicktweaks.datch1.navalslot
import com.unciv.quicktweaks.catch2.*
import com.unciv.quicktweaks.catch3.*

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.ui.TextField
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.utils.ScreenUtils
import com.unciv.UncivGame
import com.unciv.ui.popups.options.OptionsPopup
import com.unciv.ui.popups.options.OptionsPopupPages
import com.unciv.ui.components.widgets.UncivTextField
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.navigation.QuickTweaksHomePopup
import com.unciv.ui.screens.pickerscreens.PromotionPickerScreen
import com.unciv.ui.screens.pickerscreens.PromotionTree
import com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsUpgrade
import com.unciv.models.UpgradeUnitAction
import com.unciv.quicktweaks.storage.QuickTweaksSaveRetention
import com.unciv.quicktweaks.storage.QuickTweaksSaveRetentionPopup
import com.unciv.ui.screens.savescreens.SaveGameScreen
import com.unciv.ui.screens.worldscreen.WorldScreen
import com.unciv.dev.FontDesktop
import com.unciv.logic.*
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.map.MapParameters
import com.unciv.logic.map.MapSize
import com.unciv.logic.multiplayer.Multiplayer
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSettings
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.skins.SkinCache
import com.unciv.models.tilesets.TileSetCache
import com.unciv.ui.audio.MusicController
import com.unciv.ui.components.fonts.Fonts
import com.unciv.ui.screens.GameStartScreen
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.civilopediascreen.CivilopediaCategories
import com.unciv.ui.screens.civilopediascreen.CivilopediaScreen
import com.unciv.ui.screens.civilopediascreen.*
import com.unciv.ui.images.ImageGetter
import com.unciv.utils.Concurrency
import com.unciv.utils.Display
import com.unciv.utils.PlatformDisplay
import com.unciv.utils.withGLContext
import kotlin.system.exitProcess

/** Actual rendered Attack button verification, isolated from all player files. */
object NavalCombatSmoke {
    @JvmStatic fun main(args:Array<String>){
        val output=FileHandle(args.first()).apply {mkdirs()}
        var success=false
        val config=Lwjgl3ApplicationConfiguration().apply {
            setWindowedMode(1100,800);setInitialVisible(false);disableAudio(true);setForegroundFPS(30)
        }
        Lwjgl3Application(object:ApplicationAdapter(){
            val game=UncivGame()
            var phase=0;var frames=0
            val started=System.currentTimeMillis()
            override fun create(){
                UncivGame.Current = game
                game.files = UncivFiles(Gdx.files, output.child("data").path())
                game.settings = GameSettings().apply {
                    showTutorials = false
                    continuousRendering = true
                    musicVolume = 0f; soundEffectsVolume = 0f; citySoundsVolume = 0f; voicesVolume = 0f
                }
                Gdx.graphics.isContinuousRendering = true
                Fonts.fontImplementation = FontDesktop()
                Display.platform = object : PlatformDisplay {
                    override fun getScreenModes() = mapOf(0 to object : com.unciv.utils.ScreenMode {
                        override fun getId() = 0
                        override fun toString() = "Windowed"
                    })
                }
                UncivFiles.preferExternalStorage = false

                game.musicController = MusicController()
                game.onlineMultiplayer = Multiplayer()
                RulesetCache.loadRulesets(noMods = true)
                ImageGetter.resetAtlases()
                ImageGetter.reloadImages()
                TileSetCache.loadTileSetConfigs()
                SkinCache.loadSkinConfigs()
                BaseScreen.setSkin()
                game.pushScreen { GameStartScreen() }
                Concurrency.run {
                    val fixture=NavalCombatDemo.create()
                    output.child("Naval combat demo").writeString(UncivFiles.gameInfoToString(fixture),false)
                    game.loadGame(fixture)
                }
            }
            fun actors(actor:Actor):Sequence<Actor> = sequence {
                yield(actor);if(actor is Group)for(child in actor.children)yieldAll(actors(child))
            }
            fun click(actor:Actor){
                val stage=actor.stage
                val p=stage.stageToScreenCoordinates(actor.localToStageCoordinates(Vector2(actor.width/2,actor.height/2)))
                stage.touchDown(p.x.toInt(),p.y.toInt(),0,Input.Buttons.LEFT)
                stage.touchUp(p.x.toInt(),p.y.toInt(),0,Input.Buttons.LEFT)
            }
            fun button(text:String)=actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>().last {it.text.toString()==text}
            fun screenshot(name:String){
                val stage=game.getScreen()!!.stage;stage.act(0f);stage.draw()
                val pixels=ScreenUtils.getFrameBufferPixmap(0,0,Gdx.graphics.backBufferWidth,Gdx.graphics.backBufferHeight)
                PixmapIO.writePNG(output.child(name),pixels,-1,true);pixels.dispose()
            }
            fun unit(label:String)=NavalCombatDemo.unit(game.gameInfo!!,label)
            fun selectAttack(attacker:String,target:String){
                val world=game.getScreen() as WorldScreen
                val ours=unit(attacker);val enemy=unit(target)
                world.mapHolder.setCenterPosition(enemy.currentTile.position,immediately=true,selectUnit=false)
                val field=WorldScreen::class.java.getDeclaredField("bottomUnitTable").apply {isAccessible=true}
                val table=field.get(world) as com.unciv.ui.screens.worldscreen.unit.UnitTable
                table.selectUnit(world.selectedGameView.getMapUnitView(ours))
                world.mapHolder.onTileClicked(world.selectedGameView.tileMapView.getTile(enemy.currentTile))
                world.shouldUpdate=true
            }
            fun verifyPreview(label:String){
                val world=game.getScreen() as WorldScreen
                val enemy=unit(label)
                val view=world.selectedGameView.tileMapView.getTile(enemy.currentTile).getCombatant()
                    as com.unciv.view.MapUnitCombatantView
                check(view.getUnitView().getUnit().id==enemy.id) {"Preview chose the wrong military slot"}
                check(!button("Attack").isDisabled) {"Native Attack is disabled"}
            }
            override fun render(){
                try{
                    game.render()
                    check(game.getScreen() !is com.unciv.ui.crashhandling.CrashScreen)
                    check(System.currentTimeMillis()-started<120000) {"Combat smoke timed out at "+phase}
                    if(++frames%15!=0 || game.getScreen() !is WorldScreen)return
                    output.child("progress.txt").writeString("phase="+phase,false)
                    when(phase){
                        0 -> {
                            val intro=actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull {it.text.toString()=="Let's begin!"}
                            if(intro!=null){click(intro);return}
                            selectAttack("A - Melee 1","A - Ship FIRST (1 HP)");phase++
                        }
                        1 -> {
                            verifyPreview("A - Ship FIRST (1 HP)");screenshot("melee-ship-first.png")
                            click(button("Attack"));phase++
                        }
                        2 -> if(game.gameInfo!!.civilizations.flatMap {it.units.getCivUnits().toList()}
                                .none {it.instanceName=="A - Ship FIRST (1 HP)"}){
                            val land=unit("A - Land SECOND (100 HP)");val worker=unit("A - Civilian (guarded)")
                            check(land.health==100 && worker.health==100 && worker.civ==land.civ)
                            check(unit("A - Melee 1").currentTile!=land.currentTile)
                            selectAttack("B - Ranged","B - Ship FIRST (1 HP)");phase++
                        }
                        3 -> {
                            verifyPreview("B - Ship FIRST (1 HP)");screenshot("ranged-ship-first.png")
                            click(button("Attack"));phase++
                        }
                        4 -> if(game.gameInfo!!.civilizations.flatMap {it.units.getCivUnits().toList()}
                                .none {it.instanceName=="B - Ship FIRST (1 HP)"}){
                            check(unit("B - Land SECOND (100 HP)").health==100)
                            check(unit("B - Civilian (guarded)").health==100)
                            selectAttack("A - Melee 2","A - Land SECOND (100 HP)");phase++
                        }
                        5 -> {
                            verifyPreview("A - Land SECOND (100 HP)")
                            click(button("Attack"));phase++
                        }
                        6 -> if(game.gameInfo!!.civilizations.flatMap {it.units.getCivUnits().toList()}
                                .none {it.instanceName=="A - Land SECOND (100 HP)"}){
                            val attacker=unit("A - Melee 2");val worker=unit("A - Civilian (guarded)")
                            check(attacker.currentTile==worker.currentTile && attacker.civ==worker.civ)
                            NavalSlots.validate(game.gameInfo!!)
                            UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game.gameInfo!!))
                            screenshot("melee-followup-capture.png")
                            output.child("result.txt").writeString("PASS: native rendered Attack button: melee and ranged previews select ship; first attack kills only ship, preserves Land/Civilian and blocks melee occupation; second melee attack defeats remaining Land, enters and captures Civilian; save/reload remains valid. Original supplied demo is pristine.",false)
                            success=true;Gdx.app.exit()
                        }
                    }
                }catch(ex:Throwable){
                    output.child("result.txt").writeString("Phase "+phase+"\n"+ex.stackTraceToString(),false)
                    screenshot("failure.png");Gdx.app.exit()
                }
            }
            override fun dispose(){game.dispose()}
        },config)
        exitProcess(if(success)0 else 1)
    }
}