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
import com.unciv.logic.GameStarter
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
import com.unciv.ui.screens.civilopediascreen.QuickTweaksPopup
import com.unciv.ui.images.ImageGetter
import com.unciv.utils.Concurrency
import com.unciv.utils.Display
import com.unciv.utils.PlatformDisplay
import com.unciv.utils.withGLContext
import kotlin.system.exitProcess

/** Hidden-window smoke test: real rendering and actual stage input, no desktop automation. */
object QuickTweaksUiSmoke {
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
                    val params = GameParameters().apply {
                        numberOfCityStates = 0
                        players.clear()
                        players.add(Player("Rome", PlayerType.Human))
                        players.add(Player("Greece"))
                    }
                    val info = GameStarter.startNewGame(GameSetupInfo(params, MapParameters().apply {
                        mapSize = MapSize.Tiny; seed = 42L
                    }))
                    originalStrength = info.ruleset.units.getValue("Warrior").strength
                    game.loadGame(info)
                    withGLContext { game.pushScreen { CivilopediaScreen(info.ruleset, CivilopediaCategories.Unit, "Warrior") } }
                }
            }

            fun actors(actor: Actor): Sequence<Actor> = sequence {
                yield(actor)
                if (actor is Group) for (child in actor.children) yieldAll(actors(child))
            }

            fun button(text: String): TextButton = actors(game.getScreen()!!.stage.root)
                .filterIsInstance<TextButton>().first { it.text.toString() == text }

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

            override fun render() {
                try {
                    game.render()
                    check(game.getScreen() !is com.unciv.ui.crashhandling.CrashScreen) { "Game entered crash screen at phase $phase; see smoke log." }
                    check(System.currentTimeMillis() - started < 180000) { "UI smoke test timed out at phase $phase" }
                    if (++frames % 30 != 0) return
                    val screen = game.getScreen()
                    when (phase) {
                        0 -> if (screen is CivilopediaScreen) { click(button("Edit stats")); phase = 1 }
                        1 -> {
                            screenshot("01-editor.png")
                            check(actors(screen!!.stage.root).any { it is QuickTweaksPopup })
                            val input = screen.stage.root.findActor<TextField>("QuickTweaks-Strength")
                            input.setProgrammaticChangeEvents(true)
                            input.text = "bad"
                            check(button("Apply and reload").isDisabled)
                            input.text = (originalStrength + 1).toString()
                            click(button("Cancel"))
                            check(game.gameInfo!!.quickTweaks == null)
                            click(button("Edit stats"))
                            phase = 2
                        }
                        2 -> {
                            screen!!.stage.root.findActor<TextField>("QuickTweaks-Strength").apply {
                                setProgrammaticChangeEvents(true)
                                text = (originalStrength + 1).toString()
                            }
                            click(button("Apply and reload"))
                            phase = 3
                        }
                        3 -> if (screen is CivilopediaScreen && game.gameInfo!!.ruleset.units.getValue("Warrior").strength == originalStrength + 1 &&
                            actors(screen.stage.root).none { it is QuickTweaksPopup }) {
                            screenshot("02-applied.png")
                            click(button("Edit stats (modified)"))
                            phase = 4
                        }
                        4 -> { screenshot("03-modified-editor.png"); click(button("Reset unit")); phase = 5 }
                        5 -> if (screen is CivilopediaScreen && game.gameInfo!!.quickTweaks!!.units.isEmpty() &&
                            actors(screen.stage.root).none { it is QuickTweaksPopup }) {
                            check(game.gameInfo!!.ruleset.units.getValue("Warrior").strength == originalStrength)
                            screenshot("04-reset.png")
                            game.pushScreen { CivilopediaScreen(game.gameInfo!!.ruleset, CivilopediaCategories.Building, "Monument") }
                            phase = 6
                        }
                        in 6..20 -> {
                            val index = (phase - 6) / 5
                            val step = (phase - 6) % 5
                            val names = listOf("Monument", "Farm", "Rome")
                            val categories = listOf(CivilopediaCategories.Building, CivilopediaCategories.Improvement, CivilopediaCategories.Nation)
                            val fields = listOf("cost", "Food", "movement")
                            val values = listOf("73", "8", "2")
                            val key = com.unciv.logic.QuickTweaksObjects.key(categories[index].name, names[index])
                            when (step) {
                                0 -> { click(button("Edit stats")); phase++ }
                                1 -> {
                                    screenshot("extension-$index.png")
                                    screen!!.stage.root.findActor<TextField>("QuickTweaks-${fields[index]}").apply {
                                        setProgrammaticChangeEvents(true); text = values[index]
                                    }
                                    click(button("Apply and reload")); phase++
                                }
                                2 -> if (screen is CivilopediaScreen && game.gameInfo!!.quickTweaks!!.objects.containsKey(key) &&
                                    actors(screen.stage.root).none { it is com.unciv.ui.screens.civilopediascreen.QuickTweaksObjectPopup }) {
                                    click(button("Edit stats (modified)")); phase++
                                }
                                3 -> { click(button("Reset entry")); phase++ }
                                4 -> if (screen is CivilopediaScreen && !game.gameInfo!!.quickTweaks!!.objects.containsKey(key) &&
                                    actors(screen.stage.root).none { it is com.unciv.ui.screens.civilopediascreen.QuickTweaksObjectPopup }) {
                                    if (index < 2) game.pushScreen { CivilopediaScreen(game.gameInfo!!.ruleset, categories[index + 1], names[index + 1]) }
                                    phase++
                                }
                            }
                        }
                        21 -> { click(button("Quick Tweaks settings")); phase++ }
                        22 -> {
                            screenshot("settings.png")
                            click(button("Default for new unit edits: all nations"))
                            click(button("Save settings")); phase++
                        }
                        23 -> if (screen is CivilopediaScreen && game.gameInfo!!.quickTweaks!!.defaultMyNation &&
                            actors(screen.stage.root).none { it is com.unciv.ui.screens.civilopediascreen.QuickTweaksSettingsPopup }) {
                            game.pushScreen { CivilopediaScreen(game.gameInfo!!.ruleset, CivilopediaCategories.Unit, "Warrior") }; phase++
                        }
                        24 -> { click(button("Edit stats")); phase++ }
                        25 -> {
                            check(screen!!.stage.root.findActor<TextButton>("QuickTweaks-Scope").text.contains("my nation"))
                            screenshot("personal-unit.png")
                            screen.stage.root.findActor<TextField>("QuickTweaks-Strength").apply {
                                setProgrammaticChangeEvents(true); text = (originalStrength + 5).toString()
                            }
                            click(button("Apply and reload")); phase++
                        }
                        26 -> if (screen is CivilopediaScreen && game.gameInfo!!.quickTweaks!!.units["Warrior"]?.targetCiv != null &&
                            actors(screen.stage.root).none { it is QuickTweaksPopup }) {
                            val info = game.gameInfo!!
                            val human = info.civilizations.first { it.isHuman() }
                            check(com.unciv.logic.QuickTweaksRules.unitFor(human, "Warrior")!!.strength == originalStrength + 5)
                            check(info.ruleset.units.getValue("Warrior").strength == originalStrength)
                            click(button("Quick Tweaks settings")); phase++
                        }
                        27 -> { click(button("Reset all edits")); phase++ }
                        28 -> { click(button("Reset all")); phase++ }
                        29 -> if (screen is CivilopediaScreen && !game.gameInfo!!.quickTweaks!!.hasChanges() &&
                            actors(screen.stage.root).none { it is com.unciv.ui.screens.civilopediascreen.QuickTweaksSettingsPopup }) {
                            output.child("result.txt").writeString("PASS: unit editor, invalid input, Cancel, Apply, Reset; building, improvement and nation editors Apply/Reset; settings save; personal unit scope; reset all.", false)
                            success = true
                            Gdx.app.exit()
                        }
                    }
                } catch (ex: Throwable) {
                    output.child("result.txt").writeString(ex.stackTraceToString(), false)
                    screenshot("failure.png")
                    Gdx.app.exit()
                }
            }

            override fun dispose() { game.dispose() }
        }, config)
        exitProcess(if (success) 0 else 1)
    }
}
