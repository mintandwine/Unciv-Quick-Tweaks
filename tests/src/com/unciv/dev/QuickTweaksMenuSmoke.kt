package com.unciv.dev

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
import com.badlogic.gdx.utils.ScreenUtils
import com.unciv.UncivGame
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
import com.unciv.ui.screens.worldscreen.WorldScreen
import com.unciv.ui.screens.worldscreen.mainmenu.WorldScreenMenuPopup
import com.unciv.ui.screens.overviewscreen.EmpireOverviewScreen
import com.unciv.ui.screens.overviewscreen.EmpireOverviewCategories
import com.unciv.ui.images.ImageGetter
import com.unciv.utils.Concurrency
import com.unciv.utils.Display
import com.unciv.utils.PlatformDisplay
import com.unciv.utils.withGLContext
import kotlin.system.exitProcess

/** Hidden-window smoke test: real rendering and actual stage input, no desktop automation. */
object QuickTweaksMenuSmoke {
    @JvmStatic
    fun main(args: Array<String>) {
        val output = FileHandle(args.first()).apply { mkdirs() }
        var success = false
        val config = Lwjgl3ApplicationConfiguration().apply {
            setWindowedMode(1100, 800)
            setInitialVisible(false)
            disableAudio(true)
            setForegroundFPS(30)
        }
        Lwjgl3Application(object : ApplicationAdapter() {
            val game = UncivGame()
            var phase = 0
            var scenario = 0
            var frames = 0
            var originalStrength = 0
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
                Display.platform = object : PlatformDisplay {}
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
                    val info = UncivFiles.gameInfoFromString(output.child("reported-save.txt").readString())
                    check(info.civilizations.first { it.isHuman() }.cities.isEmpty()) { "Expected the reported pre-city game" }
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
                check(!(actor is TextButton && actor.isDisabled)) { "Disabled: $actor" }
                val stage = actor.stage
                val position = stage.stageToScreenCoordinates(actor.localToStageCoordinates(Vector2(actor.width / 2, actor.height / 2)))
                stage.touchDown(position.x.toInt(), position.y.toInt(), 0, Input.Buttons.LEFT)
                stage.touchUp(position.x.toInt(), position.y.toInt(), 0, Input.Buttons.LEFT)
            }

            fun screenshot(name: String) {
                val pixels = ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
                PixmapIO.writePNG(output.child(name), pixels, -1, true)
                pixels.dispose()
            }

            fun hasPopup(type: Class<*>) = actors(game.getScreen()!!.stage.root).any { type.isInstance(it) }
            fun nextScenario() {
                scenario++
                phase = 5
                Concurrency.run {
                    val params = GameParameters().apply {
                        numberOfCityStates = 0; players.clear()
                        players.add(Player("Rome", PlayerType.Human)); players.add(Player("Greece"))
                    }
                    val info = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply { mapSize = MapSize.Tiny; seed = 42L }))
                    val human = info.civilizations.first { it.isHuman() }
                    if (scenario >= 2) {
                        val settler = human.units.getCivUnits().first { it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity) }
                        human.addCity(settler.getTile().position); settler.destroy()
                    }
                    if (scenario == 3) human.units.getCivUnits().toList().forEach { it.destroy() }
                    game.loadGame(info)
                    withGLContext { phase = 0 }
                }
            }
            override fun render() {
                try {
                    game.render()
                    check(game.getScreen() !is com.unciv.ui.crashhandling.CrashScreen) { "Crash screen at scenario $scenario, phase $phase" }
                    check(System.currentTimeMillis() - started < 180000) { "Timed out at scenario $scenario, phase $phase" }
                    if (++frames % 30 != 0) return
                    val screen = game.getScreen()
                    when (phase) {
                        0 -> if (screen is WorldScreen) {
                            val intro = actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            screen.stage.keyDown(Input.Keys.TAB); screen.stage.keyUp(Input.Keys.TAB)
                            phase = 1
                        }
                        1 -> {
                            check(hasPopup(WorldScreenMenuPopup::class.java)) { "Game menu did not open" }
                            screenshot("menu-$scenario.png")
                            click(button("Close"))
                            click(button("Overview"))
                            phase = 2
                        }
                        2 -> if (screen is EmpireOverviewScreen) {
                            screenshot("empire-overview-$scenario.png")
                            screen.select(EmpireOverviewCategories.Units, "")
                            game.popScreen()
                            phase = 3
                        }
                        3 -> if (screen is WorldScreen) {
                            screen.stage.keyDown(Input.Keys.TAB); screen.stage.keyUp(Input.Keys.TAB)
                            check(hasPopup(WorldScreenMenuPopup::class.java))
                            click(button("Civilopedia"))
                            phase = 4
                        }
                        4 -> if (screen is CivilopediaScreen) {
                            screenshot("civilopedia-$scenario.png")
                            val info = game.gameInfo!!
                            val human = info.civilizations.first { it.isHuman() }
                            check((scenario >= 2) == human.cities.isNotEmpty())
                            if (scenario == 3) check(human.units.getCivUnits().none())
                            if (scenario < 3) nextScenario()
                            else {
                                output.child("result.txt").writeString("PASS: reported save and fresh pre-city game; game menu, Empire Overview, and Civilopedia open successfully; overview also works after founding a city and with zero units.", false)
                                success = true; Gdx.app.exit()
                            }
                        }
                    }
                } catch (ex: Throwable) {
                    output.child("result.txt").writeString("Scenario $scenario, phase $phase\n${ex.stackTraceToString()}", false)
                    screenshot("failure.png"); Gdx.app.exit()
                }
            }
            override fun dispose() { game.dispose() }
        }, config)
        exitProcess(if (success) 0 else 1)
    }
}