package com.unciv.quicktweaks.catch3
import com.unciv.quicktweaks.catch2.*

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
object QuickTweaksCatch3Smoke {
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
            var workers = 0; var culture = 0; var freePolicies = 0; var earnedCulture=0; var grantedId=""; var claimId=""; var claimed:com.unciv.logic.map.HexCoord?=null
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
                game.files.getLocalFile("SaveFiles/Manual Catch3 save").writeString("keep manual", false)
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
                    initial.tileMap.values.forEach { tile ->
                        tile.baseTerrain = "Grassland"; tile.setTerrainFeatures(emptyList()); tile.naturalWonder = null; tile.setTerrainTransients()
                    }
                    val info = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(initial))
                    val human = info.getCurrentPlayerCivilization()
                    val majors=info.civilizations.filter {it.isMajorCiv()}
                    fun research(civ:com.unciv.logic.civilization.Civilization,name:String){
                        if(civ.tech.isResearched(name))return
                        for(pre in info.ruleset.technologies.getValue(name).prerequisites)research(civ,pre)
                        civ.tech.addTechnology(name,false)
                    }
                    for(civ in majors){
                        val settler=civ.units.getCivUnits().first {it.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity)}
                        civ.addCity(settler.getTile().position);settler.destroy()
                        civ.policies.freePolicies=100
                        for(name in listOf("Tradition","Aristocracy"))civ.policies.adopt(info.ruleset.policies.getValue(name))
                        research(civ,"Astronomy")
                        civ.units.getCivUnits().first {it.baseUnit.isMilitary}.promotions.apply {XP=42;addPromotion("Drill I",true)}
                        civ.popupAlerts.clear()
                    }
                    val founder=majors.first {!it.isHuman()}
                    val religion=com.unciv.models.Religion("Catch2 faith",info,founder)
                    info.religions[religion.name]=religion;founder.religionManager.religion=religion
                    religion.addBelief("Church Property");religion.addBelief("Feed the World")
                    for(city in info.getCities())city.religion.addPressure(religion.name,10000)
                    info.quickTweaks=QuickTweaks().apply {
                        TileRules.upsert(this,TileRules.oasis())
                        units["Warrior"]=UnitStatOverride().apply {movement=3;sourceFingerprint=QuickTweaksRules.fingerprint(info.ruleset.units.getValue("Warrior"))}
                    }
                    workers=human.units.getCivUnits().count {it.name=="Worker"};culture=human.policies.storedCulture;freePolicies=human.policies.freePolicies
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
                    fun rule()=game.gameInfo!!.quickTweaks?.eventRules?.get(grantedId)
                    when(phase) {
                        0 -> if(screen is WorldScreen) {
                            val intro=actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull {it.text.toString()=="Let's begin!"}
                            if(intro!=null){click(intro);return}
                            openHome();click(named("QuickTweaks-Home-Policies"));(named("Catch2-Kind") as SelectBox<*>).selectedIndex=1
                            set("Catch2-Search","Feed");click(named("Catch2-Belief-Feed the World"))
                            click(named("Catch2-Values-0"));compactModal();click(button("Cancel"));check(present("Catch2-Editor"))
                            back();check(present("Catch2-Policies"));check((named("Catch2-Kind") as SelectBox<*>).selectedIndex==1);check((named("Catch2-Search") as TextField).text=="Feed")
                            click(named("Catch2-Belief-Feed the World"));(named("Catch2-Scope") as SelectBox<*>).selectedIndex=1
                            click(named("Catch2-Borrow"));compactModal();click(button("Cancel"));check(present("Catch2-Editor"))
                            click(named("Catch2-Values-0"));set("Catch2-Parameter-0","+4 Food");click(named("Catch2-UseValues"));click(named("Catch2-Apply"));phase++
                        }
                        1 -> if(fresh("Catch2-Policies")){
                            check(!present("QuickTweaks-Home"));check((named("Catch2-Kind") as SelectBox<*>).selectedIndex==1);check((named("Catch2-Search") as TextField).text=="Feed")
                            check(game.gameInfo!!.quickTweaks!!.originalAbilities.getValue("Belief/Feed the World").scope=="my")
                            screenshot("belief-parent.png");home()
                            click(named("QuickTweaks-Home-Rules"));click(named("Batch1-Oasis"));back();check(present("Batch1-Rules"));back();check(present("QuickTweaks-Home"))
                            click(named("QuickTweaks-Home-Abilities"));click(named("Batch2-New"));click(named("Batch2-Borrow"));compactModal();click(button("Cancel"));back();check(present("Batch2-Bundles"));home()
                            click(named("QuickTweaks-Home-Access"));click(named("Batch3-New"));click(named("Batch3-Choose"));compactModal();click(button("Cancel"));back();check(present("Batch3-Rules"));home()
                            click(named("QuickTweaks-Home-Settings"));click(named("QuickTweaks-AutomaticSaves"));back();click(named("QuickTweaks-TestMode"));back();check(present("QuickTweaks-AutomaticSaves"));home()
                            click(named("QuickTweaks-Home-Edits"));(named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex=1;set("QuickTweaks-Search","Warrior")
                            click(named("QuickTweaks-Edit-Unit/Warrior"));phase=100
                        }
                        100 -> if(screen is CivilopediaScreen && present("QuickTweaks-Movement")){
                            back();check(present("QuickTweaks-Overview"));check((named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex==1)
                            click(named("QuickTweaks-Edit-Unit/Warrior"));phase=101
                        }
                        101 -> if(screen is CivilopediaScreen && present("QuickTweaks-Movement")){
                            set("QuickTweaks-Movement","4");click(button("Apply and reload"));phase=102
                        }
                        102 -> if(fresh("QuickTweaks-Overview") && game.gameInfo!!.quickTweaks?.units?.get("Warrior")?.movement==4){
                            check((named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex==1);check((named("QuickTweaks-Search") as TextField).text=="Warrior")
                            home();click(named("QuickTweaks-Home-Events"));click(named("Catch3-New"))
                            set("Catch3-Name","Culture per Farm");select("Catch3-Effect","Gain stored yield");set("Catch3-SourceSearch","Farm");select("Catch3-Source","Farm");set("Catch3-Amount","17");select("Catch3-Yield","Culture")
                            check(!(named("Catch3-Apply") as TextButton).isDisabled);screenshot("event-grant.png");click(named("Catch3-Apply"));phase=2
                        }
                        2 -> if(fresh("Catch3-Rules") && game.gameInfo!!.quickTweaks?.eventRules?.size==1){
                            check(!present("QuickTweaks-Home"));check(human().policies.storedCulture==culture)
                            grantedId=game.gameInfo!!.quickTweaks!!.eventRules.keys.single()
                            click(named("Catch3-Edit-"+grantedId));back();check(present("Catch3-Rules"));click(named("Catch3-Edit-"+grantedId))
                            set("Catch3-Amount","19");click(named("Catch3-Apply"));phase++
                        }
                        3 -> if(fresh("Catch3-Rules") && rule()?.amount==19){
                            check(human().policies.storedCulture==culture)
                            val tile=human().cities.first().getCenterTile().getTilesAtDistance(2).first {it.getOwner()==null}
                            tile.setImprovement("Farm",human());earnedCulture=human().policies.storedCulture;check(earnedCulture==culture+19)
                            home();click(named("QuickTweaks-Home-Edits"));(named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex=11;set("QuickTweaks-Search","Culture")
                            click(named("QuickTweaks-Edit-EventRule/"+grantedId));set("Catch3-Amount","20");click(named("Catch3-Apply"));phase++
                        }
                        4 -> if(fresh("QuickTweaks-Overview") && rule()?.amount==20){
                            check((named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex==11);check((named("QuickTweaks-Search") as TextField).text=="Culture")
                            check(human().policies.storedCulture==earnedCulture);click(button("Save as preset"));phase++
                        }
                        5 -> {compactModal();setName("Catch3 mixed");click(button("Save name"));phase++}
                        6 -> {
                            val preset=store().list().single().preset!!;check(preset.formatVersion==11 && preset.entries.size==4)
                            back();check(present("QuickTweaks-Home"));click(named("QuickTweaks-Home-Presets"))
                            click(named("QuickTweaks-Overwrite-Catch3 mixed"));compactModal();screenshot("compact-confirmation.png");click(button("Cancel"));check(present("QuickTweaks-Presets"))
                            phase=61
                        }
                        61 -> {
                            click(named("QuickTweaks-Overwrite-Catch3 mixed"));compactModal();click(button("Overwrite preset"));check(store().list().size==1)
                            click(named("QuickTweaks-Preview-Catch3 mixed"))
                            back();check(present("QuickTweaks-Presets"));click(named("QuickTweaks-Preview-Catch3 mixed"));click(button("Apply selected"));phase=7
                        }
                        7 -> if(fresh("QuickTweaks-Presets")){
                            check(human().policies.storedCulture==earnedCulture);check(game.gameInfo!!.version.number==1000016)
                            home();click(named("QuickTweaks-Home-Events"));click(named("Catch3-New"));set("Catch3-Name","Fort land")
                            set("Catch3-SourceSearch","Fort");select("Catch3-Source","Fort");set("Catch3-Radius","1")
                            screenshot("event-bomb.png");click(named("Catch3-Apply"));phase++
                        }
                        8 -> if(fresh("Catch3-Rules") && game.gameInfo!!.quickTweaks?.eventRules?.size==2){
                            check(human().policies.storedCulture==earnedCulture)
                            claimId=game.gameInfo!!.quickTweaks!!.eventRules.values.single {it.effect=="claim"}.id
                            val tile=human().cities.first().getCenterTile().getTilesAtDistance(2).first {it.getOwner()==null && it.neighbors.any {n->n.getOwner()==null}}
                            tile.setTerrainFeatures(arrayListOf("Forest"));tile.setTerrainTransients();claimed=tile.position;tile.setImprovement("Fort",human())
                            check(tile.getOwner()==human() && "Forest" in tile.terrainFeatures)
                            home();click(named("QuickTweaks-Home-Edits"));click(named("QuickTweaks-Reset-EventRule/"+grantedId));click(button("Reset entry"));phase++
                        }
                        9 -> if(fresh("QuickTweaks-Home") && rule()==null){
                            check(game.gameInfo!!.quickTweaks!!.eventRules.size==1);check(human().policies.storedCulture==earnedCulture)
                            click(named("QuickTweaks-Home-Edits"));click(button("Reset all edits"));click(button("Reset all"));phase++
                        }
                        10 -> if(fresh("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.hasChanges()!=true){
                            check(human().policies.storedCulture==earnedCulture);check(game.gameInfo!!.tileMap[claimed!!].getOwner()==human());check("Forest" in game.gameInfo!!.tileMap[claimed!!].terrainFeatures)
                            val folder=game.files.getLocalFile("SaveFiles");check(folder.child("Manual Catch3 save").readString()=="keep manual")
                            check(folder.list().count {(it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)"))}<=5);check(folder.list().count {(it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)"))}<=5)
                            check(folder.list().none {it.name().endsWith(".tmp")});check(game.files.getLocalFile("presets").list().none {it.name().endsWith(".tmp")})
                            output.child("result.txt").writeString("PASS: compact values/naming/borrow/overwrite-confirmation dialogs have Cancel and no duplicate Back controls; Cancel preserves parent drafts and overwrite still works; previous navigation and Apply return for a Civilopedia Unit stat edit from filtered All edits; previous navigation across Belief category/search, values modal, tile rules, bundles, access, settings/retention/test tools and presets; Apply returns to saved category or exact All edits filter/search or preset manager; real event create/edit, Farm Culture reward and Fort Culture bomb; no reward on Apply/preview/reapply; format-11 old/new mixed preset; individual/all reset retains earned Culture/territory/Forest; manual sentinel and both automatic caps with no temporary remnants.",false)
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