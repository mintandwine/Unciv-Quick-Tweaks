package com.unciv.quicktweaks.datch2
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

object DeploymentSmoke {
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
                game.files.getLocalFile("SaveFiles/Manual Datch2 test save").writeString("keep manual", false)
                game.musicController = MusicController()
                game.onlineMultiplayer = Multiplayer()
                RulesetCache.loadRulesets(noMods = true)
                ImageGetter.resetAtlases()
                ImageGetter.reloadImages()
                TileSetCache.loadTileSetConfigs()
                SkinCache.loadSkinConfigs()
                BaseScreen.setSkin()
                game.pushScreen { GameStartScreen() }
                Concurrency.run {game.loadGame(DeploymentFixtures.demo())}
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

            fun named(id:String)=actors(game.getScreen()!!.stage.root).last {it.name==id}
            fun button(text:String)=actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>().last {it.text.toString()==text}
            fun present(id:String)=actors(game.getScreen()!!.stage.root).any {it.name==id}
            fun select(id:String,text:String){(named(id) as SelectBox<String>).selected=text}
            fun home(){click(named("QuickTweaks-BackHome"))}
            fun back(){click(named("QuickTweaks-BackPrevious"))}
            fun city()=game.gameInfo!!.getCurrentPlayerCivilization().cities.first()
            fun store()=QuickTweaksPresetStore(game.files.getLocalFile("presets"))
            override fun render(){
                try{
                    game.render()
                    check(game.getScreen() !is com.unciv.ui.crashhandling.CrashScreen)
                    check(System.currentTimeMillis()-started<180000) {"Timeout at "+phase}
                    if(++frames%20!=0)return
                    output.child("progress.txt").writeString("phase="+phase,false)
                    when(phase){
                        0 -> if(game.getScreen() is WorldScreen){
                            val intro=actors(game.getScreen()!!.stage.root).filterIsInstance<TextButton>().lastOrNull {it.text.toString()=="Let's begin!"}
                            if(intro!=null){click(intro);return}
                            val w=game.getScreen() as WorldScreen
                            w.stage.keyDown(Input.Keys.TAB);w.stage.keyUp(Input.Keys.TAB)
                            click(button("Quick Tweaks"));click(named("QuickTweaks-Home-Deployment"));back()
                            check(present("QuickTweaks-Home"));click(named("QuickTweaks-Home-Deployment"))
                            (named("Datch2-Enabled") as CheckBox).isChecked=true
                            select("Datch2-Camps","Citadel + Fort")
                            screenshot("deployment-editor.png");click(named("Datch2-Apply"));phase++
                        }
                        1 -> if(present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.deployment!=null){
                            val g=game.gameInfo!!;check(g.quickTweaks!!.units["Warrior"]!=null)
                            output.child("Datch2 deployment demo").writeString(UncivFiles.gameInfoToString(g),false)
                            val c=city();val camps=Deployment.camps(c,g.quickTweaks!!.deployment!!)
                            check(c.cityConstructions.completeConstruction(g.ruleset.units.getValue("Warrior")))
                            check(camps[0].militaryUnit?.name=="Warrior")
                            val gold=c.civ.gold
                            check(c.cityConstructions.purchaseConstruction("Warrior",-1,false))
                            check(camps[1].militaryUnit?.name=="Warrior" && c.civ.gold<gold)
                            check(camps[1].militaryUnit!!.currentMovement==0f)
                            ids=c.civ.units.getCivUnits().map {it.id}.toSet()
                            click(named("QuickTweaks-Home-Edits"));select("QuickTweaks-Filter","Deployment locations")
                            click(named("QuickTweaks-Edit-Deployment/Deployment locations"))
                            select("Datch2-Camps","Custom");click(named("Datch2-Custom"))
                            check(present("Datch2-CampPicker"))
                            val picker=named("Datch2-CampPicker")
                            check(actors(picker).none {it.name=="QuickTweaks-BackPrevious" || it.name=="QuickTweaks-BackHome"})
                            (named("Datch2-Camp-Citadel") as CheckBox).isChecked=false
                            (named("Datch2-Camp-Fort") as CheckBox).isChecked=true
                            (named("Datch2-CampSearch") as TextField).apply {setProgrammaticChangeEvents(true);text="Fort"}
                            click(named("Datch2-UseCamps"));check(present("Datch2-Editor"))
                            select("Datch2-Scope","All nations");select("Datch2-Order","Farthest first")
                            click(named("Datch2-Apply"));phase++
                        }
                        2 -> if(present("QuickTweaks-Overview")){
                            val d=game.gameInfo!!.quickTweaks!!.deployment!!
                            check(d.scope=="all" && d.farthestFirst && d.improvements==listOf("Fort"))
                            check((named("QuickTweaks-Filter") as SelectBox<*>).selected.toString()=="Deployment locations")
                            click(named("QuickTweaks-Edit-Deployment/Deployment locations"))
                            select("Datch2-Priority","City center first");select("Datch2-Order","Nearest first")
                            click(named("Datch2-Apply"));phase++
                        }
                        3 -> if(present("QuickTweaks-Overview")){
                            val g=game.gameInfo!!;check(!g.quickTweaks!!.deployment!!.campsFirst)
                            check(Deployment.destination(city(),g.ruleset.units.getValue("Warrior"))==city().getCenterTile())
                            click(named("QuickTweaks-Edit-Deployment/Deployment locations"))
                            select("Datch2-Camps","Citadel + Fort");select("Datch2-Priority","Camps first")
                            click(named("Datch2-Apply"));phase++
                        }
                        4 -> if(present("QuickTweaks-Overview")){click(button("Save as preset"));phase++}
                        5 -> {
                            (named("QuickTweaks-PresetName") as TextField).text="Datch2 mixed"
                            click(button("Save name"));phase++
                        }
                        6 -> {
                            val preset=store().list().single().preset!!
                            check(preset.formatVersion==17 && preset.entries.size==2)
                            check(QuickTweaksCatalog.preview(game.gameInfo!!,preset).all {it.problem==null})
                            home();click(named("QuickTweaks-Home-Presets"))
                            click(named("QuickTweaks-Preview-Datch2 mixed"));click(button("Apply selected"));phase++
                        }
                        7 -> if(present("QuickTweaks-Presets")){
                            check(game.gameInfo!!.version.number==1000022)
                            check(city().civ.units.getCivUnits().map {it.id}.toSet()==ids)
                            home();click(named("QuickTweaks-Home-Edits"))
                            click(named("QuickTweaks-Explain-Deployment/Deployment locations"));check(present("Zatch1-Rules"));back()
                            click(named("QuickTweaks-Reset-Deployment/Deployment locations"));click(button("Reset entry"));phase++
                        }
                        8 -> if(present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.deployment==null){
                            check(game.gameInfo!!.quickTweaks!!.units["Warrior"]!=null)
                            val g=game.gameInfo!!;val unit=g.ruleset.units.getValue("Warrior").construct(city().cityConstructions,null)!!
                            check(unit.currentTile==city().getCenterTile())
                            click(named("QuickTweaks-Home-Edits"));click(button("Reset all edits"));click(button("Reset all"));phase++
                        }
                        9 -> if(present("QuickTweaks-Home") && game.gameInfo!!.quickTweaks?.hasChanges()!=true){
                            val folder=game.files.getLocalFile("SaveFiles")
                            check(folder.child("Manual Datch2 test save").readString()=="keep manual")
                            val owned=folder.list().filter {it.name() in game.settings.quickTweaksAutomaticSaves}
                            check(owned.count {!it.name().endsWith(" (backup)")}<=5)
                            check(owned.count {it.name().endsWith(" (backup)")}<=5)
                            check(folder.list().none {it.name().endsWith(".tmp")})
                            output.child("result.txt").writeString("PASS: deployment menu and previous/apply navigation; Citadel/Fort and filtered Custom picker without duplicate Back; actual native production/purchase at ordered camps, normal purchased movement/cost; category state retained; mixed preset17/save1000022; IDs retained; Zatch1; individual/all reset and native placement restored; manual sentinel protected and default5+5 automatic caps; no .tmp remnants.",false)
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