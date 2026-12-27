package com.unciv.quicktweaks.catch2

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
object QuickTweaksCatch2ExpandedSmoke {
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
            var workers = 0; var culture = 0; var freePolicies = 0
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
                game.files.getLocalFile("SaveFiles/Manual Catch2 expanded save").writeString("keep manual", false)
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
                    info.quickTweaks=QuickTweaks().apply {TileRules.upsert(this,TileRules.oasis())}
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
                    fun ai()=game.gameInfo!!.civilizations.first {it.isMajorCiv() && !it.isHuman()}
                    fun sameProgress(){check(human().units.getCivUnits().count {it.name=="Worker"}==workers);check(human().policies.storedCulture==culture);check(human().policies.freePolicies==freePolicies)}
                    fun original(kind:String,name:String){
                        click(named("QuickTweaks-Home-Policies"));(named("Catch2-Kind") as SelectBox<*>).selectedIndex=OriginalAbilities.kinds.indexOf(kind)
                        click(named("Catch2-"+kind+"-"+name))
                    }
                    fun personal(){(named("Catch2-Scope") as SelectBox<*>).selectedIndex=1}
                    fun values(index:Int,value:String){
                        click(named("Catch2-Values-"+index));(named("Catch2-Parameter-0") as TextField).text=value;click(named("Catch2-UseValues"))
                    }
                    fun current(kind:String,name:String)=game.gameInfo!!.quickTweaks?.originalAbilities?.get(kind+"/"+name)
                    fun wonder(civ:com.unciv.logic.civilization.Civilization)=civ.getMatchingUniques(com.unciv.models.ruleset.unique.UniqueType.PercentProductionWonders).single {it.sourceObjectName=="Aristocracy"}.params[0]
                    fun food(civ:com.unciv.logic.civilization.Civilization)=civ.cities.first().getMatchingUniques(com.unciv.models.ruleset.unique.UniqueType.StatsFromObject).single {it.sourceObjectName=="Feed the World" && it.params[1]=="Shrine"}.stats.food
                    fun move(civ:com.unciv.logic.civilization.Civilization)=civ.getMatchingUniques(com.unciv.models.ruleset.unique.UniqueType.Movement,com.unciv.models.ruleset.unique.GameContext.IgnoreConditionals).single {it.sourceObjectName=="Astronomy"}.params[0]
                    fun strength(civ:com.unciv.logic.civilization.Civilization)=civ.units.getCivUnits().first {"Drill I" in it.promotions.promotions}.getMatchingUniques(com.unciv.models.ruleset.unique.UniqueType.Strength,com.unciv.models.ruleset.unique.GameContext.IgnoreConditionals).single {it.sourceObjectName=="Drill I"}.params[0]
                    when(phase) {
                        0 -> if(screen is WorldScreen) {
                            val intro=actors(screen.stage.root).filterIsInstance<TextButton>().lastOrNull {it.text.toString()=="Let's begin!"}
                            if(intro!=null){click(intro);return}
                            openHome();original("Policy","Aristocracy");personal();values(0,"25")
                            screenshot("personal-policy.png");click(named("Catch2-Apply"));phase++
                        }
                        1 -> if(ready() && current("Policy","Aristocracy")!=null){
                            sameProgress();check(wonder(human())=="25" && wonder(ai())=="+15");check(game.gameInfo!!.version.number==1000015)
                            original("Belief","Feed the World");personal();values(0,"+4 Food");click(named("Catch2-Apply"));phase++
                        }
                        2 -> if(ready() && current("Belief","Feed the World")!=null){
                            check(food(human())==4f && food(ai())==1f)
                            original("Technology","Astronomy");personal();check(actors(screen!!.stage.root).none {it.name=="Catch2-Values-1"})
                            values(0,"3");screenshot("personal-technology.png");click(named("Catch2-Apply"));phase++
                        }
                        3 -> if(ready() && current("Technology","Astronomy")!=null){
                            check(move(human())=="3" && move(ai())=="+1");check(game.gameInfo!!.ruleset.technologies.getValue("Astronomy").uniques.any {it.contains("to enter ocean tiles")})
                            original("Promotion","Drill I");personal();values(0,"40");click(named("Catch2-Apply"));phase++
                        }
                        4 -> if(ready() && current("Promotion","Drill I")!=null){
                            check(strength(human())=="40" && strength(ai())=="+15")
                            original("Technology","Civil Service");click(named("Catch2-Related-Farm"))
                            check((named("Catch2-Scope") as SelectBox<*>).isDisabled)
                            val farm=QuickTweaksCatalog.baseline(game.gameInfo!!).tileImprovements.getValue("Farm")
                            val index=farm.uniques.indexOfFirst {it.contains("<after discovering [Civil Service]>")}
                            check(index>=0);values(index,"+4 Food");screenshot("related-farm.png");click(named("Catch2-Apply"));phase++
                        }
                        5 -> if(ready() && current("Improvement","Farm")!=null){
                            sameProgress();check(current("Improvement","Farm")!!.scope=="all")
                            click(named("QuickTweaks-Home-Edits"));(named("QuickTweaks-Filter") as SelectBox<*>).selectedIndex=10
                            click(button("Save as preset"));phase++
                        }
                        6 -> {setName("Catch2 expanded mixed");click(button("Save name"));phase++}
                        7 -> {
                            val preset=store().list().single().preset!!;check(preset.formatVersion==10 && preset.entries.size==6)
                            click(named("QuickTweaks-Reset-OriginalAbilities/Policy/Aristocracy"));click(button("Reset entry"));phase++
                        }
                        8 -> if(ready() && current("Policy","Aristocracy")==null){
                            check(wonder(human())=="+15");click(named("QuickTweaks-Home-Presets"));click(named("QuickTweaks-Preview-Catch2 expanded mixed"));phase++
                        }
                        9 -> {screenshot("expanded-preset.png");click(button("Apply selected"));phase++}
                        10 -> if(ready() && current("Policy","Aristocracy")!=null){
                            sameProgress();check(wonder(human())=="25" && wonder(ai())=="+15");check(food(human())==4f && food(ai())==1f);check(move(human())=="3" && move(ai())=="+1");check(strength(human())=="40" && strength(ai())=="+15")
                            original("Policy","Aristocracy");check((named("Catch2-Scope") as SelectBox<*>).selectedIndex==1);(named("Catch2-Scope") as SelectBox<*>).selectedIndex=0;click(named("Catch2-Apply"));phase++
                        }
                        11 -> if(ready() && current("Policy","Aristocracy")?.scope=="all"){
                            check(wonder(ai())=="25");click(named("QuickTweaks-Home-Edits"));click(button("Reset all edits"));click(button("Reset all"));phase++
                        }
                        12 -> if(ready() && game.gameInfo!!.quickTweaks?.hasChanges()!=true){
                            sameProgress();check(wonder(human())=="+15" && wonder(ai())=="+15");check(food(human())==1f);check(move(human())=="+1");check(strength(human())=="+15")
                            check(human().units.getCivUnits().first {"Drill I" in it.promotions.promotions}.promotions.XP==42)
                            val folder=game.files.getLocalFile("SaveFiles");check(folder.child("Manual Catch2 expanded save").readString()=="keep manual")
                            check(folder.list().count {(it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)"))}<=5);check(folder.list().count {(it.name().startsWith("Quick Tweaks recovery-") || it.name().endsWith(" (backup)"))}<=5)
                            check(folder.list().none {it.name().endsWith(".tmp")});check(game.files.getLocalFile("presets").list().none {it.name().endsWith(".tmp")})
                            output.child("result.txt").writeString("PASS: real category controls; personal Policy/Belief/Technology/Promotion edits preserve AI values; AI-founded follower Religion uses City owner; Technology unlock remains; Civil Service links to global-only Farm editor; All edits filter, format-10 mixed capture/preview/apply; individual reset and scope switch; reset all restores effects without losing adoption/research/XP; repeated save transactions preserve manual sentinel and enforce both automatic caps with no temporary remnants.",false)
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