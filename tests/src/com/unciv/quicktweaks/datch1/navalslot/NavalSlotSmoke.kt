package com.unciv.quicktweaks.datch1.navalslot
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
object NavalSlotSmoke {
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
            var targetPos:com.unciv.logic.map.HexCoord?=null; var defense=0;var landId=0;var shipId=0;var workerId=0
            var phase = 0
            var frames = 0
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
                game.files.getLocalFile("SaveFiles/Manual naval test save").writeString("keep manual", false)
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
                    val params=GameParameters().apply {
                        numberOfCityStates=0;players.clear();players.add(Player("Rome",PlayerType.Human));players.add(Player("Greece"))
                    }
                    val info=GameStarter.startNewGame(GameSetupInfo(params,MapParameters().apply {mapSize=MapSize.Tiny;seed=42L}))
                    info.tileMap.values.forEach {it.baseTerrain="Grassland";it.setTerrainFeatures(emptyList());it.naturalWonder=null;it.setTerrainTransients()}
                    for(civ in info.civilizations.filter {it.isMajorCiv()}){
                        val settler=civ.units.getCivUnits().first {it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity)}
                        civ.addCity(settler.currentTile.position);settler.destroy();civ.popupAlerts.clear()
                    }
                    for(civ in info.civilizations.filter {it.isMajorCiv()}){
                        val coast=civ.cities.first().getCenterTile().neighbors.first {!it.isCityCenter() && it.getUnits().none()}
                        coast.baseTerrain="Coast";coast.setTerrainFeatures(emptyList());coast.setTerrainTransients()
                    }
                    val fixture=UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(info))
                    val human=fixture.getCurrentPlayerCivilization()
                    val center=human.cities.first().getCenterTile()
                    center.militaryUnit?.destroy()
                    val ship=human.units.placeUnitNearTile(center.position,fixture.ruleset.units.getValue("Trireme"))!!
                    check(ship.currentTile==center);targetPos=center.position
                    defense=com.unciv.logic.battle.CityCombatant(human.cities.first()).getCityStrength()
                    fixture.quickTweaks=QuickTweaks().apply {
                        TileRules.upsert(this,TileRules.oasis())
                        units["Warrior"]=UnitStatOverride().apply {movement=3;sourceFingerprint=QuickTweaksRules.fingerprint(fixture.ruleset.units.getValue("Warrior"))}
                    }
                    game.loadGame(fixture)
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
                game.getScreen()!!.stage.act(0f); game.getScreen()!!.stage.draw()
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
                    fun openHome() {
                        val world = game.getScreen() as WorldScreen
                        world.stage.keyDown(Input.Keys.TAB); world.stage.keyUp(Input.Keys.TAB)
                        click(button("Quick Tweaks"))
                    }
                    fun ready():Boolean {
                        if(screen !is WorldScreen)return false
                        if(!hasPopup(QuickTweaksHomePopup::class.java))actors(screen.stage.root).lastOrNull {it.name=="QuickTweaks-BackHome"}?.let {click(it)}
                        return hasPopup(QuickTweaksHomePopup::class.java)
                    }
                    fun human()=game.gameInfo!!.getCurrentPlayerCivilization()
                    fun home(){click(named("QuickTweaks-BackHome"))}
                    fun back(){click(named("QuickTweaks-BackPrevious"))}
                    fun present(id:String)=actors(game.getScreen()!!.stage.root).any {it.name==id}
                    fun fresh(id:String)=game.getScreen() is WorldScreen && present(id)
                    fun set(id:String,value:String){(named(id) as TextField).apply {setProgrammaticChangeEvents(true);text=value}}
                    fun select(id:String,value:String){(named(id) as SelectBox<String>).selected=value}
                    fun compactModal(){
                        val modal=game.getScreen()!!.stage.actors.filterIsInstance<com.unciv.quicktweaks.navigation.QuickTweaksNavigationPopup>().last()
                        check(actors(modal).none {it.name=="QuickTweaks-BackPrevious" || it.name=="QuickTweaks-BackHome"})
                        check(actors(modal).filterIsInstance<TextButton>().any {it.text.toString()=="Cancel"})
                    }

                    fun center()=human().cities.first().getCenterTile()
                    fun stack()=game.gameInfo!!.tileMap[targetPos!!]
                    fun world()=game.getScreen() as WorldScreen
                    fun chooseUnit(id:Int){
                        val w=world()
                        w.mapHolder.setCenterPosition(stack().position,immediately=true,selectUnit=false)
                        if(!stack().isCityCenter()){
                            val field=WorldScreen::class.java.getDeclaredField("bottomUnitTable").apply {isAccessible=true}
                            val table=field.get(w) as com.unciv.ui.screens.worldscreen.unit.UnitTable
                            table.selectUnit()
                            repeat(3){
                                w.mapHolder.onTileClicked(w.selectedGameView.tileMapView.getTile(stack()))
                                w.stage.act(0.1f)
                                if(table.selectedUnit?.getUnit()?.id==id)return
                            }
                            error("Water tile cycling did not select unit "+id)
                        }
                        w.mapHolder.onTileClicked(w.selectedGameView.tileMapView.getTile(stack()))
                        w.stage.act(0.3f);w.stage.draw()
                        val icon=actors(w.stage.root).filterIsInstance<com.unciv.ui.components.widgets.UnitIconGroup>()
                            .last {it.size==48f && it.unitView.getUnit().id==id}
                        click(icon)
                        val field=WorldScreen::class.java.getDeclaredField("bottomUnitTable").apply {isAccessible=true}
                        val table=field.get(w) as com.unciv.ui.screens.worldscreen.unit.UnitTable
                        check(table.selectedUnit?.getUnit()?.id==id) {"Native city chooser did not select unit "+id}
                    }
                    when(phase){
                        0 -> if(screen is WorldScreen){
                            val intro=actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull {it.text.toString()=="Let's begin!"}
                            if(intro!=null){click(intro);return}
                            openHome();click(named("QuickTweaks-Home-NavalSlot"));back();check(present("QuickTweaks-Home"))
                            click(named("QuickTweaks-Home-NavalSlot"));(named("NavalSlot-Enabled") as CheckBox).isChecked=true
                            select("NavalSlot-Scope","My nation");select("NavalSlot-Area","City centers + all water tiles");screenshot("naval-slot-editor.png");click(named("NavalSlot-Apply"));phase++
                        }
                        1 -> if(fresh("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.navalSlot!=null){
                            shipId=center().militaryUnit!!.id
                            val land=human().units.placeUnitNearTile(center().position,game.gameInfo!!.ruleset.units.getValue("Warrior"))!!
                            val worker=human().units.placeUnitNearTile(center().position,game.gameInfo!!.ruleset.units.getValue("Worker"))!!
                            check(land.currentTile==center() && worker.currentTile==center())
                            landId=land.id;workerId=worker.id;check(center().extraNavalUnit?.id==shipId)
                            click(button("Back to game"));world().shouldUpdate=true;phase++
                        }
                        2 -> if(screen is WorldScreen){
                            check(center().getUnits().count()==3)
                            val demo=QuickTweaksRules.candidate(com.unciv.json.json().toJson(game.gameInfo!!),QuickTweaks().apply {
                                navalSlot=NavalSlotRule().apply {area="cityWater"};garrison=com.unciv.quicktweaks.datch1.GarrisonRule()
                            })
                            output.child("demo-save").writeString(UncivFiles.gameInfoToString(demo),false)
                            chooseUnit(shipId);screenshot("ship-selected.png");phase++
                        }
                        3 -> if(screen is WorldScreen){
                            chooseUnit(landId);screenshot("land-selected.png")
                            human().tech.addTechnology("Optics",false)
                            human().popupAlerts.clear() // This isolated fixture does not need the native research announcement.
                            val tile=center().neighbors.first {it.isWater && it.getUnits().none()}
                            for(id in listOf(shipId,landId,workerId)){
                                val unit=human().units.getCivUnits().first {it.id==id}
                                unit.currentMovement=10f
                                check(unit.movement.canMoveTo(tile));unit.movement.moveToTile(tile)
                            }
                            targetPos=tile.position;check(stack().getUnits().count()==3)
                            output.child("water-demo-save").writeString(UncivFiles.gameInfoToString(game.gameInfo!!),false)
                            chooseUnit(shipId);screenshot("water-ship-selected.png");phase++
                        }
                        4 -> if(screen is WorldScreen){
                            chooseUnit(workerId)
                            val view=world().selectedGameView.tileMapView.getTile(stack())
                            check(view.getVisibleUnits().map {it.getUnit().id}.containsAll(listOf(landId,shipId,workerId)))
                            openHome();click(named("QuickTweaks-Home-Edits"));select("QuickTweaks-Filter","Naval slot")
                            click(named("QuickTweaks-Explain-NavalSlot/Naval slot (experimental)"));check(present("Zatch1-Rules"));back()
                            click(button("Save as preset"));phase++
                        }
                        5 -> {setName("Naval mixed");click(button("Save name"));phase++}
                        6 -> {
                            val preset=store().list().single().preset!!
                            check(preset.formatVersion==16 && preset.entries.size==3)
                            check(QuickTweaksCatalog.preview(game.gameInfo!!,preset).all {it.problem==null})
                            home();click(named("QuickTweaks-Home-Presets"));click(named("QuickTweaks-Preview-Naval mixed"))
                            click(button("Apply selected"));phase++
                        }
                        7 -> if(fresh("QuickTweaks-Presets")){
                            check(game.gameInfo!!.version.number==1000021);check(stack().getUnits().count()==3)
                            check(stack().militaryUnit?.id==landId && stack().extraNavalUnit?.id==shipId)
                            home();click(named("QuickTweaks-Home-Edits"));click(named("QuickTweaks-Reset-NavalSlot/Naval slot (experimental)"))
                            click(button("Reset entry"));phase++
                        }
                        8 -> if(fresh("QuickTweaks-Overview") && actors(screen!!.stage.root).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>().any {it.text.toString().contains("Separate Land")}){
                            check(game.gameInfo!!.quickTweaks?.navalSlot!=null);check(stack().getUnits().count()==3)
                            screenshot("reset-blocked-safely.png")
                            val ship=human().units.getCivUnits().first {it.id==shipId}
                            ship.currentMovement=10f;ship.movement.moveToTile(center())
                            check(stack().extraNavalUnit==null && stack().militaryUnit?.id==landId)
                            click(named("QuickTweaks-Reset-NavalSlot/Naval slot (experimental)"));click(button("Reset entry"));phase++
                        }
                        9 -> if(fresh("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.navalSlot==null){
                            check(editCount()==2)
                            val ship=human().units.getCivUnits().first {it.id==shipId}
                            check(!ship.movement.canMoveTo(stack()))
                            check(game.gameInfo!!.tileMap.values.none {it.extraNavalUnit!=null})
                            click(named("QuickTweaks-Home-Edits"));click(button("Reset all edits"));click(button("Reset all"));phase++
                        }
                        10 -> if(fresh("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.hasChanges()!=true){
                            val folder=game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual naval test save").readString()=="keep manual")
                            val owned=folder.list().filter {it.name() in game.settings.quickTweaksAutomaticSaves}
                            check(owned.isNotEmpty());check(owned.count {!it.name().endsWith(" (backup)")}<=5)
                            check(owned.count {it.name().endsWith(" (backup)")}<=5)
                            check(folder.list().none {it.name().endsWith(".tmp")})
                            check(game.files.getLocalFile("presets").list().none {it.name().endsWith(".tmp")})
                            output.child("result.txt").writeString("PASS: isolated experiment; City / water selector and previous/apply navigation; Land + Naval + Civilian; native City chooser and water tile cycling select each unit; visible secondary flag/sprite; Zatch1; mixed preset 16 and save marker 1000021; attempted reset blocked without loss; separate then reset succeeds and native stacking restored; manual sentinel and both automatic caps; no .tmp remnants.",false)
                            success=true;Gdx.app.exit()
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