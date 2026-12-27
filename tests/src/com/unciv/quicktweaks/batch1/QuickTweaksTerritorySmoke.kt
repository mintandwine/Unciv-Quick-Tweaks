package com.unciv.quicktweaks.batch1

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
import com.unciv.quicktweaks.navigation.QuickTweaksHomePopup
import com.unciv.quicktweaks.batch1.*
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
object QuickTweaksTerritorySmoke {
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
                    when (phase) {
                        0 -> if (screen is WorldScreen) {
                            val intro = actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            openHome(); click(named("QuickTweaks-Home-Rules")); phase++
                        }
                        1 -> {
                            screenshot("tile-rules.png")
                            click(named("Batch1-AlliedAccess")); phase++
                        }
                        2 -> {
                            check((named("Batch1-Owners") as SelectBox<*>).selected == "City-states")
                            check((named("Batch1-Relationship") as SelectBox<*>).selectedIndex == 0)
                            check((named("Batch1-Builders") as SelectBox<*>).selected == "My nation")
                            check((named("Batch1-Allow-All") as CheckBox).isChecked)
                            screenshot("allied-editor.png")
                            click(named("Batch1-Apply")); phase++
                        }
                        3 -> if (screen is WorldScreen && countRules() == 1 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            check(game.gameInfo!!.version.number == 1000007)
                            click(named("QuickTweaks-Home-Rules")); click(named("Batch1-FriendlyAccess")); phase++
                        }
                        4 -> {
                            check((named("Batch1-Relationship") as SelectBox<*>).selectedIndex == 1)
                            click(named("Batch1-Apply")); phase++
                        }
                        5 -> if (screen is WorldScreen && countRules() == 2 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            click(named("QuickTweaks-Home-Rules")); click(button("New territory rule")); phase++
                        }
                        6 -> {
                            (named("Batch1-Owners") as SelectBox<String>).selected = "Other nations"
                            (named("Batch1-Relationship") as SelectBox<String>).selected = "Not at war"
                            (named("Batch1-Builders") as SelectBox<String>).selected = "All nations"
                            screenshot("general-editor.png")
                            click(named("Batch1-Apply")); phase++
                        }
                        7 -> if (screen is WorldScreen && countRules() == 3 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            check(game.gameInfo!!.quickTweaks!!.tileRules.values.any { it.territoryOwners == "majorCivs" && it.builders == "all" })
                            click(named("QuickTweaks-Home-Edits")); phase++
                        }
                        8 -> {
                            screenshot("overview.png")
                            click(button("Save as preset")); phase++
                        }
                        9 -> { setName("Territory smoke"); click(button("Save name")); phase++ }
                        10 -> {
                            check(store().list().single().preset!!.entries.size == 3)
                            click(button("Reset all edits")); click(button("Reset all")); phase++
                        }
                        11 -> if (screen is WorldScreen && countRules() == 0 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            click(named("QuickTweaks-Home-Presets")); click(named("QuickTweaks-Preview-Territory smoke")); phase++
                        }
                        12 -> {
                            check(actors(screen!!.stage.root).filterIsInstance<CheckBox>().count { it.name?.startsWith("QuickTweaks-Select-") == true && it.isChecked && !it.isDisabled } == 3)
                            screenshot("preset-preview.png")
                            click(button("Apply selected")); phase++
                        }
                        13 -> if (screen is WorldScreen && countRules() == 3 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            val rule = game.gameInfo!!.quickTweaks!!.tileRules.values.first { it.territoryOwners == "majorCivs" }
                            click(named("QuickTweaks-Home-Rules")); click(named("Batch1-Edit-" + rule.id)); phase++
                        }
                        14 -> {
                            (named("Batch1-Owners") as SelectBox<String>).selected = "Both"
                            (named("Batch1-Relationship") as SelectBox<String>).selected = "All (including war)"
                            (named("Batch1-Builders") as SelectBox<String>).selected = "My nation"
                            click(named("Batch1-Apply")); phase++
                        }
                        15 -> if (screen is WorldScreen && countRules() == 3 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            check(game.gameInfo!!.quickTweaks!!.tileRules.values.any { it.territoryOwners == "allForeign" && it.relationship == "all" && it.builders == "human" })
                            output.child("result.txt").writeString("PASS: allied and friendly city-state templates; general territory owner/relationship/builder selectors; shared improvement choices; Apply and reload; compatibility 1000007; overview; preset capture/reset/import; editing and live menu return.", false)
                            success = true; Gdx.app.exit()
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