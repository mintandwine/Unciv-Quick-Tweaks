package com.unciv.quicktweaks.catch4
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
object QuickTweaksCatch4Smoke {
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
                game.files.getLocalFile("SaveFiles/Manual Catch4 save").writeString("keep manual", false)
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
                            openHome();click(named("QuickTweaks-Home-Policies"));select("Catch2-Kind","Units")
                            set("Catch2-Search","Warrior");click(named("Catch2-Unit-Warrior"));select("Catch2-Scope","My nation")
                            click(named("Catch2-Borrow"));compactModal();set("Catch2-LibrarySearch","Can move after attacking")
                            (named("Catch2-Choose-Can move after attacking") as CheckBox).isChecked=true
                            click(named("Catch2-AddSelected"));screenshot("unit-abilities.png");click(named("Catch2-Apply"));phase++
                        }
                        1 -> if(fresh("Catch2-Policies") && game.gameInfo!!.quickTweaks?.originalAbilities?.containsKey("Unit/Warrior")==true){
                            check((named("Catch2-Kind") as SelectBox<*>).selected=="Units")
                            check(human().units.getCivUnits().first {it.name=="Warrior"}.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            check(!game.gameInfo!!.civilizations.first {it.isMajorCiv() && !it.isHuman()}.units.getCivUnits().first {it.name=="Warrior"}.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CanMoveAfterAttacking))
                            home();click(named("QuickTweaks-Home-Abilities"));click(named("Batch2-GoldenExample"))
                            select("Batch2-State","Always");select("Batch2-Policy","Tradition")
                            select("Batch2-Relation","Declaration of friendship");select("Batch2-Nation","Greece")
                            screenshot("shared-conditions.png");click(named("Batch2-Apply"));phase++
                        }
                        2 -> if(fresh("Batch2-Bundles") && game.gameInfo!!.quickTweaks?.abilityRules?.size==1){
                            check(game.gameInfo!!.quickTweaks!!.abilityRules.values.single().conditions.size==2)
                            home();click(named("QuickTweaks-Home-Access"));click(named("Batch3-New"));click(named("Batch3-Choose"))
                            (named("Batch3-Target-Hoplite") as CheckBox).isChecked=true;click(named("Batch3-UseTargets"))
                            select("Batch3-Policy","Tradition");click(named("Batch3-Apply"));phase++
                        }
                        3 -> if(fresh("Batch3-Rules") && game.gameInfo!!.quickTweaks?.accessRules?.size==1){
                            check(game.gameInfo!!.quickTweaks!!.accessRules.values.single().conditions.policy=="Tradition")
                            home();click(named("QuickTweaks-Home-Events"));click(named("Catch3-New"))
                            set("Catch3-Name","Workers per founded City");select("Catch3-Event","Found City");select("Catch3-Effect","Gain Unit")
                            set("Catch3-UnitSearch","Worker");select("Catch3-Unit","Worker");set("Catch3-Count","2")
                            select("Catch3-Policy","Tradition");select("Catch3-Terrain","Land")
                            check(!(named("Catch3-Apply") as TextButton).isDisabled);screenshot("unit-reward.png")
                            click(named("Catch3-Apply"));phase++
                        }
                        4 -> if(fresh("Catch3-Rules") && game.gameInfo!!.quickTweaks?.eventRules?.size==1){
                            check(human().units.getCivUnits().count {it.name=="Worker"}==workers)
                            val tile=human().cities.first().getCenterTile().getTilesAtDistance(4).first {it.isLand && it.getOwner()==null && !it.isCityCenter()}
                            human().addCity(tile.position);check(human().units.getCivUnits().count {it.name=="Worker"}==workers+2)
                            check(game.gameInfo!!.version.number==1000017)
                            home();click(named("QuickTweaks-Home-Check"))
                            check(present("Zatch1-Rules"));set("Zatch1-Search","Workers")
                            check(actors(screen!!.stage.root).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.Label>().any {it.text.toString().contains("WAITING FOR EVENT")})
                            screenshot("rule-explanation.png");back();check(present("QuickTweaks-Home"))
                            click(named("QuickTweaks-Home-Edits"));(named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex=11
                            set("QuickTweaks-Search","Workers");val id=game.gameInfo!!.quickTweaks!!.eventRules.keys.single()
                            click(named("QuickTweaks-Explain-EventRule/"+id));check(present("Zatch1-Rules"));back()
                            check((named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex==11);check((named("QuickTweaks-Search") as TextField).text=="Workers")
                            click(button("Save as preset"));phase++
                        }
                        5 -> {compactModal();setName("Catch4 mixed");click(button("Save name"));phase++}
                        6 -> {
                            val preset=store().list().single().preset!!;check(preset.formatVersion==12 && preset.entries.size==6)
                            home();click(named("QuickTweaks-Home-Presets"));click(named("QuickTweaks-Preview-Catch4 mixed"))
                            click(button("Apply selected"));phase++
                        }
                        7 -> if(fresh("QuickTweaks-Presets")){
                            check(human().units.getCivUnits().count {it.name=="Worker"}==workers+2)
                            home();click(named("QuickTweaks-Home-Edits"));click(named("QuickTweaks-Reset-OriginalAbilities/Unit/Warrior"))
                            click(button("Reset entry"));phase++
                        }
                        8 -> if(fresh("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.originalAbilities?.isEmpty()==true){
                            check(human().units.getCivUnits().count {it.name=="Worker"}==workers+2)
                            click(named("QuickTweaks-Home-Edits"));click(button("Reset all edits"));click(button("Reset all"));phase++
                        }
                        9 -> if(fresh("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.hasChanges()!=true){
                            check(human().units.getCivUnits().count {it.name=="Worker"}==workers+2)
                            val folder=game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual Catch4 save").readString()=="keep manual")
                            val ownNames=folder.list().filter {it.name() in game.settings.quickTweaksAutomaticSaves}.map {it.name()}
                            check(ownNames.isNotEmpty())
                            check(ownNames.all {Regex("""^Quick Tweaks-Rome-[0-9]+(?:-[0-9]+)?(?: \(backup\))?$""").matches(it)})
                            check(ownNames.size<=10)
                            check(game.files.getGeneralSettings().quickTweaksAutomaticSaves.keys.filter {folder.child(it).exists()}.toSet()==ownNames.toSet())
                            check(folder.list().count {(it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)"))}<=5)
                            check(folder.list().count {(it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)"))}<=5)
                            check(folder.list().none {it.name().endsWith(".tmp")})
                            check(game.files.getLocalFile("presets").list().none {it.name().endsWith(".tmp")})
                            output.child("result.txt").writeString("PASS: native Unit original ability borrow with personal scope and AI isolation; shared Policy and relationship selectors in bundles and Access; founding event grants two Workers once; Apply/reapply never grants Units; Zatch1 read-only explanation from Home and filtered All edits with correct Back; format-12 mixed old/new preset; individual and all reset preserve earned Units; manual sentinel, both automatic caps and no temporary remnants.",false)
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