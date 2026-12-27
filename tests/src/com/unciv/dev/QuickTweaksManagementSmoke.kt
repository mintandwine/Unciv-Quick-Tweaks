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
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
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
import com.unciv.ui.images.ImageGetter
import com.unciv.utils.Concurrency
import com.unciv.utils.Display
import com.unciv.utils.PlatformDisplay
import com.unciv.utils.withGLContext
import kotlin.system.exitProcess

/** Hidden-window smoke test: real rendering and actual stage input, no desktop automation. */
object QuickTweaksManagementSmoke {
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
                    fun entry(kind: String, name: String, field: String, value: Double, scope: String = "all") = QuickTweakEntry().also {
                        it.kind = kind; it.name = name; it.scope = scope; it.values[field] = value
                        if (kind == "Nation") { it.scope = "nation"; it.nation = name }
                    }
                    val initialEntries = listOf(entry("Unit", "Warrior", "Strength", 17.0, "my"),
                        entry("Building", "Monument", "Culture", 7.0), entry("Improvement", "Farm", "Food", 5.0),
                        entry("Nation", "Rome", "Science", 25.0))
                    val info = QuickTweaksRules.candidate(com.unciv.json.json().toJson(initial), QuickTweaksCatalog.applyEntries(initial, initialEntries, false))
                    originalStrength = 17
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
                actor.stage.act(0f); actor.stage.draw()
                check(!(actor is TextButton && actor.isDisabled)) { "Disabled: $actor" }
                var parent = actor.parent
                while (parent != null && parent !is ScrollPane) parent = parent.parent
                if (parent is ScrollPane) {
                    parent.validate()
                    val pos = actor.localToAscendantCoordinates(parent.widget, Vector2())
                    parent.scrollTo(pos.x, pos.y, actor.width, actor.height, false, true)
                    parent.updateVisualScroll()
                    parent.stage.act(0f); parent.stage.draw()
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
                    when (phase) {
                        0 -> if (screen is CivilopediaScreen) { click(button("All edits")); phase++ }
                        1 -> {
                            check(editCount() == 4)
                            screenshot("overview.png")
                            val search = named("QuickTweaks-Search") as TextField
                            search.setProgrammaticChangeEvents(true); search.text = "Monument"
                            check(actors(screen!!.stage.root).count { it.name?.startsWith("QuickTweaks-Row-") == true } == 1)
                            search.text = ""
                            (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 1
                            check(actors(screen.stage.root).count { it.name?.startsWith("QuickTweaks-Row-") == true } == 1)
                            (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 0
                            click(button("Save as preset")); phase++
                        }
                        2 -> { setName("Smoke set"); click(button("Save name")); check(store().list().size == 1); phase++ }
                        3 -> { click(button("Presets")); click(named("QuickTweaks-Rename-Smoke set")); phase++ }
                        4 -> { setName("Renamed smoke"); click(button("Save name")); check(store().list().single().preset!!.name == "Renamed smoke"); phase++ }
                        5 -> { click(named("QuickTweaks-Overwrite-Renamed smoke")); phase++ }
                        6 -> { click(button("Cancel")); check(editCount() == 4); click(named("QuickTweaks-Overwrite-Renamed smoke")); phase++ }
                        7 -> {
                            click(button("Overwrite preset"))
                            val record = store().list().single()
                            val storedPreset = record.preset!!
                            check(storedPreset.entries.size == 4)
                            storedPreset.entries.add(QuickTweakEntry().also { it.kind = "Unit"; it.name = "Missing smoke unit"; it.values["Strength"] = 20.0 })
                            store().save(storedPreset, record.filename, true)
                            click(button("Close")); click(button("Presets")); phase++
                        }
                        8 -> { screenshot("presets.png"); click(named("QuickTweaks-Preview-Renamed smoke")); phase++ }
                        9 -> {
                            screenshot("preview.png")
                            val choices = actors(screen!!.stage.root).filterIsInstance<CheckBox>().filter { it.name?.startsWith("QuickTweaks-Select-") == true }.toList()
                            check(choices.size == 5 && choices.count { it.isDisabled } == 1)
                            click(choices.first { !it.isDisabled }); check(!button("Apply selected").isDisabled)
                            click(button("Cancel")); check(editCount() == 4)
                            click(button("All edits")); (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 1
                            click(named("QuickTweaks-Edit-Unit/Warrior")); phase++
                        }
                        10 -> if (hasPopup(QuickTweaksPopup::class.java)) {
                            check((named("QuickTweaks-Strength") as TextField).text == "17")
                            click(button("Cancel")); click(button("All edits"))
                            (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 2
                            click(named("QuickTweaks-Reset-Building/Monument")); phase++
                        }
                        11 -> { click(button("Cancel")); check(editCount() == 4); click(named("QuickTweaks-Reset-Building/Monument")); phase++ }
                        12 -> { click(button("Reset entry")); phase++ }
                        13 -> if (screen is CivilopediaScreen && editCount() == 3 && !hasPopup(QuickTweaksOverviewPopup::class.java)) {
                            check(!game.gameInfo!!.quickTweaks!!.objects.containsKey("Building/Monument"))
                            click(button("Presets")); phase++
                        }
                        14 -> { click(named("QuickTweaks-Preview-Renamed smoke")); phase++ }
                        15 -> { click(button("Apply selected")); phase++ }
                        16 -> if (screen is CivilopediaScreen && editCount() == 4 && !hasPopup(QuickTweaksPresetPreviewPopup::class.java)) {
                            click(button("Presets")); click(named("QuickTweaks-Preview-Renamed smoke")); phase++
                        }
                        17 -> { click(named("QuickTweaks-ReplaceAll")); click(button("Apply selected")); phase++ }
                        18 -> { click(button("Cancel")); check(editCount() == 4); click(button("Apply selected")); phase++ }
                        19 -> { click(button("Replace and apply")); phase++ }
                        20 -> if (screen is CivilopediaScreen && editCount() == 4 && !hasPopup(QuickTweaksPresetPreviewPopup::class.java)) {
                            click(button("All edits")); click(button("Reset all edits")); phase++
                        }
                        21 -> { click(button("Cancel")); check(editCount() == 4); click(button("Reset all edits")); phase++ }
                        22 -> { click(button("Reset all")); phase++ }
                        23 -> if (screen is CivilopediaScreen && editCount() == 0 && !hasPopup(QuickTweaksOverviewPopup::class.java)) {
                            click(button("Presets")); click(named("QuickTweaks-Delete-Renamed smoke")); phase++
                        }
                        24 -> { click(button("Cancel")); check(store().list().size == 1); click(named("QuickTweaks-Delete-Renamed smoke")); phase++ }
                        25 -> { click(button("Delete preset")); check(store().list().isEmpty()); phase++ }
                        26 -> {
                            check(store().list().isEmpty())
                            game.pushScreen { CivilopediaScreen(game.gameInfo!!.ruleset, CivilopediaCategories.Unit, "Warrior") }
                            phase++
                        }
                        in 27..54 -> {
                            val index = (phase - 27) / 7
                            val step = (phase - 27) % 7
                            val kinds = listOf("Unit", "Building", "Improvement", "Nation")
                            val names = listOf("Warrior", "Monument", "Farm", "Rome")
                            val fields = listOf("Strength", "Culture", "Food", "Science")
                            val first = listOf(17.0, 7.0, 5.0, 25.0)
                            val second = listOf(19.0, 9.0, 6.0, 35.0)
                            val key = kinds[index] + "/" + names[index]
                            fun editorOpen() = hasPopup(QuickTweaksPopup::class.java) || hasPopup(QuickTweaksObjectPopup::class.java)
                            fun saved(value: Double) = QuickTweaksCatalog.entries(game.gameInfo!!).any {
                                it.key() == key && it.values[fields[index]] == value
                            }
                            fun input() = named("QuickTweaks-" + fields[index]) as TextField
                            when (step) {
                                0 -> { click(button("Edit stats")); phase++ }
                                1 -> {
                                    input().setProgrammaticChangeEvents(true); input().text = first[index].toInt().toString()
                                    click(button("Apply and reload")); phase++
                                }
                                2 -> if (screen is CivilopediaScreen && !editorOpen() && saved(first[index])) {
                                    click(button("Edit stats (modified)")); phase++
                                }
                                3 -> {
                                    check(input().text.toDouble() == first[index])
                                    input().setProgrammaticChangeEvents(true); input().text = second[index].toInt().toString()
                                    click(button("Apply and reload")); phase++
                                }
                                4 -> if (screen is CivilopediaScreen && !editorOpen() && saved(second[index])) {
                                    click(button("All edits")); phase++
                                }
                                5 -> {
                                    click(named("QuickTweaks-Reset-" + key)); click(button("Reset entry")); phase++
                                }
                                6 -> if (screen is CivilopediaScreen && !hasPopup(QuickTweaksOverviewPopup::class.java) &&
                                    QuickTweaksCatalog.entries(game.gameInfo!!).none { it.key() == key }) {
                                    check(editCount() == 0)
                                    if (index < 3) game.pushScreen {
                                        CivilopediaScreen(game.gameInfo!!.ruleset, CivilopediaCategories.valueOf(kinds[index + 1]), names[index + 1])
                                    }
                                    phase++
                                }
                            }
                        }
                        55 -> {
                            screenshot("empty-presets.png")
                            output.child("result.txt").writeString("PASS: overview search/filter/edit/reset/reset-all; preset save/list/rename/overwrite/delete; confirmations and Cancel; incompatible entries; partial selection; merge and replace; unit/building/improvement/nation each applied, reopened, edited again and individually reset through the actual UI.", false)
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