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
object QuickTweaksNavigationSmoke {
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
                // As in the current Catch4 harness, reveal the control in every enclosing viewport.
                while (parent != null) {
                    if (parent is ScrollPane) {
                        parent.validate()
                        val pos = actor.localToAscendantCoordinates(parent.widget, Vector2())
                        parent.scrollTo(pos.x, pos.y, actor.width, actor.height, false, true)
                        parent.updateVisualScroll()
                        parent.stage.act(0f); parent.stage.draw()
                    }
                    parent = parent.parent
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
                        if (hasPopup(QuickTweaksHomePopup::class.java)) return
                        val world = game.getScreen() as WorldScreen
                        world.stage.keyDown(Input.Keys.TAB); world.stage.keyUp(Input.Keys.TAB)
                        click(button("Quick Tweaks"))
                    }
                    when (phase) {
                        0 -> if (screen is WorldScreen) {
                            val intro = actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            openHome(); phase++
                        }
                        1 -> {
                            check(screen is WorldScreen && hasPopup(QuickTweaksHomePopup::class.java))
                            screenshot("home.png")
                            click(named("QuickTweaks-Home-Rules")); phase++
                        }
                        2 -> {
                            check(screen is WorldScreen && hasPopup(TileRulesPopup::class.java))
                            screenshot("rules-over-map.png")
                            click(named("Batch1-Oasis")); phase++
                        }
                        3 -> {
                            check(screen is WorldScreen && hasPopup(TileRuleEditorPopup::class.java))
                            (named("Batch1-Terrain") as SelectBox<String>).selected = "Natural wonders"
                            check((named("Batch1-Allow-Great Improvement") as CheckBox).isChecked)
                            click(named("Batch1-Apply")); phase++
                        }
                        4 -> if (screen is WorldScreen && countRules() == 1 && hasPopup(TileRulesPopup::class.java)) {
                            check(game.gameInfo!!.quickTweaks!!.tileRules.values.single().terrain == TileRules.NATURAL_WONDERS)
                            click(named("QuickTweaks-BackHome")); click(named("QuickTweaks-Home-Edits")); phase++
                        }
                        5 -> {
                            check(screen is WorldScreen && hasPopup(QuickTweaksOverviewPopup::class.java))
                            click(named("QuickTweaks-Edit-TileRule/oasis-great")); phase++
                        }
                        6 -> {
                            check(hasPopup(TileRuleEditorPopup::class.java))
                            click(button("Cancel")); phase++
                        }
                        7 -> {
                            openHome(); click(named("QuickTweaks-Home-Presets"))
                            click(button("Save current edits")); phase++
                        }
                        8 -> { setName("Navigation smoke"); click(button("Save name")); phase++ }
                        9 -> {
                            check(store().list().single().preset!!.formatVersion == 2)
                            click(button("Close")); phase++
                        }
                        10 -> { openHome(); click(named("QuickTweaks-Home-Settings")); phase++ }
                        11 -> {
                            check(screen is WorldScreen && hasPopup(QuickTweaksSettingsPopup::class.java))
                            val toggle = actors(screen!!.stage.root).filterIsInstance<TextButton>()
                                .last { it.text.toString().startsWith("Default for new unit edits:") }
                            click(toggle); click(button("Save settings")); phase++
                        }
                        12 -> if (screen is WorldScreen && game.gameInfo!!.quickTweaks!!.defaultMyNation &&
                            hasPopup(QuickTweaksHomePopup::class.java)) {
                            click(named("QuickTweaks-Home-Presets"))
                            click(named("QuickTweaks-Preview-Navigation smoke")); phase++
                        }
                        13 -> { click(button("Apply selected")); phase++ }
                        14 -> if (screen is WorldScreen && countRules() == 1 && hasPopup(QuickTweaksPresetManagerPopup::class.java)) {
                            click(named("QuickTweaks-BackHome")); click(named("QuickTweaks-Home-Stats")); phase++
                        }
                        15 -> if (screen is CivilopediaScreen) {
                            check(screen.ruleset === game.gameInfo!!.ruleset)
                            game.popScreen(); phase++
                        }
                        16 -> {
                            openHome(); click(named("QuickTweaks-Home-Rules"))
                            click(named("Batch1-Remove-oasis-great")); phase++
                        }
                        17 -> { click(button("Remove rule")); phase++ }
                        18 -> if (screen is WorldScreen && countRules() == 0 && hasPopup(QuickTweaksHomePopup::class.java)) {
                            click(button("Back to game"))
                            check(!hasPopup(QuickTweaksHomePopup::class.java))
                            openHome(); click(named("QuickTweaks-Home-Settings")); click(named("QuickTweaks-AutomaticSaves"))
                            phase++
                        }
                        19 -> {
                            check(hasPopup(QuickTweaksSaveRetentionPopup::class.java))
                            val folder = QuickTweaksSaveRetention.saveFolder(game.files)
                            for (i in 1..7) for (prefix in listOf("Quick Tweaks-", "Quick Tweaks recovery-"))
                                folder.child(prefix + "1-150000000000" + i + "-abcdef12").writeString("old fixture", false)
                            folder.child("My manual campaign").writeString("keep manual", false)
                            val edited = named("QuickTweaks-KeepEdited") as TextField
                            val recovery = named("QuickTweaks-KeepRecovery") as TextField
                            edited.setProgrammaticChangeEvents(true); recovery.setProgrammaticChangeEvents(true)
                            edited.text = "0"
                            check(button("Save limits and clean up").isDisabled)
                            edited.text = "2"; recovery.text = "3"
                            phase++
                        }
                        20 -> {
                            screenshot("automatic-save-settings.png")
                            click(named("QuickTweaks-SaveLimits")); phase++
                        }
                        21 -> if (!button("Save limits and clean up").isDisabled &&
                            actors(screen!!.stage.root).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>()
                                .any { it.text.startsWith("Limits saved. Removed") }) {
                            val settings = game.files.getGeneralSettings()
                            check(settings.quickTweaksEditedSavesToKeep == 2 && settings.quickTweaksRecoverySavesToKeep == 3)
                            val folder = QuickTweaksSaveRetention.saveFolder(game.files)
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)")) } <= 2)
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)")) } <= 3)
                            check(folder.child("My manual campaign").readString() == "keep manual")
                            check(game.gameInfo!!.quickTweaks!!.defaultMyNation && countRules() == 0)
                            click(button("Cancel"))
                            game.pushScreen { SaveGameScreen(game.gameInfo!!) }; phase++
                        }
                        22 -> if (screen is SaveGameScreen) {
                            val input = actors(screen.stage.root).filterIsInstance<TextField>()
                                .first { it.messageText == "Saved game name" }
                            input.text = "Quick Tweaks-Rome-77"
                            click(button("Save game")); phase++
                        }
                        23 -> if (screen is WorldScreen) {
                            val name = "Quick Tweaks-Rome-77"
                            check(name in game.settings.quickTweaksManualSaves)
                            check(name in game.files.getGeneralSettings().quickTweaksManualSaves)
                            val folder = QuickTweaksSaveRetention.saveFolder(game.files)
                            check(folder.child(name).exists())
                            val saved = folder.child(name).readString()
                            QuickTweaksSaveRetention.prune(folder, game.settings)
                            check(folder.child(name).readString() == saved)
                            openHome(); click(named("QuickTweaks-Home-Settings")); click(named("QuickTweaks-AutomaticSaves"))
                            phase++
                        }
                        24 -> {
                            val data = game.files.getDataFolder()
                            check(QuickTweaksSaveRetention.saveFolder(game.files).list().none { it.name().endsWith(".tmp") })
                            check(game.files.getLocalFile("presets").list().none { it.name().endsWith(".tmp") })
                            check(data.list().filter { !it.isDirectory }.all { it.name() == "GameSettings.json" })
                            check((named("QuickTweaks-KeepEdited") as TextField).text == "2")
                            check((named("QuickTweaks-KeepRecovery") as TextField).text == "3")
                            screenshot("automatic-save-cleaned.png")
                            click(button("Cancel"))
                            output.child("result.txt").writeString("PASS: Menu -> Quick Tweaks; all sections; tile rules; overview editing; presets; settings and stat browser; Apply/reset/reload; automatic save limits validation, persistence and immediate cleanup; manual-save preservation including a generated-looking name saved through the actual Save Game screen; settings reopen; return to game.", false)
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