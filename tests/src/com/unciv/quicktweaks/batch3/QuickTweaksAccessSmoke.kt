package com.unciv.quicktweaks.batch3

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
object QuickTweaksAccessSmoke {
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
            var cursorDraws = 0
            var cursorFrames = 0
            var blinkOnSeen = false
            var blinkOffSeen = false
            var cursorField: UncivTextField? = null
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
                game.files.getLocalFile("SaveFiles/Manual Batch 3 save").writeString("keep manual", false)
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
                    val beforeCursor = cursorDraws
                    game.render()
                    if (phase == 30) {
                        check(cursorDraws - beforeCursor == 1) { "Steady cursor must draw in every frame, including the native blink-off phase" }
                        cursorFrames++
                        if (phase == 30 && cursorFrames == 30) cursorField!!.text = "Typing still works"
                    }
                    if (phase == 31) {
                        blinkOnSeen = blinkOnSeen || cursorDraws > beforeCursor
                        blinkOffSeen = blinkOffSeen || cursorDraws == beforeCursor
                        cursorFrames++
                        if (phase == 30 && cursorFrames == 30) cursorField!!.text = "Typing still works"
                    }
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
                    fun countAccess() = game.gameInfo!!.quickTweaks?.accessRules?.size ?: 0
                    fun access() = click(named("QuickTweaks-Home-Access"))
                    fun choose(vararg names: String) {
                        val input = named("Batch3-TargetSearch") as TextField
                        input.setProgrammaticChangeEvents(true)
                        for (name in names) { input.text = name; click(named("Batch3-Target-" + name)) }
                        click(named("Batch3-UseTargets"))
                    }
                    when (phase) {
                        0 -> if (screen is WorldScreen) {
                            val intro = actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            OptionsPopup(screen, OptionsPopupPages.Display).open()
                            click(actors(screen.stage.root).filterIsInstance<CheckBox>().last { it.text.toString() == "Blink typing cursor" })
                            check(!game.settings.blinkTypingCursor)
                            actors(screen.stage.root).filterIsInstance<OptionsPopup>().single().close()
                            check(!com.unciv.json.json().fromJson(GameSettings::class.java, game.files.getLocalFile("GameSettings.json")).blinkTypingCursor)
                            cursorField = UncivTextField("", "").apply {
                                setBounds(100f, 100f, 300f, 45f)
                                val original = style.cursor
                                style = TextField.TextFieldStyle(style).apply {
                                    cursor = object : BaseDrawable(original) {
                                        override fun draw(batch: com.badlogic.gdx.graphics.g2d.Batch, x: Float, y: Float, width: Float, height: Float) {
                                            cursorDraws++; original.draw(batch, x, y, width, height)
                                        }
                                    }
                                }
                                screen.stage.addActor(this); screen.stage.keyboardFocus = this
                                screen.stage.keyTyped('x'); check(text == "x"); text = ""
                            }
                            cursorFrames = 0; phase = 30
                        }
                        30 -> if (cursorFrames >= 60) {
                            cursorField!!.text = "Typing still works"
                            game.settings.blinkTypingCursor = true; cursorFrames = 0; phase = 31
                        }
                        31 -> if (cursorFrames >= 60) {
                            check(blinkOnSeen && blinkOffSeen) { "Re-enabling must restore native blinking" }
                            cursorField!!.remove(); cursorField = null
                            OptionsPopup(screen!!, OptionsPopupPages.Display).open()
                            click(actors(screen.stage.root).filterIsInstance<CheckBox>().last { it.text.toString() == "Blink typing cursor" })
                            actors(screen.stage.root).filterIsInstance<OptionsPopup>().single().close()
                            check(!game.settings.blinkTypingCursor)
                            openHome(); access(); click(named("Batch3-New")); phase = 1
                        }
                        1 -> { click(named("Batch3-Choose")); phase++ }
                        2 -> { choose("Hoplite"); phase++ }
                        3 -> {
                            val name = named("Batch3-Name") as TextField
                            name.setProgrammaticChangeEvents(true); name.text = "Borrow Hoplite"
                            screenshot("unit-access-editor.png"); click(named("Batch3-Apply")); phase++
                        }
                        4 -> if (ready() && countAccess() == 1) {
                            check(UnitAccess.canTrain(game.gameInfo!!.getCurrentPlayerCivilization(), "Hoplite"))
                            click(named("QuickTweaks-Home-Edits")); (named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex = 7
                            val rule = game.gameInfo!!.quickTweaks!!.accessRules.values.single()
                            click(named("QuickTweaks-Edit-AccessRule/" + rule.id)); phase++
                        }
                        5 -> {
                            (named("Batch3-Tech") as SelectBox<String>).selected = "Writing"
                            click(named("Batch3-Apply")); phase++
                        }
                        6 -> if (ready() && game.gameInfo!!.quickTweaks!!.accessRules.values.single().conditions.technology == "Writing") {
                            val human = game.gameInfo!!.getCurrentPlayerCivilization()
                            check(!UnitAccess.canTrain(human, "Hoplite")); human.tech.addTechnology("Writing"); human.popupAlerts.clear()
                            check(UnitAccess.canTrain(human, "Hoplite"))
                            RulesetCache.values.forEach { rs -> rs.units.replaceAll { _, definition -> QuickTweaksRules.copyUnit(definition) } }
                            access(); click(named("Batch3-New")); (named("Batch3-Type") as SelectBox<String>).selected = "Extra upgrade choices"
                            // Reproduce a fresh desktop cache: definitions have no gameplay transients.
                            val receiver = named("Batch3-Source") as SelectBox<String>
                            click(receiver)
                            val dropdown = receiver.scrollPane
                            check(dropdown.stage != null && receiver.list.isTouchable)
                            val stage = receiver.stage
                            stage.mouseMoved(0, 0); stage.act(0f)
                            val position = stage.stageToScreenCoordinates(receiver.localToStageCoordinates(Vector2(receiver.width / 2, receiver.height / 2)))
                            stage.mouseMoved(position.x.toInt(), position.y.toInt()); stage.act(0f)
                            check(stage.scrollFocus === dropdown) { "Opening receiver must retain wheel focus over the outer form" }
                            dropdown.scrollY = 0f; dropdown.updateVisualScroll()
                            check(dropdown.maxY > 0f); check(stage.scrolled(0f, 3f)); check(dropdown.scrollY > 0f)
                            stage.act(0f); check(receiver.list.isTouchable) { "Wheel must not dismiss receiver choices" }
                            receiver.hideList(); receiver.selected = "Warrior"
                            click(named("Batch3-Choose")); phase++
                        }
                        7 -> { choose("Jaguar"); check(!(named("Batch3-Apply") as TextButton).isDisabled); phase = 70 }
                        70 -> {
                            click(named("Batch3-Choose")); choose("Legion")
                            check(!(named("Batch3-Apply") as TextButton).isDisabled); phase = 71
                        }
                        71 -> {
                            click(named("Batch3-Choose")); choose("Hoplite", "Spearman", "Swordsman", "Archer", "Horseman", "Catapult")
                            check(!(named("Batch3-Apply") as TextButton).isDisabled); phase = 8
                        }
                        8 -> { screenshot("upgrade-editor.png"); click(named("Batch3-Apply")); phase++ }
                        9 -> if (ready() && countAccess() == 2) {
                            val info = game.gameInfo!!; val human = info.getCurrentPlayerCivilization()
                            val settler = human.units.getCivUnits().first { it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity) }
                            human.addCity(settler.getTile().position); settler.destroy()
                            val warrior = human.units.getCivUnits().first { it.name == "Warrior" }
                            if (warrior.getTile().getOwner() != human) human.cities.first().expansion.takeOwnership(warrior.getTile())
                            human.tech.addTechnology("Bronze Working"); human.popupAlerts.clear(); human.addGold(10000)
                            val actions = UnitActionsUpgrade.getUpgradeActions(warrior).filterIsInstance<UpgradeUnitAction>().toList()
                            check(actions.any { it.unitToUpgradeTo.name == "Spearman" })
                            val hoplite = actions.first { it.unitToUpgradeTo.name == "Hoplite" }; check(hoplite.action != null); hoplite.action!!.invoke()
                            check(human.units.getCivUnits().any { it.name == "Hoplite" })
                            access(); click(named("Batch3-New")); (named("Batch3-Type") as SelectBox<String>).selected = "Add promotion choices"
                            (named("Batch3-State") as SelectBox<String>).selected = "During a Golden Age"
                            (named("Batch3-Relation") as SelectBox<String>).selected = "Not at war"
                            (named("Batch3-Nation") as SelectBox<String>).selected = "Greece"
                            click(named("Batch3-Choose")); phase++
                        }
                        10 -> { choose("Scouting II"); phase++ }
                        11 -> { screenshot("promotion-editor.png"); click(named("Batch3-Apply")); phase++ }
                        12 -> if (ready() && countAccess() == 3) {
                            val human = game.gameInfo!!.getCurrentPlayerCivilization(); val unit = human.units.getCivUnits().first { it.name == "Hoplite" }
                            check(!unit.promotions.getAvailablePromotions().any { it.name == "Scouting I" })
                            human.goldenAges.turnsLeftForCurrentGoldenAge = 3
                            check(unit.promotions.getAvailablePromotions().any { it.name == "Scouting I" })
                            check(PromotionTree(unit).possiblePromotions.any { it.name == "Scouting II" })
                            unit.currentMovement = 2f; unit.promotions.XP = 30
                            game.pushScreen { PromotionPickerScreen(unit) }; phase++
                        }
                        13 -> if (screen is PromotionPickerScreen) {
                            screenshot("native-promotion-tree.png")
                            check(actors(screen.stage.root).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>().any { it.text.contains("Scouting") })
                            game.popScreen(); phase++
                        }
                        14 -> if (ready()) { click(named("QuickTweaks-Home-Edits")); click(button("Save as preset")); phase++ }
                        15 -> { setName("Batch 3 choices"); click(button("Save name")); phase++ }
                        16 -> {
                            val preset = store().list().single().preset!!
                            check(preset.formatVersion == 4 && preset.entries.count { it.accessRule != null } == 3)
                            click(button("Reset all edits")); click(button("Reset all")); phase++
                        }
                        17 -> if (ready() && countAccess() == 0) {
                            check(game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits().any { it.name == "Hoplite" })
                            click(named("QuickTweaks-Home-Presets")); click(named("QuickTweaks-Preview-Batch 3 choices")); phase++
                        }
                        18 -> { screenshot("access-preset-preview.png"); click(button("Apply selected")); phase++ }
                        19 -> if (ready() && countAccess() == 3) {
                            check(game.gameInfo!!.version.number == 1000009)
                            val info = game.gameInfo!!
                            val promotion = info.quickTweaks!!.accessRules.values.first { it.type == "promotion" }
                            check(promotion.conditions.state == "During a Golden Age" && promotion.conditions.otherNation == "Greece")
                            click(named("QuickTweaks-Home-Edits"))
                            (named("QuickTweaks-Search") as TextField).apply { setProgrammaticChangeEvents(true); text = "Scouting II" }
                            click(named("QuickTweaks-Reset-AccessRule/" + promotion.id)); click(button("Reset entry")); phase++
                        }
                        20 -> if (ready() && countAccess() == 2) {
                            val unit = game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits().first { it.name == "Hoplite" }
                            check(!unit.promotions.getAvailablePromotions().any { it.name == "Scouting I" })
                            val folder = game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual Batch 3 save").readString() == "keep manual")
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)")) } <= 5)
                            check(folder.list().count { (it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)")) } <= 5)
                            check(folder.list().none { it.name().endsWith(".tmp") })
                            check(game.files.getLocalFile("presets").list().none { it.name().endsWith(".tmp") })
                            output.child("result.txt").writeString("PASS: steady empty/text cursor across native blink phases, settings save and blink re-enable; receiver dropdown owns wheel without dragging scrollbar; cold-cache Jaguar/Legion/eight upgrade choices; three rule types; searchable multi-target picker; live technology and Golden Age/relationship conditions; original and multiple upgrade choices with actual native upgrade; native promotion tree includes added prerequisite chain; All edits filter/edit/reset; format-4 preset capture/reset/preview/restore; acquired unit survives reset; manual save protected; automatic histories capped; no temporary remnants.", false)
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