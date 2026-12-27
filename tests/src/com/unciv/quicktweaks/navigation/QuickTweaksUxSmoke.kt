package com.unciv.quicktweaks.navigation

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
import com.unciv.quicktweaks.batch1.*
import com.unciv.quicktweaks.navigation.QuickTweaksHomePopup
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
object QuickTweaksUxSmoke {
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
                game.files.getLocalFile("SaveFiles/Manual Batch 2 save").writeString("keep manual", false)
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
                    val info = initial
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
                while (parent != null && parent !is ScrollPane) parent = parent.parent
                if (parent is ScrollPane) {
                    parent.validate()
                    val pos = actor.localToAscendantCoordinates(parent.widget, Vector2())
                    parent.scrollTo(pos.x, pos.y, actor.width, actor.height, false, true)
                    parent.updateVisualScroll()
                    parent.stage.act(0f)
                    parent.stage.draw()
                }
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
                    fun countRules() = game.gameInfo!!.quickTweaks?.tileRules?.size ?: 0
                    fun openHome() {
                        val world = game.getScreen() as WorldScreen
                        world.stage.keyDown(Input.Keys.TAB); world.stage.keyUp(Input.Keys.TAB)
                        click(button("Quick Tweaks"))
                    }
                    fun countBundles() = game.gameInfo!!.quickTweaks?.abilityRules?.size ?: 0
                    fun ready() = screen is WorldScreen && hasPopup(QuickTweaksHomePopup::class.java)
                    fun openBundles() = click(named("QuickTweaks-Home-Abilities"))
                    when (phase) {
                        0 -> if (screen is WorldScreen) {
                            val intro = actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            openHome(); phase++
                        }
                        1 -> {
                            for (section in listOf("Abilities", "Rules", "Edits", "Presets", "Settings")) {
                                click(named("QuickTweaks-Home-" + section))
                                check(!hasPopup(QuickTweaksHomePopup::class.java))
                                click(named("QuickTweaks-BackHome"))
                                check(hasPopup(QuickTweaksHomePopup::class.java))
                            }
                            click(named("QuickTweaks-Home-Settings")); click(named("QuickTweaks-AutomaticSaves"))
                            click(named("QuickTweaks-BackHome")); check(hasPopup(QuickTweaksHomePopup::class.java))
                            click(named("QuickTweaks-Home-Stats")); phase++
                        }
                        2 -> if (screen is CivilopediaScreen) {
                            // The browser's normal Close returns to the still-open hub.
                            game.popScreen(); check(hasPopup(QuickTweaksHomePopup::class.java))
                            click(named("QuickTweaks-Home-Stats")); phase = 20
                        }
                        20 -> if (screen is CivilopediaScreen) {
                            QuickTweaksPopup(screen, game.gameInfo!!, "Warrior").open()
                            click(named("QuickTweaks-BackHome")); phase = 21
                        }
                        21 -> if (screen is WorldScreen && hasPopup(QuickTweaksHomePopup::class.java)) {
                            click(named("QuickTweaks-Home-Abilities")); click(named("Batch2-New"))
                            val title = named("Batch2-Name") as TextField
                            title.setProgrammaticChangeEvents(true); title.text = "Keep this unfinished draft"
                            click(named("Batch2-Borrow")); phase = 3
                        }
                        3 -> {
                            val stage = screen!!.stage
                            val choice = named("Batch2-Choose-[1] Movement")
                            val pane = generateSequence(choice.parent) { it.parent }.filterIsInstance<com.unciv.ui.components.widgets.AutoScrollPane>().first()
                            pane.scrollY = 0f; pane.updateVisualScroll(); stage.act(0f); stage.draw()
                            val position = stage.stageToScreenCoordinates(pane.localToStageCoordinates(Vector2(pane.width / 2, pane.height / 2)))
                            stage.scrollFocus = null
                            stage.mouseMoved(0, 0); stage.act(0f)
                            stage.mouseMoved(position.x.toInt(), position.y.toInt()); stage.act(0f)
                            check(stage.scrollFocus === pane) { "Wheel focus must follow hover, without clicking" }
                            check(pane.maxY > 0)
                            check(stage.scrolled(0f, 3f)); check(pane.scrollY > 0f)
                            screenshot("wheel-scroll.png")
                            // Application pause/resume and reactivation clicks must retain the exact panel and draft.
                            game.pause(); game.resume()
                            stage.touchDown(2, 2, 0, Input.Buttons.LEFT); stage.touchUp(2, 2, 0, Input.Buttons.LEFT)
                            check(named("Batch2-Library").stage === stage)
                            click(button("Cancel"))
                            check((named("Batch2-Name") as TextField).text == "Keep this unfinished draft")
                            stage.touchDown(2, 2, 0, Input.Buttons.LEFT); stage.touchUp(2, 2, 0, Input.Buttons.LEFT)
                            check((named("Batch2-Name") as TextField).text == "Keep this unfinished draft")
                            screenshot("retained-draft.png")
                            click(named("QuickTweaks-BackHome"))
                            check(hasPopup(QuickTweaksHomePopup::class.java))
                            check(game.gameInfo!!.quickTweaks?.abilityRules?.isEmpty() != false)
                            stage.touchDown(2, 2, 0, Input.Buttons.LEFT); stage.touchUp(2, 2, 0, Input.Buttons.LEFT)
                            check(hasPopup(QuickTweaksHomePopup::class.java))
                            click(button("Back to game")); check(!hasPopup(QuickTweaksHomePopup::class.java))
                            phase++
                        }
                        4 -> if (screen is WorldScreen) {
                            openHome(); click(named("QuickTweaks-Home-Stats")); phase = 22
                        }
                        22 -> if (screen is CivilopediaScreen) {
                            QuickTweaksPopup(screen, game.gameInfo!!, "Warrior").open()
                            val strength = named("QuickTweaks-Strength") as TextField
                            strength.setProgrammaticChangeEvents(true); strength.text = "17"
                            click(button("Apply and reload")); phase = 23
                        }
                        23 -> if (screen is WorldScreen && hasPopup(QuickTweaksHomePopup::class.java) &&
                            game.gameInfo!!.quickTweaks?.units?.get("Warrior")?.strength == 17) {
                            check(game.files.getLocalFile("SaveFiles/Manual Batch 2 save").readString() == "keep manual")
                            output.child("result.txt").writeString("PASS: mouse wheel acquires hover focus and scrolls the ability library without a click; all five popup sections and save settings return to hub; stat browser Close returns to hub; unit editor Back and stat Apply return to hub; nested library/editor retain unfinished draft through application pause/resume and outside reactivation clicks; home ignores outside click; explicit Back to game closes; backing out creates no campaign tweak.", false)
                            success = true; Gdx.app.exit()
                        }
                    }                } catch (ex: Throwable) {
                    output.child("result.txt").writeString("Phase $phase\n${ex.stackTraceToString()}", false)
                    screenshot("failure.png"); Gdx.app.exit()
                }
            }
            override fun dispose() { game.dispose() }
        }, config)
        exitProcess(if (success) 0 else 1)
    }
}