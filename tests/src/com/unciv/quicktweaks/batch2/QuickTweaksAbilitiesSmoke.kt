package com.unciv.quicktweaks.batch2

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
object QuickTweaksAbilitiesSmoke {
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
                var parent=actor.parent
                while(parent!=null){
                    if(parent is ScrollPane){
                        parent.validate()
                        val pos=actor.localToAscendantCoordinates(parent.widget,Vector2())
                        parent.scrollTo(pos.x,pos.y,actor.width,actor.height,false,true)
                        parent.updateVisualScroll();parent.stage.act(0f);parent.stage.draw()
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
                    fun openHome() {
                        val world = game.getScreen() as WorldScreen
                        world.stage.keyDown(Input.Keys.TAB); world.stage.keyUp(Input.Keys.TAB)
                        click(button("Quick Tweaks"))
                    }
                    fun countBundles() = game.gameInfo!!.quickTweaks?.abilityRules?.size ?: 0
                    fun ready():Boolean {
                        if(screen !is WorldScreen)return false
                        if(!hasPopup(QuickTweaksHomePopup::class.java))actors(screen.stage.root).lastOrNull {it.name=="QuickTweaks-BackHome"}?.let {click(it)}
                        return hasPopup(QuickTweaksHomePopup::class.java)
                    }
                    fun openBundles() = click(named("QuickTweaks-Home-Abilities"))
                    when (phase) {
                        0 -> if (screen is WorldScreen) {
                            val intro = actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            openHome(); openBundles(); phase++
                        }
                        1 -> { screenshot("bundles.png"); click(named("Batch2-GoldenExample")); phase++ }
                        2 -> {
                            check((named("Batch2-State") as SelectBox<*>).selected == "During a Golden Age")
                            check((named("Batch2-Target") as SelectBox<*>).selected == "Land military units")
                            click(named("Batch2-Borrow")); phase++
                        }
                        3 -> {
                            click(named("Batch2-Choose-[1] Movement"))
                            click(named("Batch2-Choose-[20]% Strength"))
                            screenshot("ability-library.png")
                            click(named("Batch2-AddSelected")); phase++
                        }
                        4 -> { click(named("Batch2-Values-1")); phase++ }
                        5 -> {
                            (named("Batch2-Parameter-0") as TextField).text = "2"
                            click(named("Batch2-UseValues")); phase++
                        }
                        6 -> {
                            val name = named("Batch2-Name") as TextField
                            name.setProgrammaticChangeEvents(true); name.text = "Golden test"
                            screenshot("golden-editor.png")
                            click(named("Batch2-Apply")); phase++
                        }
                        7 -> if (ready() && countBundles() == 1) {
                            val info = game.gameInfo!!
                            check(info.version.number == 1000008)
                            val human = info.getCurrentPlayerCivilization()
                            val warrior = human.units.getCivUnits().first { it.name == "Warrior" }
                            check(!warrior.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            human.goldenAges.turnsLeftForCurrentGoldenAge = 3
                            check(warrior.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            check(warrior.getMaxMovement() == 4)
                            human.goldenAges.turnsLeftForCurrentGoldenAge = 0
                            check(!warrior.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            check(warrior.getMaxMovement() == 2)
                            openBundles(); click(named("Batch2-Edit-" + info.quickTweaks!!.abilityRules.keys.single())); phase++
                        }
                        8 -> { click(named("Batch2-DeleteEffect-2")); click(named("Batch2-Apply")); phase++ }
                        9 -> if (ready() && game.gameInfo!!.quickTweaks!!.abilityRules.values.single().effects.size == 2) {
                            click(named("QuickTweaks-Home-Edits"))
                            (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 6
                            val rule = game.gameInfo!!.quickTweaks!!.abilityRules.values.single()
                            click(named("QuickTweaks-Edit-AbilityRule/" + rule.id)); phase++
                        }
                        10 -> {
                            (named("Batch2-State") as SelectBox<String>).selected = "Always"
                            (named("Batch2-Scope") as SelectBox<String>).selected = "All nations"
                            click(named("Batch2-Apply")); phase++
                        }
                        11 -> if (ready() && game.gameInfo!!.quickTweaks!!.abilityRules.values.single().scope == "all") {
                            val enemy = game.gameInfo!!.civilizations.first { it.civName == "Greece" }.units.getCivUnits().first { it.name == "Warrior" }
                            check(enemy.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            check(enemy.getMaxMovement() == 4)
                            openBundles(); click(named("Batch2-New")); phase++
                        }
                        12 -> {
                            val name = named("Batch2-Name") as TextField
                            name.setProgrammaticChangeEvents(true); name.text = "Borrow Scout trait"
                            click(named("Batch2-Borrow")); phase++
                        }
                        13 -> {
                            (named("Batch2-SourceKind") as SelectBox<String>).selected = "Unit"
                            (named("Batch2-SourceName") as SelectBox<String>).selected = "Scout"
                            click(named("Batch2-Choose-Ignores terrain cost"))
                            screenshot("borrow-scout.png")
                            click(named("Batch2-AddSelected")); phase++
                        }
                        14 -> { click(named("Batch2-Apply")); phase++ }
                        15 -> if (ready() && countBundles() == 2) {
                            val info = game.gameInfo!!
                            check(info.getCurrentPlayerCivilization().units.getCivUnits().first { it.name == "Warrior" }.cache.ignoresTerrainCost)
                            check(!info.civilizations.first { it.civName == "Greece" }.units.getCivUnits().first { it.name == "Warrior" }.cache.ignoresTerrainCost)
                            click(named("QuickTweaks-Home-Edits")); click(button("Save as preset")); phase++
                        }
                        16 -> { setName("Batch 2 smoke"); click(button("Save name")); phase++ }
                        17 -> {
                            check(store().list().single().preset!!.formatVersion == 3)
                            click(button("Reset all edits")); click(button("Reset all")); phase++
                        }
                        18 -> if (ready() && countBundles() == 0) {
                            check(!game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits().first { it.name == "Warrior" }.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            click(named("QuickTweaks-Home-Presets")); click(named("QuickTweaks-Preview-Batch 2 smoke")); phase++
                        }
                        19 -> { screenshot("preset-preview.png"); click(button("Apply selected")); phase++ }
                        20 -> if (ready() && countBundles() == 2) {
                            check(game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits().first { it.name == "Warrior" }.getMaxMovement() == 4)
                            val rule = game.gameInfo!!.quickTweaks!!.abilityRules.values.first { it.name == "Borrow Scout trait" }
                            click(named("QuickTweaks-Home-Edits")); click(named("QuickTweaks-Reset-AbilityRule/" + rule.id)); click(button("Reset entry")); phase++
                        }
                        21 -> if (ready() && countBundles() == 1) {
                            check(!game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits().first { it.name == "Warrior" }.cache.ignoresTerrainCost)
                            openBundles(); click(named("Batch2-New")); phase++
                        }
                        22 -> {
                            (named("Batch2-Kind") as SelectBox<String>).selected = "Nation"
                            (named("Batch2-Target") as SelectBox<String>).selected = "Rome"
                            (named("Batch2-State") as SelectBox<String>).selected = "At peace"
                            click(named("Batch2-Borrow")); phase++
                        }
                        23 -> { click(named("Batch2-Choose-[20]% [Science]")); click(named("Batch2-AddSelected")); phase++ }
                        24 -> { click(named("Batch2-Apply")); phase++ }
                        25 -> if (ready() && countBundles() == 2) {
                            check(game.gameInfo!!.getCurrentPlayerCivilization().getMatchingUniques(com.unciv.models.ruleset.unique.UniqueType.StatPercentBonus).any { it.params == listOf("20", "Science") })
                            val folder = QuickTweaksSaveRetention.saveFolder(game.files)
                            check(folder.child("Manual Batch 2 save").readString() == "keep manual")
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)")) } <= 5)
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)")) } <= 5)
                            check(folder.list().none { it.name().endsWith(".tmp") })
                            check(game.files.getLocalFile("presets").list().none { it.name().endsWith(".tmp") })
                            screenshot("final-home.png")
                            output.child("result.txt").writeString("PASS: ability hub; Golden Age template; combining effects; numeric effect editor; live condition changes; edit/remove individual effects; overview edit/reset; all-nation scope; borrowing Scout trait from loaded content; named format-3 bundle preset; reset and restore without duplicate bonuses; nation target and peace condition; existing manual save protected; bounded automatic histories; no temporary files.", false)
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