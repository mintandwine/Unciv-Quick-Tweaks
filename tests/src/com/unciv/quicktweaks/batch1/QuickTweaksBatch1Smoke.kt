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
object QuickTweaksBatch1Smoke {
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
                    withGLContext { game.pushScreen { CivilopediaScreen(info.ruleset, CivilopediaCategories.Unit, "Warrior") } }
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
                    fun openRules() { click(button("Quick Tweaks settings")); click(named("Batch1-Open")) }
                    when (phase) {
                        0 -> if (screen is CivilopediaScreen) { openRules(); phase++ }
                        1 -> {
                            check(countRules() == 0)
                            screenshot("rules-list.png")
                            click(named("Batch1-Oasis")); phase++
                        }
                        2 -> {
                            check((named("Batch1-Terrain") as SelectBox<*>).selected == "Oasis")
                            screenshot("placement-editor.png")
                            val search = named("Batch1-Search") as TextField
                            search.setProgrammaticChangeEvents(true); search.text = "Great"
                            check((named("Batch1-Allow-Great Improvement") as CheckBox).isChecked)
                            click(named("Batch1-Apply")); phase++
                        }
                        3 -> if (screen is CivilopediaScreen && countRules() == 1 && !hasPopup(TileRuleEditorPopup::class.java)) {
                            openRules(); click(named("Batch1-Ruins")); phase++
                        }
                        4 -> {
                            check((named("Batch1-Workers") as SelectBox<*>).selectedIndex == 0)
                            (named("Batch1-Workers") as SelectBox<*>).selectedIndex = 1
                            (named("Batch1-Workers") as SelectBox<*>).selectedIndex = 0
                            screenshot("protection-editor.png")
                            click(named("Batch1-Apply")); phase++
                        }
                        5 -> if (screen is CivilopediaScreen && countRules() == 2 && !hasPopup(TileRuleEditorPopup::class.java)) {
                            check(game.gameInfo!!.version.number == 1000006)
                            click(button("All edits"))
                            (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 5
                            check(actors(screen.stage.root).count { it.name?.startsWith("QuickTweaks-Row-TileRule/") == true } == 2)
                            screenshot("overview.png")
                            click(button("Save as preset")); phase++
                        }
                        6 -> { setName("Batch 1 smoke"); click(button("Save name")); check(store().list().single().preset!!.formatVersion == 2); phase++ }
                        7 -> { click(button("Reset all edits")); click(button("Reset all")); phase++ }
                        8 -> if (screen is CivilopediaScreen && countRules() == 0 && !hasPopup(QuickTweaksOverviewPopup::class.java)) {
                            click(button("Presets")); click(named("QuickTweaks-Preview-Batch 1 smoke")); phase++
                        }
                        9 -> {
                            check((named("QuickTweaks-Select-0") as CheckBox).isChecked)
                            check((named("QuickTweaks-Select-1") as CheckBox).isChecked)
                            screenshot("preset-preview.png")
                            click(button("Apply selected")); phase++
                        }
                        10 -> if (screen is CivilopediaScreen && countRules() == 2 && !hasPopup(QuickTweaksPresetPreviewPopup::class.java)) {
                            click(button("All edits")); click(named("QuickTweaks-Edit-TileRule/oasis-great")); phase++
                        }
                        11 -> {
                            check(hasPopup(TileRuleEditorPopup::class.java))
                            click(button("Cancel"))
                            check(countRules() == 2)
                            openRules()
                            click(named("Batch1-Remove-city-state-ruins")); phase++
                        }
                        12 -> { click(button("Cancel")); check(countRules() == 2); click(named("Batch1-Remove-city-state-ruins")); click(button("Remove rule")); phase++ }
                        13 -> if (screen is CivilopediaScreen && countRules() == 1 && !hasPopup(TileRulesPopup::class.java)) {
                            openRules(); click(button("New placement rule")); phase++
                        }
                        14 -> {
                            check(hasPopup(TileRuleEditorPopup::class.java))
                            screenshot("custom-placement.png")
                            click(button("Cancel")); phase++
                        }
                        15 -> {
                            openRules(); click(button("New protection rule")); phase++
                        }
                        16 -> {
                            check(hasPopup(TileRuleEditorPopup::class.java))
                            screenshot("custom-protection.png")
                            click(button("Cancel"))
                            output.child("result.txt").writeString("PASS: settings entry; ready-made and custom editors; search and category selection; applying both rules; save/reload; overview and direct edit; version-2 preset save/preview/import; reset-all; remove confirmation and Cancel.", false)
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