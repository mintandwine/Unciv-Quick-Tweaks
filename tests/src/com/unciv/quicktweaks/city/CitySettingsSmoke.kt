package com.unciv.quicktweaks.city
import com.unciv.quicktweaks.datch2.*
import com.unciv.ui.screens.cityscreen.CityScreen
import com.unciv.quicktweaks.catch2.*
import com.unciv.quicktweaks.catch3.*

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
import com.unciv.logic.map.HexCoord
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork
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
import com.unciv.ui.images.IconTextButton
import com.unciv.utils.Concurrency
import com.unciv.utils.Display
import com.unciv.utils.PlatformDisplay
import com.unciv.utils.withGLContext
import kotlin.system.exitProcess

object CitySettingsSmoke {
    @JvmStatic fun main(args:Array<String>){
        val output=FileHandle(args.first()).apply {mkdirs()}
        var success=false
        val config=Lwjgl3ApplicationConfiguration().apply {
            setWindowedMode(1100,800);setInitialVisible(false);disableAudio(true);setForegroundFPS(30)
        }
        Lwjgl3Application(object:ApplicationAdapter(){
            val game=UncivGame()
            var phase=0;var frames=0;var ids=setOf<Int>()
            val started=System.currentTimeMillis()
            override fun create(){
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
                game.files.getLocalFile("SaveFiles/Manual City settings test save").writeString("keep manual", false)
                game.musicController = MusicController()
                game.onlineMultiplayer = Multiplayer()
                RulesetCache.loadRulesets(noMods = true)
                ImageGetter.resetAtlases()
                ImageGetter.reloadImages()
                TileSetCache.loadTileSetConfigs()
                SkinCache.loadSkinConfigs()
                BaseScreen.setSkin()
                game.pushScreen { GameStartScreen() }
                if (args.getOrNull(1) == "--happiness") {
                    phase = 160
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--religious") {
                    phase = 150
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--governor") {
                    phase = 140
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--ai-preferences") {
                    phase = 180
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--story-templates") {
                    phase = 170
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--stories") {
                    phase = 130
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--redeploy") {
                    phase = 120
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else if (args.getOrNull(1) == "--shoreline") {
                    phase = 110
                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                    Concurrency.run { game.loadGame(loaded) }
                } else Concurrency.run {game.loadGame(CitySettingsFixtures.create())}
            }
            fun actors(actor:Actor):Sequence<Actor> = sequence {
                yield(actor);if(actor is Group)for(child in actor.children)yieldAll(actors(child))
            }
            fun click(actor: Actor) {
                actor.stage.act(0f)
                actor.stage.draw()
                check(!(actor is TextButton && actor.isDisabled)) { "Disabled: $actor" }
                var parent = actor.parent
                // Nested content must also be brought inside every outer viewport before input.
                while (parent != null) {
                    if (parent is ScrollPane && parent !is com.unciv.ui.components.widgets.ZoomableScrollPane) {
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

            fun named(id:String)=actors(game.getScreen()!!.stage.root).last {it.name==id}
            fun button(text:String)=actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>().last {it.text.toString()==text}
            fun present(id:String)=actors(game.getScreen()!!.stage.root).any {it.name==id}
            fun select(id:String,text:String){(named(id) as SelectBox<String>).selected=text}
            fun home(){click(named("QuickTweaks-BackHome"))}
            fun back(){click(named("QuickTweaks-BackPrevious"))}
            fun city()=game.gameInfo!!.getCurrentPlayerCivilization().cities.first()
            fun store()=QuickTweaksPresetStore(game.files.getLocalFile("presets"))
            var firstId="";var secondId=""
            val terrainDemo = args.size >= 3
            var demoTurn = 0
            var shorelineTarget = HexCoord.Zero
            fun unitAction(title: String) = actors(game.getScreen()!!.stage.root)
                .filterIsInstance<IconTextButton>().firstOrNull { it.label.text.toString() == title }
            val demoCases = listOf(
                "A - Timed Forest" to "Plant Forest (2 turns)",
                "B - Land conversion" to "Change to Plains (2 turns)",
                "C - Water conversion" to "Change to Canal (2 turns)"
            )
            fun demoUnit(label: String) = game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits()
                .single { it.instanceName == label }
            fun selectDemoUnit(label: String) {
                val world = game.getScreen() as WorldScreen
                val unit = demoUnit(label)
                world.mapHolder.setCenterPosition(unit.currentTile.position, immediately = true, forceSelectUnit = unit)
                world.shouldUpdate = true
            }
            fun destination(id:String)=Deployment.destination(CitySettings.find(game.gameInfo!!,id)!!,game.gameInfo!!.ruleset.units.getValue("Warrior"))
            override fun render(){
                try{
                    game.render()
                    check(game.getScreen() !is com.unciv.ui.crashhandling.CrashScreen)
                    check(System.currentTimeMillis()-started<180000) {"Timeout at "+phase}
                    if(++frames%24!=0)return
                    output.child("progress.txt").writeString("phase="+phase,false)
                    when(phase){
                        0 -> if(game.getScreen() is WorldScreen){
                            val intro=actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>().lastOrNull {it.text.toString()=="Let's begin!"}
                            if(intro!=null){click(intro);return}
                            val cities=game.gameInfo!!.getCurrentPlayerCivilization().cities.toList()
                            firstId=cities[0].id;secondId=cities[1].id
                            CityQuickTweaks.host(game.getScreen()!!,game.gameInfo!!,firstId);phase=10
                        }
                        10 -> if(game.getScreen() is CityScreen){
                            click(named("CityQuickTweaks-Open"))
                            check(present("CityQuickTweaks-Home"))
                            check(game.gameInfo!!.quickTweaks!!.deployment==null)
                            screenshot("city-settings-inactive.png")
                            click(named("CityQuickTweaks-Deployment"))
                            check((named("CityDeployment-ChooseTile") as TextButton).isDisabled)
                            select("CityDeployment-Distance","Farthest first")
                            click(named("CityDeployment-Apply"));phase=1
                        }
                        1 -> if(present("CityQuickTweaks-Home")){
                            check(game.getScreen() is CityScreen)
                            val g=game.gameInfo!!
                            check(g.quickTweaks!!.deployment==null && g.quickTweaks!!.citySettings.size==1)
                            check(destination(firstId)==null)
                            click(named("CityQuickTweaks-General"))
                            (named("Datch2-Enabled") as CheckBox).isChecked=true
                            select("Datch2-Camps","Citadel + Fort")
                            click(named("Datch2-Apply"));phase++
                        }
                        2 -> if(present("CityQuickTweaks-Home") && game.gameInfo!!.quickTweaks!!.deployment!=null){
                            val g=game.gameInfo!!
                            check(destination(firstId)!!.improvement=="Fort")
                            check(destination(secondId)!!.improvement=="Citadel")
                            val c = CitySettings.find(g, firstId)!!
                            val citadel = c.getTiles().first { it.improvement == "Citadel" }
                            click(named("CityQuickTweaks-Deployment"))
                            click(named("CityDeployment-ChooseTile"))
                            check(present("CityDeployment-TilePicker"))
                            check((named("CityDeployment-TileUse") as TextButton).isDisabled)
                            click(named("CityDeployment-Tile" + citadel.position.toPrettyString()))
                            check(!(named("CityDeployment-TileUse") as TextButton).isDisabled)
                            screenshot("preferred-tile-picker.png")
                            click(named("CityDeployment-TileCancel"))
                            check((named("CityDeployment-ClearTile") as TextButton).isDisabled)
                            phase = 22
                        }
                        22 -> if (present("CityDeployment-Editor")) {
                            val city = CitySettings.find(game.gameInfo!!, firstId)!!
                            val citadel = city.getTiles().first { it.improvement == "Citadel" }
                            click(named("CityDeployment-ChooseTile"))
                            click(named("CityDeployment-Tile" + citadel.position.toPrettyString()))
                            click(named("CityDeployment-TileUse"))
                            check(!present("CityDeployment-TilePicker"))
                            check(destination(firstId)!!.improvement=="Fort")
                            click(named("CityDeployment-Apply"))
                            phase = 21
                        }
                        21 -> if(present("CityQuickTweaks-Home")){
                            val g = game.gameInfo!!
                            val c = CitySettings.find(g, firstId)!!
                            check(g.version.number == 1000024)
                            check(destination(firstId)!!.improvement == "Citadel")
                            check(destination(secondId)!!.improvement == "Citadel")
                            check(c.cityConstructions.purchaseConstruction("Warrior", -1, false))
                            check(destination(firstId)!!.improvement == "Fort")
                            click(named("CityQuickTweaks-BackCity"))
                            CityQuickTweaks.host(game.getScreen()!!,g,secondId);phase=20
                        }
                        20 -> if(game.getScreen() is CityScreen){
                            click(named("CityQuickTweaks-Open"))
                            click(named("CityQuickTweaks-Deployment"))
                            select("CityDeployment-Priority","City center first")
                            // The General link must preserve this unsaved City choice across a reload.
                            click(named("CityDeployment-General"))
                            select("Datch2-Order","Farthest first")
                            click(named("Datch2-Apply"));phase=3
                        }
                        3 -> if(present("CityDeployment-Editor")){
                            check((named("CityDeployment-Priority") as SelectBox<*>).selected=="City center first")
                            check((named("CityDeployment-Distance") as SelectBox<*>).selected=="Inherit general setting")
                            screenshot("city-deployment-editor.png")
                            click(named("CityDeployment-Apply"));phase++
                        }
                        4 -> if(present("CityQuickTweaks-Home")){
                            val g=game.gameInfo!!;val c=CitySettings.find(g,secondId)!!
                            check(!Deployment.effective(c)!!.campsFirst && Deployment.effective(c)!!.farthestFirst)
                            check(c.cityConstructions.purchaseConstruction("Warrior",-1,false))
                            check(c.getCenterTile().militaryUnit?.name=="Warrior")
                            ids=c.civ.units.getCivUnits().map {it.id}.toSet()
                            home();click(named("QuickTweaks-Home-Edits"));select("QuickTweaks-Filter","City settings")
                            click(named("QuickTweaks-Edit-CitySettings/"+firstId));phase=40
                        }
                        40 -> if(present("CityDeployment-Editor")){
                            val g=game.gameInfo!!
                            back()
                            check(present("QuickTweaks-Overview"))
                            check((named("QuickTweaks-Filter") as SelectBox<*>).selected=="City settings")
                            home()
                            click(named("QuickTweaks-Home-Rules"))
                            click(named("Datch3-Canal"))
                            click(named("Datch3-Only-Fort"))
                            select("Datch3-Scope", "All nations")
                            screenshot("canal-editor.png")
                            click(named("Batch1-Apply"))
                            phase = 41
                        }
                        41 -> if (present("Batch1-Rules") && game.gameInfo!!.version.number == 1000025) {
                            val g = game.gameInfo!!
                            check(g.quickTweaks!!.tileRules.getValue("canal-passage").allowed == listOf("Fort"))
                            click(named("Datch3-Plant"))
                            check((named("Datch3-Planters") as SelectBox<*>).selected == "Workers")
                            check((named("Batch1-Allow-Forest") as CheckBox).isChecked)
                            check((named("Batch1-Allow-Jungle") as CheckBox).isChecked)
                            (named("Batch1-Allow-Marsh") as CheckBox).isChecked = true
                            screenshot("planting-editor.png")
                            if (terrainDemo) select("Datch3-WorkTime", "2 turns")
                            click(named("Batch1-Apply"));phase=42
                        }
                        42 -> if (present("Batch1-Rules") && game.gameInfo!!.version.number == if (terrainDemo) 1000027 else 1000026) {
                            if (terrainDemo) {
                                check(game.gameInfo!!.quickTweaks!!.tileRules.getValue("plant-features").workTurns == 2)
                                click(named("Datch3-Convert"))
                                check((named("Datch3-WorkTime") as SelectBox<*>).selected == "Instant")
                                check((named("Batch1-Allow-Plains") as CheckBox).isChecked)
                                click(named("Batch1-Apply"));phase=43
                            } else phase=43
                        }
                        43 -> if (present("Batch1-Rules") &&
                            (!terrainDemo || game.gameInfo!!.quickTweaks?.tileRules?.containsKey("change-base-terrain") == true)
                        ) {
                            val g = game.gameInfo!!
                            check(g.quickTweaks!!.tileRules.getValue("plant-features").allowed == listOf("Forest", "Jungle", "Marsh"))
                            back()
                            check(present("QuickTweaks-Home"))
                            click(named("QuickTweaks-Home-Edits"))
                            click(button("Save as preset"))
                            (named("QuickTweaks-PresetName") as TextField).text="City mixed"
                            click(button("Save name"))
                            val preset=store().list().single().preset!!
                            if (terrainDemo) {
                                check(preset.formatVersion == 22 && preset.entries.size == 7)
                                check(preset.entries.any { it.tileRule?.workTurns == 2 })
                            } else check(preset.formatVersion == 21 && preset.entries.size == 6)
                            check(preset.entries.any { it.citySetting?.deploymentOrder?.preferredTile != null })
                            check(QuickTweaksCatalog.preview(g,preset).all {it.problem==null})
                            home();click(named("QuickTweaks-Home-Presets"))
                            click(named("QuickTweaks-Preview-City mixed"));click(button("Apply selected"));phase=5
                        }
                        5 -> if(present("QuickTweaks-Presets")){
                            check(game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits().map {it.id}.toSet()==ids)
                            home();click(named("QuickTweaks-Home-Edits"));select("QuickTweaks-Filter","City settings")
                            click(named("QuickTweaks-Explain-CitySettings/"+firstId))
                            check(present("Zatch1-Rules"));back()
                            click(named("QuickTweaks-Edit-CitySettings/"+firstId));phase=50
                        }
                        50 -> if(present("CityDeployment-Editor")){
                            check(!(named("CityDeployment-ClearTile") as TextButton).isDisabled)
                            click(named("CityDeployment-ClearTile"))
                            select("CityDeployment-Priority","Inherit general setting")
                            select("CityDeployment-Distance","Inherit general setting")
                            click(named("CityDeployment-Apply"));phase=6
                        }
                        6 -> if(present("QuickTweaks-Overview")){
                            val g=game.gameInfo!!
                            check(!g.quickTweaks!!.citySettings.containsKey(firstId))
                            check(g.quickTweaks!!.citySettings.containsKey(secondId))
                            check((named("QuickTweaks-Filter") as SelectBox<*>).selected=="City settings")
                            home();click(named("QuickTweaks-Home-Deployment"))
                            (named("Datch2-Enabled") as CheckBox).isChecked=false
                            click(named("Datch2-Apply"));phase++
                        }
                        7 -> if(present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks!!.deployment==null){
                            check(game.gameInfo!!.quickTweaks!!.citySettings.size==1)
                            output.child("inactive-city-settings").writeString(UncivFiles.gameInfoToString(game.gameInfo!!),false)
                            game.getScreen()!!.stage.actors.toList().filter {it.name=="QuickTweaks-Home"}.forEach {it.remove()}
                            // Enter through the actual persistent City button, including while disabled globally.
                            CityQuickTweaks.host(game.getScreen()!!,game.gameInfo!!,secondId);phase=70
                        }
                        70 -> if(game.getScreen() is CityScreen){
                            click(named("CityQuickTweaks-Open"));check(destination(secondId)==null)
                            home();click(named("QuickTweaks-Home-Edits"))
                            click(button("Reset all edits"));click(button("Reset all"));phase=8
                        }
                        8 -> if(present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.hasChanges()!=true){
                            val folder=game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual City settings test save").readString()=="keep manual")
                            val owned=folder.list().filter {it.name() in game.settings.quickTweaksAutomaticSaves}
                            check(owned.count {!it.name().endsWith(" (backup)")}<=5)
                            check(owned.count {it.name().endsWith(" (backup)")}<=5)
                            check(folder.list().none {it.name().endsWith(".tmp")})
                            output.child("result.txt").writeString("PASS: actual City button/hub; inactive storage and General link; per-City inheritance and native purchases; unsaved draft survives General apply; fresh City screen/parent navigation; All edits state/Edit/Explain; map select/cancel/apply/clear; preferred purchase and occupied fallback; canal menu and Fort shortcut; planting menu, parent and Back; mixed preset/apply; individual inheritance reset/all reset; manual sentinel and bounded5+5 saves; no tmp remnants.",false)
                            val demo = args.getOrNull(1)
                            if (demo == null) {
                                phase = 100
                            } else {
                                if (terrainDemo) {
                                    RulesetCache.loadRulesets()
                                    val loaded = game.files.loadGameFromFile(FileHandle(args[2]))
                                    demoTurn = loaded.turns
                                    Concurrency.run { game.loadGame(loaded) }
                                    phase = 90
                                } else {
                                    val loaded = game.files.loadGameFromFile(FileHandle(demo))
                                    Concurrency.run { game.loadGame(loaded) }
                                    phase = 81
                                }
                            }
                        }
                        81 -> if (game.getScreen() is WorldScreen &&
                            game.gameInfo!!.version.number == 1000026 &&
                            game.gameInfo!!.quickTweaks?.tileRules?.size == 1
                        ) {
                            val world = game.getScreen() as WorldScreen
                            val worker = game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits()
                                .single { it.instanceName == "A - Forest" }
                            world.mapHolder.setCenterPosition(worker.currentTile.position, immediately = true, forceSelectUnit = worker)
                            world.shouldUpdate = true
                            phase = 82
                        }
                        82 -> {
                            val stage = game.getScreen()!!.stage
                            val actions = actors(stage.root).filterIsInstance<IconTextButton>().toList()
                            val forest = actions.firstOrNull { it.label.text.toString() == "Plant Forest" }
                            if (forest == null) {
                                click(actions.single { it.label.text.toString() == "Show more" })
                                return
                            }
                            screenshot("planting-action.png")
                            click(forest)
                            val worker = game.gameInfo!!.getCurrentPlayerCivilization().units.getCivUnits()
                                .single { it.instanceName == "A - Forest" }
                            check(worker.currentTile.terrainFeatures == listOf("Hill", "Forest"))
                            check(worker.currentTile.improvement == "Fort" && !worker.hasMovement())
                            output.child("result.txt").writeString(" Demo opened in WorldScreen and Plant Forest button worked.",true)
                            success=true;Gdx.app.exit()
                        }
                        90 -> if (game.getScreen() is WorldScreen && game.gameInfo!!.version.number == 1000027) {
                            selectDemoUnit(demoCases[0].first)
                            phase = 91
                        }
                        in 91..93 -> {
                            val (label, title) = demoCases[phase - 91]
                            val actions = actors(game.getScreen()!!.stage.root).filterIsInstance<IconTextButton>().toList()
                            val order = actions.firstOrNull { it.label.text.toString() == title }
                            if (order == null) {
                                click(actions.single { it.label.text.toString() == "Show more" })
                                return
                            }
                            click(order)
                            check(demoUnit(label).terrainWork?.turnsLeft == 2)
                            if (phase < 93) selectDemoUnit(demoCases[phase - 90].first)
                            else (game.getScreen() as WorldScreen).nextTurn()
                            phase++
                        }
                        94 -> if (game.getScreen() is WorldScreen && game.gameInfo!!.turns == demoTurn + 1 &&
                            (game.getScreen() as WorldScreen).canChangeState
                        ) {
                            check(demoCases.all { demoUnit(it.first).terrainWork?.turnsLeft == 1 })
                            check("Forest" !in demoUnit(demoCases[0].first).currentTile.terrainFeatures)
                            check(demoUnit(demoCases[1].first).currentTile.baseTerrain == "Grassland")
                            check(demoUnit(demoCases[2].first).currentTile.baseTerrain == "Ocean")
                            (game.getScreen() as WorldScreen).nextTurn()
                            phase = 95
                        }
                        95 -> if (game.getScreen() is WorldScreen && game.gameInfo!!.turns == demoTurn + 2 &&
                            (game.getScreen() as WorldScreen).canChangeState
                        ) {
                            check(demoCases.all { demoUnit(it.first).terrainWork == null })
                            check("Forest" in demoUnit(demoCases[0].first).currentTile.terrainFeatures)
                            val land = demoUnit(demoCases[1].first).currentTile
                            check(land.baseTerrain == "Plains" && "Forest" in land.terrainFeatures && land.improvement == "Fort")
                            val water = demoUnit(demoCases[2].first).currentTile
                            check(water.baseTerrain == "Canal" && water.isOcean)
                            output.child("result.txt").writeString(" Opened the Fantasia demo and completed all three orders through two real game turns.", true)
                            success=true;Gdx.app.exit()
                        }
                        100 -> {
                            fun search(query: String) {
                                val field = named("Zatch2-Search") as TextField
                                click(field)
                                field.selectAll()
                                if (query.isEmpty()) field.stage.keyTyped('\b')
                                else for (character in query) field.stage.keyTyped(character)
                                check(field.text == query)
                            }
                            search("Shock II")
                            check(present("Zatch2-NoMatches") && !present("QuickTweaks-Home-Access"))
                            search("belief")
                            click(named("Zatch2-Original-Belief"))
                            check((named("Catch2-Kind") as SelectBox<*>).selected == "Beliefs")
                            back()
                            check((named("Zatch2-Search") as TextField).text == "belief")
                            search("autosave")
                            check(present("Zatch2-QuickTweaks-AutomaticSaves"))
                            search("continuous tile yields")
                            check(present("Zatch2-Catch5-Continuous"))
                            search("")
                            check(present("QuickTweaks-Home-Rules") && !present("Zatch2-Datch3-Plant"))
                            search("PLANT   TREE")
                            check(present("Zatch2-Datch3-Plant") && !present("QuickTweaks-Home-Rules"))
                            screenshot("quick-tweaks-search.png")
                            click(named("Zatch2-Datch3-Plant"))
                            check(present("Batch1-Editor") && present("Batch1-Allow-Forest"))
                            back()
                            check((named("Zatch2-Search") as TextField).text == "PLANT   TREE")
                            click(named("Zatch2-Datch3-Plant"))
                            select("Datch3-WorkTime", "2 turns")
                            click(named("Batch1-Apply"))
                            phase = 101
                        }
                        101 -> if (present("Zatch2-Search") && game.gameInfo!!.version.number == 1000027) {
                            check((named("Zatch2-Search") as TextField).text == "PLANT   TREE")
                            check(game.gameInfo!!.quickTweaks?.tileRules?.get("plant-features")?.workTurns == 2)
                            click(named("Zatch2-Datch3-Plant"))
                            check((named("Datch3-WorkTime") as SelectBox<*>).selected == "2 turns")
                            home()
                            check((named("Zatch2-Search") as TextField).text.isEmpty())
                            output.child("result.txt").writeString(
                                " Menu search filters headings, excludes named content, opens a tile editor and a category, and restores the query after Back and Apply.", true
                            )
                            success=true;Gdx.app.exit()
                        }
                        160 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val world = game.getScreen() as WorldScreen
                            com.unciv.quicktweaks.navigation.QuickTweaksHomePopup(world, "Happiness Victory").open()
                            click(named("QuickTweaks-Home-HappinessVictory"))
                            check(present("Datch6-Happiness"))
                            click(button("Back to previous"))
                            click(button("Back to game"))
                            game.pushScreen { com.unciv.ui.screens.victoryscreen.VictoryScreen(world) }
                            phase = 161
                        }
                        161 -> if (game.getScreen() is com.unciv.ui.screens.victoryscreen.VictoryScreen) {
                            val pager = actors(game.getScreen()!!.stage.root)
                                .filterIsInstance<com.unciv.ui.components.widgets.TabbedPager>().first()
                            check(pager.getPageIndex("Our status") >= 0)
                            val labels = actors(pager).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>()
                                .map { it.text.toString() }.toList()
                            check(game.gameInfo!!.gameParameters.victoryTypes.any { type -> labels.any { it.contains(type) } })
                            check(pager.selectPage("Religious"))
                            check(pager.selectPage("Happiness"))
                            check(game.gameInfo!!.victoryData == null)
                            game.popScreen()
                            phase = 162
                        }
                        162 -> if (game.getScreen() is WorldScreen) {
                            (game.getScreen() as WorldScreen).nextTurn()
                            phase = 163
                        }
                        163 -> if (game.getScreen() is com.unciv.ui.screens.victoryscreen.VictoryScreen) {
                            check(game.gameInfo!!.victoryData?.victoryType == "Happiness")
                            check(game.files.getLocalFile("SaveFiles/Manual City settings test save").readString() == "keep manual")
                            output.child("result.txt").writeString(
                                "PASS: Happiness settings, native victory columns and both custom tabs; Next turn triggered Happiness Victory.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        150 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val world = game.getScreen() as WorldScreen
                            com.unciv.quicktweaks.navigation.QuickTweaksHomePopup(world, "Religious Victory").open()
                            click(named("QuickTweaks-Home-ReligiousVictory"))
                            check(present("Datch6-Settings"))
                            click(button("Back to previous"))
                            click(button("Back to game"))
                            game.pushScreen { com.unciv.ui.screens.victoryscreen.VictoryScreen(world) }
                            phase = 151
                        }
                        151 -> if (game.getScreen() is com.unciv.ui.screens.victoryscreen.VictoryScreen) {
                            val pager = actors(game.getScreen()!!.stage.root)
                                .filterIsInstance<com.unciv.ui.components.widgets.TabbedPager>().first()
                            check(pager.selectPage("Religious"))
                            check(game.gameInfo!!.victoryData == null)
                            game.popScreen()
                            phase = 152
                        }
                        152 -> if (game.getScreen() is WorldScreen) {
                            selectDemoUnit("Final conversion")
                            phase = 153
                        }
                        153 -> {
                            val action = actors(game.getScreen()!!.stage.root).filterIsInstance<IconTextButton>()
                                .firstOrNull { it.label.text.toString().startsWith("Spread ") } ?: return
                            click(action)
                            phase = 154
                        }
                        154 -> if (game.getScreen() is com.unciv.ui.screens.victoryscreen.VictoryScreen) {
                            check(game.gameInfo!!.victoryData?.victoryType == "Religious")
                            check(game.files.getLocalFile("SaveFiles/Manual City settings test save").readString() == "keep manual")
                            output.child("result.txt").writeString(
                                "PASS: Quick Tweaks Religious Victory menu, Religious tab, native Spread action and victory screen.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        140 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val cities = game.gameInfo!!.getCurrentPlayerCivilization().cities.toList()
                            firstId = cities[0].id
                            secondId = cities[1].id
                            check(present("Governor-Science"))
                            com.unciv.quicktweaks.navigation.QuickTweaksHomePopup(game.getScreen() as WorldScreen).open()
                            click(named("QuickTweaks-Home-Governors"))
                            click(named("Datch5-Toggle"))
                            phase = 143
                        }
                        143 -> if (present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.governorsDisabled == true) {
                            check(!present("Governor-Science"))
                            click(named("QuickTweaks-Home-Governors"))
                            click(named("Datch5-Toggle"))
                            phase = 144
                        }
                        144 -> if (present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.governorsDisabled == false) {
                            check(present("Governor-Science"))
                            click(button("Back to game"))
                            CityQuickTweaks.host(game.getScreen()!!, game.gameInfo!!, secondId)
                            phase = 141
                        }
                        141 -> if (game.getScreen() is CityScreen) {
                            click(named("CityQuickTweaks-Open"))
                            click(named("CityQuickTweaks-Governor"))
                            select("Datch5-Role", "Engineer (+2 Production)")
                            click(named("Datch5-Apply"))
                            phase = 142
                        }
                        142 -> if (present("CityQuickTweaks-Home") &&
                            game.gameInfo!!.quickTweaks!!.citySettings[secondId]?.governor ==
                            com.unciv.quicktweaks.datch5.GovernorRole.Engineer) {
                            val info = game.gameInfo!!
                            val first = CitySettings.find(info, firstId)!!
                            val second = CitySettings.find(info, secondId)!!
                            check(CitySettings.record(first)?.governor == null)
                            check(CitySettings.record(first)?.deploymentOrder?.campsFirst == false)
                            check(second.cityStats.baseStatTree.children["Governor"]?.totalStats?.production == 2f)
                            val folder = game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual City settings test save").readString() == "keep manual")
                            check(folder.list().none { it.name().endsWith(".tmp") })
                            output.child("result.txt").writeString(
                                "PASS: campaign toggle hid and restored the map icon; City editor moved the appointment, returned to its City parent, showed +2 Production and preserved the manual save.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        180 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val world = game.getScreen() as WorldScreen
                            com.unciv.quicktweaks.navigation.QuickTweaksHomePopup(world, "AI preferences").open()
                            click(named("QuickTweaks-Home-AiPreferences"))
                            check(present("Eatch2-Preferences"))
                            val slider = named("Eatch2-RequestedLuxury") as TextField
                            check(slider.text == "3")
                            slider.text = "0"
                            click(named("Eatch2-ApplyPreferences"))
                            phase = 181
                        }
                        181 -> if (present("QuickTweaks-Home") &&
                            game.gameInfo!!.quickTweaks?.aiPreferences?.containsKey("RequestedLuxury") == false) {
                            check(game.gameInfo!!.quickTweaks!!.aiPreferences["Production"] == 150)
                            check(game.files.getLocalFile("SaveFiles/Manual City settings test save").readString() == "keep manual")
                            output.child("result.txt").writeString("PASS: AI preferences menu, fields, save and reload, and manual-save protection.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        170 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val world = game.getScreen() as WorldScreen
                            com.unciv.quicktweaks.navigation.QuickTweaksHomePopup(world, "Story popups").open()
                            click(named("QuickTweaks-Home-Stories"))
                            click(named("Eatch1-OpenTemplates"))
                            click(named("Eatch1-Template-Example"))
                            check((named("Catch3-Name") as TextField).text == "The first public ledger")
                            check((named("Catch3-Governor") as SelectBox<*>).selected == "Scholar")
                            check((named("Catch3-Source") as SelectBox<*>).selected == "Monument")
                            check((named("Catch3-Amount") as TextField).text == "25")
                            click(named("QuickTweaks-BackPrevious"))
                            click(named("Eatch1-Template-GoldenAgeAddress"))
                            (named("Eatch1-Text") as TextField).text = "The city opens the meeting to its builders."
                            click(named("Catch3-Apply"))
                            phase = 171
                        }
                        171 -> if (present("Eatch1-Templates") &&
                            game.gameInfo!!.quickTweaks!!.eventRules.values.any { it.name == "Golden Age address" }) {
                            click(named("QuickTweaks-BackHome"))
                            click(button("Back to game"))
                            val civ = game.gameInfo!!.getCurrentPlayerCivilization()
                            demoTurn = civ.getStatReserve(com.unciv.models.stats.Stat.Culture)
                            check(civ.cities.first().cityConstructions.purchaseConstruction("Monument", -1, false))
                            (game.getScreen() as WorldScreen).shouldUpdate = true
                            phase = 172
                        }
                        172 -> if (present("Eatch1-StoryAlert")) {
                            val popup = actors(named("Eatch1-StoryAlert"))
                                .filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>().toList()
                            check(popup.any { it.text.toString() == "The first public ledger" })
                            check(popup.any { it.text.toString().contains("Leave room underneath") })
                            val civ = game.gameInfo!!.getCurrentPlayerCivilization()
                            check(civ.getStatReserve(com.unciv.models.stats.Stat.Culture) == demoTurn + 25)
                            check(game.files.getLocalFile("SaveFiles/Manual City settings test save").readString() == "keep manual")
                            output.child("result.txt").writeString(
                                "PASS: example defaults, edited and saved a template, returned to templates, bought the Monument and displayed the Scholar story and reward.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        130 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val world = game.getScreen() as WorldScreen
                            world.stage.keyDown(Input.Keys.SHIFT_LEFT)
                            world.stage.keyUp(Input.Keys.SHIFT_LEFT)
                            click(named("QuickTweaks-Home-Stories"))
                            click(named("Eatch1-Edit-eatch1-founding-example"))
                            (named("Eatch1-Text") as com.badlogic.gdx.scenes.scene2d.ui.TextArea).text =
                                "A lantern marks the new square.\n\nThe courier will find us here."
                            click(named("Catch3-Apply"))
                            phase = 131
                        }
                        131 -> if (present("Eatch1-Menu") &&
                            game.gameInfo!!.quickTweaks!!.eventRules.getValue("eatch1-founding-example").storyText.startsWith("A lantern")) {
                            click(button("Back to Quick Tweaks"))
                            click(button("Back to game"))
                            selectDemoUnit("A - Found a city")
                            phase = 132
                        }
                        132 -> {
                            demoTurn = game.gameInfo!!.getCurrentPlayerCivilization().gold
                            val founding = actors(game.getScreen()!!.stage.root).filterIsInstance<IconTextButton>()
                                .first { it.label.text.toString().startsWith("Found city") }
                            click(founding)
                            phase = 133
                        }
                        133 -> if (present("Eatch1-StoryAlert")) {
                            val story = actors(named("Eatch1-StoryAlert")).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>()
                            check(story.any { it.text.toString().startsWith("A lantern") })
                            check(game.gameInfo!!.getCurrentPlayerCivilization().gold == demoTurn)
                            click(button("Continue"))
                            val world = game.getScreen() as WorldScreen
                            com.unciv.quicktweaks.eatch1.StoryChecks.defeat(world.gameInfo)
                            world.shouldUpdate = true
                            phase = 134
                        }
                        134 -> if (present("Eatch1-StoryAlert")) {
                            val story = actors(named("Eatch1-StoryAlert")).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>()
                            check(story.any { it.text.toString() == "The courier's purse" })
                            check(game.gameInfo!!.getCurrentPlayerCivilization().gold == demoTurn + 25)
                            click(button("Continue"))
                            output.child("result.txt").writeString("PASS: edited story text, founded a city, received a linked Gold reward and both popups.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        120 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val world = game.getScreen() as WorldScreen
                            val unit = demoUnit("A - Redeploy")
                            check(com.unciv.quicktweaks.datch4.Redeployment.destinations(unit).isEmpty())
                            val ruleEntry = com.unciv.logic.QuickTweaksCatalog.entries(world.gameInfo).single {
                                it.tileRule?.type == com.unciv.quicktweaks.datch4.Redeployment.TYPE
                            }
                            val context = com.unciv.models.ruleset.unique.GameContext(unit)
                            check(com.unciv.quicktweaks.zatch1.RuleDiagnostics.explain(world.gameInfo, ruleEntry, context)
                                .any { it.status == "UNAVAILABLE" && it.text.contains("Research Mining") })
                            val bindings = listOf(
                                Triple(com.unciv.ui.components.input.KeyboardBinding.QuickTweaksTestMode, Input.Keys.F8, "TestMode-Editor"),
                                Triple(com.unciv.ui.components.input.KeyboardBinding.QuickTweaksAllEdits, Input.Keys.F9, "QuickTweaks-Overview"),
                                Triple(com.unciv.ui.components.input.KeyboardBinding.QuickTweaksPresets, Input.Keys.F10, "QuickTweaks-Presets"),
                            )
                            for ((binding, key, popup) in bindings) {
                                check(binding.defaultKey == com.unciv.ui.components.input.KeyCharAndCode.UNKNOWN)
                                game.settings.keyBindings[binding] = com.unciv.ui.components.input.KeyCharAndCode(key)
                                world.stage.keyDown(key)
                                check(present(popup))
                                click(button("Back to previous"))
                                click(button("Back to game"))
                                game.settings.keyBindings.remove(binding)
                            }
                            selectDemoUnit("A - Redeploy")
                            world.stage.keyDown(Input.Keys.SHIFT_LEFT)
                            world.stage.keyUp(Input.Keys.SHIFT_LEFT)
                            click(named("QuickTweaks-Home-Check"))
                            check((named("Zatch1-Context") as SelectBox<*>).selected.toString().startsWith("Unit: Warrior"))
                            val rows = actors(named("Zatch1-Rules")).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>()
                            check(rows.any { it.text.toString().contains("Research Mining first") })
                            click(button("Back to previous"))
                            click(named("QuickTweaks-Home-Redeployment"))
                            check((named("Datch4-WorkTech") as SelectBox<*>).selected == "Mining")
                            click(button("Back to previous"))
                            click(button("Back to game"))
                            com.unciv.quicktweaks.testmode.TestMode.research(world.gameInfo, "Mining")
                            check(com.unciv.quicktweaks.zatch1.RuleDiagnostics.explain(world.gameInfo, ruleEntry, context)
                                .any { it.status == "AVAILABLE" && it.text.startsWith("Redeploy") })
                            val remaining = unit.currentMovement
                            unit.currentMovement = 0f
                            check(com.unciv.quicktweaks.zatch1.RuleDiagnostics.explain(world.gameInfo, ruleEntry, context)
                                .any { it.status == "UNAVAILABLE" && it.text.contains("no Movement") })
                            unit.currentMovement = remaining
                            selectDemoUnit("A - Redeploy")
                            phase = 121
                        }
                        121 -> {
                            val action = unitAction("Redeploy")
                            if (action == null) {
                                click(unitAction("Show more") ?: error("Redeploy action is missing"))
                                return
                            }
                            val unit = demoUnit("A - Redeploy")
                            val target = com.unciv.quicktweaks.datch4.Redeployment.destinations(unit).single()
                            click(action)
                            check(present("Datch4-Destinations"))
                            click(named("Datch4-Target-" + target.position.toPrettyString()))
                            check(unit.currentTile === target && !unit.hasMovement())
                            output.child("result.txt").writeString("PASS: Rules check uses the map-selected Warrior and reports Research Mining first before research. Shortcuts and transfer also passed.", false)
                            success = true
                            Gdx.app.exit()
                        }
                        110 -> if (game.getScreen() is WorldScreen) {
                            val intro = actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>()
                                .lastOrNull { it.text.toString() == "Let's begin!" }
                            if (intro != null) { click(intro); return }
                            val worker = demoUnit("A - Flood the pass")
                            shorelineTarget = worker.currentTile.neighbors.first { it.improvement == "Fort" }.position
                            demoTurn = game.gameInfo!!.turns
                            val world = game.getScreen() as WorldScreen
                            world.stage.keyDown(Input.Keys.SHIFT_LEFT)
                            check(!present("QuickTweaks-Home")) { "Holding Left Shift opened Quick Tweaks" }
                            world.stage.keyDown(Input.Keys.SHIFT_RIGHT)
                            world.stage.keyUp(Input.Keys.SHIFT_RIGHT)
                            world.stage.keyUp(Input.Keys.SHIFT_LEFT)
                            check(!present("QuickTweaks-Home")) { "A Shift combination opened Quick Tweaks" }
                            world.stage.keyDown(Input.Keys.SHIFT_LEFT)
                            world.stage.keyUp(Input.Keys.SHIFT_LEFT)
                            check(present("QuickTweaks-Home")) { "Tapping Left Shift did not open Quick Tweaks" }
                            val field = named("Zatch2-Search") as TextField
                            click(field)
                            for (character in "reclaim") field.stage.keyTyped(character)
                            click(named("Zatch2-Datch3-Shoreline"))
                            check((named("Datch3-WorkPromotion") as SelectBox<*>).selected == "Shock I")
                            select("Datch3-WorkTech", "Sailing")
                            select("Datch3-WorkAdjacent", "Coast")
                            check((named("Datch3-WorkAdjacent") as SelectBox<*>).selected == "Coast")
                            select("Datch3-WorkAdjacent", "No adjacency condition")
                            click(named("Datch3-EditWorkTimes"))
                            select("Datch3-Time-Ocean", "5 turns")
                            click(button("Done"))
                            click(named("Batch1-Apply"))
                            phase = 111
                        }
                        111 -> if (present("Zatch2-Search") &&
                            game.gameInfo!!.quickTweaks?.tileRules?.get(ShorelineWork.ID)?.workTimes?.get("Ocean") == 5
                        ) {
                            check((named("Zatch2-Search") as TextField).text == "reclaim")
                            val savedRule = game.gameInfo!!.quickTweaks!!.tileRules.getValue(ShorelineWork.ID)
                            check(savedRule.workTechnology == "Sailing" && savedRule.workAdjacent.isEmpty())
                            click(button("Back to game"))
                            selectDemoUnit("D - Terrain perk")
                            phase = 116
                        }
                        116 -> {
                            val action = unitAction("Flood / Reclaim")
                            if (action == null) {
                                click(unitAction("Show more") ?: error("No promotion work action"))
                                return
                            }
                            click(action)
                            check(present("Datch3-ShorelineOrder"))
                            click(button("Cancel"))
                            selectDemoUnit("A - Flood the pass")
                            phase = 112
                        }
                        112, 113 -> {
                            val action = unitAction("Flood / Reclaim")
                            if (action == null) {
                                click(unitAction("Show more") ?: error("No shoreline order or more actions"))
                                return
                            }
                            click(action)
                            check(present("Datch3-ShorelineOrder"))
                            if (phase == 112) {
                                val neighbors = demoUnit("A - Flood the pass").currentTile.neighbors
                                    .filter { it.isLand && !it.isCityCenter() }.toList()
                                check(neighbors.size > 1)
                                check(neighbors.all { present("Datch3-Shoreline-" + it.position.toPrettyString() + "Coast") })
                            }
                            val terrain = if (phase == 112) "Coast" else "Grassland"
                            click(named("Datch3-Shoreline-" + shorelineTarget.toPrettyString() + terrain))
                            if (phase == 112) {
                                val target = game.gameInfo!!.tileMap[shorelineTarget]
                                check(target.isWater && target.improvement == null && target.terrainFeatures.isEmpty())
                                check(demoUnit("A - Flood the pass").civ.cities.first().isCoastal())
                                selectDemoUnit("B - Reclaim the pass")
                            } else {
                                check(demoUnit("B - Reclaim the pass").terrainWork?.turnsLeft == 2)
                                (game.getScreen() as WorldScreen).nextTurn()
                            }
                            phase++
                        }
                        114 -> if (game.getScreen() is WorldScreen && game.gameInfo!!.turns == demoTurn + 1 &&
                            (game.getScreen() as WorldScreen).canChangeState
                        ) {
                            check(demoUnit("B - Reclaim the pass").terrainWork?.turnsLeft == 1)
                            (game.getScreen() as WorldScreen).nextTurn()
                            phase = 115
                        }
                        115 -> if (game.getScreen() is WorldScreen && game.gameInfo!!.turns == demoTurn + 2 &&
                            (game.getScreen() as WorldScreen).canChangeState
                        ) {
                            val boat = demoUnit("B - Reclaim the pass")
                            val target = game.gameInfo!!.tileMap[shorelineTarget]
                            check(boat.terrainWork == null && boat.currentTile.isWater)
                            check(target.baseTerrain == "Grassland" && target.resource != null)
                            check(!boat.civ.cities.first().isCoastal())
                            check(game.files.getLocalFile("SaveFiles/Manual City settings test save").readString() == "keep manual")
                            check(game.files.getLocalFile("SaveFiles").list().none { it.name().endsWith(".tmp") })
                            output.child("result.txt").writeString(
                                "PASS: flooded from a Worker, reclaimed from Work Boats over two game turns, and verified inland targets, promotion perks, Left Shift tap, conditions editing, coastal status and time editing.", false
                            )
                            success=true;Gdx.app.exit()
                        }
                    }
                }catch(ex:Throwable){
                    output.child("result.txt").writeString("Phase "+phase+"\n"+ex.stackTraceToString(),false)
                    screenshot("failure.png");Gdx.app.exit()
                }
            }
            override fun dispose(){game.dispose()}
        },config)
        exitProcess(if(success)0 else 1)
    }
}