package com.unciv.quicktweaks.catch1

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

/** Hidden-window smoke test: real rendering and actual stage input, no desktop automation. */
object QuickTweaksCatch1Smoke {
    @JvmStatic
    fun main(args: Array<String>) {
        val output = FileHandle(args.first()).apply { mkdirs() }
        // This task owns only its isolated fixture directory; clear presets left by a failed run.
        if (output.child("data/presets").exists()) output.child("data/presets").deleteDirectory()
        var success = false
        val config = Lwjgl3ApplicationConfiguration().apply {
            setWindowedMode(1100, 800)
            setInitialVisible(false)
            disableAudio(true)
            setForegroundFPS(30)
        }
        Lwjgl3Application(object : ApplicationAdapter() {
            val game = UncivGame()
            var forestPosition = com.unciv.logic.map.HexCoord()
            var phase = 0
            var frames = 0
            val started = System.currentTimeMillis()

            override fun create() {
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
                game.files.getLocalFile("SaveFiles/Manual Catch1 save").writeString("keep manual", false)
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
                    val params = GameParameters().apply {
                        numberOfCityStates = 0
                        players.clear()
                        players.add(Player("Rome", PlayerType.Human))
                        players.add(Player("Greece"))
                    }
                    val initial = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply {
                        mapSize = MapSize.Tiny; seed = 42L
                    }))
                    initial.tileMap.values.forEach { tile ->
                        tile.baseTerrain = "Grassland"; tile.setTerrainFeatures(emptyList()); tile.naturalWonder = null; tile.setTerrainTransients()
                    }
                    val info = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(initial))
                    val human = info.getCurrentPlayerCivilization()
                    val settler = human.units.getCivUnits().first { it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity) }
                    val city = human.addCity(settler.getTile().position); settler.destroy()
                    check(!city.isNaval())
                    val water = city.getCenterTile().getTilesAtDistance(2).first { it.getUnits().none() }
                    water.baseTerrain = "Coast"; water.setTerrainTransients(); city.expansion.takeOwnership(water)
                    human.tech.addTechnology("Sailing"); human.popupAlerts.clear(); human.addGold(10000)
                    val forest=city.getCenterTile().neighbors.first { it.getUnits().none() }
                    forest.baseTerrain="Mountain";forest.naturalWonder="Old Faithful";forest.tileResource=null
                    forest.setTerrainFeatures(emptyList());forest.setTerrainTransients();city.expansion.takeOwnership(forest)
                    forestPosition=forest.position
                    human.units.placeUnitNearTile(city.getCenterTile().neighbors.first { it!=forest && it.getUnits().none() }.position,"Great General")!!

                    game.loadGame(info)

                }
            }

            fun actors(actor: Actor): Sequence<Actor> = sequence {
                yield(actor)
                if (actor is Group) for (child in actor.children) yieldAll(actors(child))
            }

            fun button(text: String): TextButton = actors(game.getScreen()!!.stage.root)
                .filterIsInstance<TextButton>().last { it.text.toString() == text }

            fun click(actor: Actor) {
                actor.stage.act(0f)
                actor.stage.draw()
                check(!(actor is TextButton && actor.isDisabled)) { "Disabled: $actor" }
                var parent = actor.parent
                // Nested content must also be brought inside every outer viewport before input.
                while (parent != null) {
                    if (parent is ScrollPane) {
                        parent.validate()
                        val pos = actor.localToAscendantCoordinates(parent.widget, Vector2())
                        parent.scrollTo(pos.x, pos.y, actor.width, actor.height, false, true)
                        parent.updateVisualScroll()
                        parent.stage.act(0f);parent.stage.draw()
                    }
                    parent=parent.parent
                }
                val stage = actor.stage
                val position = stage.stageToScreenCoordinates(actor.localToStageCoordinates(Vector2(actor.width / 2, actor.height / 2)))
                stage.touchDown(position.x.toInt(), position.y.toInt(), 0, Input.Buttons.LEFT)
                stage.touchUp(position.x.toInt(), position.y.toInt(), 0, Input.Buttons.LEFT)
            }

            fun screenshot(name: String) {
                game.getScreen()!!.stage.act(0f); game.getScreen()!!.stage.draw()
                val pixels = ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
                PixmapIO.writePNG(output.child(name), pixels, -1, true)
                pixels.dispose()
            }

            fun named(name: String): Actor = actors(game.getScreen()!!.stage.root).last { it.name == name }
            fun editCount() = QuickTweaksCatalog.entries(game.gameInfo!!).size
            fun setName(text: String) { (named("QuickTweaks-PresetName") as TextField).text = text }
            fun store() = QuickTweaksPresetStore(game.files.getLocalFile("presets"))
            fun hasPopup(type: Class<*>): Boolean = actors(game.getScreen()!!.stage.root).any { type.isInstance(it) }
            override fun render() {
                try {
                    game.render()
                    check(game.getScreen() !is com.unciv.ui.crashhandling.CrashScreen) { "Crash screen at phase $phase" }
                    check(System.currentTimeMillis() - started < 240000) { "Timed out at phase $phase" }
                    if (++frames % 30 != 0) return
                    val screen = game.getScreen()
                    output.child("progress.txt").writeString("phase=" + phase + " rules=" + (game.gameInfo?.quickTweaks?.tileRules?.size ?: 0) +
                        " labels=" + actors(screen!!.stage.root).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>().map { it.text.toString() }.toList(), false)
                    if (phase == 3 && frames % 90 == 0) screenshot("after-apply.png")
                    fun openHome() {
                        val world = game.getScreen() as WorldScreen
                        world.stage.keyDown(Input.Keys.TAB); world.stage.keyUp(Input.Keys.TAB)
                        click(button("Quick Tweaks"))
                    }
                    fun ready() = screen is WorldScreen && hasPopup(QuickTweaksHomePopup::class.java)
                    fun port() = game.gameInfo!!.getCurrentPlayerCivilization().cities.first()
                    fun rule() = game.gameInfo!!.quickTweaks?.waterAccess
                    fun waterMenu() = click(named("QuickTweaks-Home-Water"))
                    fun currentRule() = game.gameInfo!!.quickTweaks?.tileRules?.values?.firstOrNull { it.type==TerrainPassage.TYPE }
                    fun rulesMenu()=click(named("QuickTweaks-Home-Rules"))
                    fun newRule() { rulesMenu();click(named("Catch1-Passage")) }
                    fun forest()=game.gameInfo!!.tileMap[forestPosition]
                    when(phase) {
                        0 -> if(screen is WorldScreen) {
                            val intro=actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString()=="Let's begin!" }
                            if(intro!=null){click(intro);return}
                            openHome();newRule();screenshot("passage-editor.png")
                            click(named("QuickTweaks-BackHome"));check(currentRule()==null)
                            newRule();click(named("Batch1-Apply"));phase++
                        }
                        1 -> if(ready() && currentRule()!=null) {
                            check(game.gameInfo!!.version.number==1000013)
                            val general=port().civ.units.getCivUnits().single { it.name=="Great General" }
                            check(general.movement.canMoveTo(forest()));general.movement.moveToTile(forest());check(general.getTile()==forest())
                            general.currentMovement=general.getMaxMovement().toFloat()
                            check(com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,forest()).firstOrNull { it.title.contains("Citadel") }?.action==null)
                            rulesMenu();click(button("New placement rule"))
                            val terrain=named("Batch1-Terrain") as SelectBox<*>;terrain.selectedIndex=terrain.items.toList().indexOf("Natural wonders")
                            click(named("Batch1-Apply"));phase++
                        }
                        2 -> if(ready() && game.gameInfo!!.quickTweaks!!.tileRules.size==2) {
                            val general=port().civ.units.getCivUnits().single { it.name=="Great General" };check(general.getTile()==forest())
                            com.unciv.ui.screens.worldscreen.unit.actions.UnitActionsFromUniques.getImprovementConstructionActionsFromGeneralUnique(general,forest()).single { it.title.contains("Citadel") }.action!!.invoke()
                            check(forest().naturalWonder=="Old Faithful" && forest().improvement=="Citadel")
                            check(port().civ.units.getCivUnits().none { it.name=="Great General" })
                            click(named("QuickTweaks-Home-Edits"));(named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex=5
                            click(named("QuickTweaks-Edit-TileRule/"+currentRule()!!.id))
                            (named("Catch1-Scope") as SelectBox<*>).selectedIndex=1
                            val units=named("Catch1-Units") as SelectBox<*>;units.selectedIndex=units.items.toList().indexOf("Unit: Great General")
                            click(named("Batch1-Apply"));phase++
                        }
                        3 -> if(ready() && currentRule()?.builders=="all" && currentRule()?.unitTarget=="unit:Great General") {
                            check(forest().naturalWonder=="Old Faithful" && forest().improvement=="Citadel")
                            click(named("QuickTweaks-Home-Edits"));click(button("Save as preset"));phase++
                        }
                        4 -> {setName("Catch1 terrain");click(button("Save name"));phase++}
                        5 -> {
                            val preset=store().list().single().preset!!;check(preset.formatVersion==8 && preset.entries.size==2)
                            click(named("QuickTweaks-Reset-TileRule/"+currentRule()!!.id));click(button("Reset entry"));phase++
                        }
                        6 -> if(ready() && currentRule()==null) {
                            check(forest().naturalWonder=="Old Faithful" && forest().improvement=="Citadel")
                            click(named("QuickTweaks-Home-Presets"));click(named("QuickTweaks-Preview-Catch1 terrain"));phase++
                        }
                        7 -> {screenshot("passage-preset.png");click(button("Apply selected"));phase++}
                        8 -> if(ready() && currentRule()?.builders=="all") {
                            check(game.gameInfo!!.quickTweaks!!.tileRules.size==2)
                            rulesMenu();click(named("Batch1-Remove-"+currentRule()!!.id));click(button("Remove rule"));phase++
                        }
                        9 -> if(ready() && currentRule()==null) {newRule();click(named("Batch1-Apply"));phase++}
                        10 -> if(ready() && currentRule()!=null) {
                            click(named("QuickTweaks-Home-Edits"));click(button("Reset all edits"));click(button("Reset all"));phase++
                        }
                        11 -> if(ready() && currentRule()==null) {
                            check(forest().naturalWonder=="Old Faithful" && forest().improvement=="Citadel")
                            val folder=game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual Catch1 save").readString()=="keep manual")
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)")) }<=5)
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)")) }<=5)
                            check(folder.list().none { it.name().endsWith(".tmp") })
                            check(game.files.getLocalFile("presets").list().none { it.name().endsWith(".tmp") })
                            output.child("result.txt").writeString("PASS: Terrain passage defaults and Back discard; real Great General moves onto Old Faithful; separate Placement UI is required; real Citadel construction consumes General and keeps Natural wonder across reload; All edits filter/edit/unit/scope/individual reset; format-8 mixed preset capture/preview/apply without duplicates; Tile rules Remove and Reset all; completed Citadel/wonder retained; eight transactions preserve manual save, automatic edit/recovery limits and no temporary remnants.",false)
                            success=true;Gdx.app.exit()
                        }
                    }
                } catch (ex: Throwable) {
                    output.child("result.txt").writeString("Phase $phase\n${ex.stackTraceToString()}", false)
                    screenshot("failure.png"); Gdx.app.exit()
                }
            }
            override fun dispose() { game.dispose() }
        }, config)
        exitProcess(if (success) 0 else 1)
    }
}