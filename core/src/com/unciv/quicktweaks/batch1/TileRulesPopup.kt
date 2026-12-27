package com.unciv.quicktweaks.batch1

import com.badlogic.gdx.graphics.Color
import com.unciv.quicktweaks.datch4.Redeployment
import com.unciv.quicktweaks.catch1.TerrainPassage
import com.unciv.quicktweaks.catch5.Adjacency
import com.unciv.quicktweaks.datch3.CanalPassage
import com.unciv.quicktweaks.datch3.FeaturePlanting
import com.unciv.quicktweaks.datch3.TerrainConversion
import com.unciv.quicktweaks.datch3.TerrainWork
import com.unciv.quicktweaks.datch3.shoreline.ShorelineWork
import com.unciv.quicktweaks.datch3.shoreline.TerrainWorkTimesPopup
import com.unciv.quicktweaks.batch2.AbilityRules
import com.unciv.quicktweaks.zatch2.QuickTweaksShortcut
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.quicktweaks.batch1.preservation.FeaturePreservation
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox
import com.unciv.ui.components.widgets.AutoScrollPane as ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.logic.GameInfo
import com.unciv.logic.QuickTweaks
import com.unciv.logic.QuickTweaksCatalog
import com.unciv.ui.components.extensions.toCheckBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.components.input.onActivation
import com.unciv.ui.components.widgets.UncivTextField
import com.unciv.ui.screens.civilopediascreen.*
import java.util.UUID

/** Isolated UI module; all campaign writes reuse the existing recovery/save/reload transaction. */
class TileRulesPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    init {
        name = "Batch1-Rules"
        addGoodSizedLabel("Tile rules", 24).row()
        addGoodSizedLabel("This campaign only. Choose a ready-made rule or make your own.").row()
        val shortcuts = shortcuts(screen, info, category, entryName)
        fun openShortcut(shortcut: QuickTweaksShortcut) {
            if (!busy) navigateTo(shortcut.editor()) { target, current -> TileRulesPopup(target, current, category, entryName) }
        }
        for (group in shortcuts.dropLast(1)) {
            val buttons = Table()
            for (shortcut in group) {
                buttons.add(QuickTweaksManagementUi.button(shortcut.title, shortcut.actorName) {
                    openShortcut(shortcut)
                }.apply { isDisabled = !shortcut.enabled }).pad(4f)
            }
            add(buttons).row()
        }
        val rows = Table()
        val width = stageToShowOn.width * 0.72f
        val rules = info.quickTweaks?.tileRules?.values ?: emptyList()
        if (rules.isEmpty()) QuickTweaksManagementUi.text(rows, "No tile rules enabled. Open an option above, review it, then Apply.", width)
        for (rule in rules) {
            val card = Table()
            QuickTweaksManagementUi.text(card, rule.title(), width)
            QuickTweaksManagementUi.text(card, TileRules.description(rule), width)
            val actions = Table()
            actions.add(QuickTweaksManagementUi.button("Edit", "Batch1-Edit-" + rule.id) { edit(rule) }).pad(4f)
            actions.add(QuickTweaksManagementUi.button("Remove", "Batch1-Remove-" + rule.id) {
                if (!busy) QuickTweaksManagementUi.confirm(pedia, "Remove this tile rule? Existing terrain and improvements stay as they are.", "Remove rule") {
                    save((info.quickTweaks?.copy() ?: QuickTweaks()).also { it.tileRules.remove(rule.id) })
                }
            }).pad(4f)
            card.add(actions).left().row()
            rows.add(card).left().padBottom(12f).row()
        }
        add(ScrollPane(rows, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(stageToShowOn.width * 0.8f).height(stageToShowOn.height * 0.21f).row()

        add(message).width(width).row()
        addCloseButton("Close")
        for (shortcut in shortcuts.last()) {
            addButton(shortcut.title) { openShortcut(shortcut) }.actor.name = shortcut.actorName
        }
    }

    private fun edit(rule: TileRule) {
        if (!busy) navigateTo(editor(pedia, info, category, entryName, rule)) { target, current ->
            TileRulesPopup(target, current, category, entryName)
        }
    }

    companion object {
        internal fun editor(
            screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String, rule: TileRule,
        ): TileRuleEditorPopup {
            val existing = info.quickTweaks?.tileRules?.values?.firstOrNull {
                it.id == rule.id || rule.type == "placement" && it.type == "placement" && it.terrain == rule.terrain
            }
            return TileRuleEditorPopup(screen, info, category, entryName, (existing ?: rule).copy())
        }

        internal fun shortcuts(
            screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String,
        ): List<List<QuickTweaksShortcut>> {
            val ruleset = info.ruleset
            fun shortcut(title: String, id: String, keywords: String = "", enabled: Boolean = true, rule: () -> TileRule) =
                QuickTweaksShortcut(title, id, keywords, enabled) { editor(screen, info, category, entryName, rule()) }

            return listOf(
                listOf(
                    shortcut("Great Improvements on Oasis", "Batch1-Oasis", enabled = "Oasis" in ruleset.terrains, rule = TileRules::oasis),
                    shortcut("City-states protect ruins", "Batch1-Ruins", "ancient ruins",
                        TileRules.validationError(TileRules.ruins(), ruleset) == null, TileRules::ruins),
                ),
                listOf(
                    shortcut("Improve allied city-states", "Batch1-AlliedAccess") { TerritoryRules.template() },
                    shortcut("Improve friendly / allied city-states", "Batch1-FriendlyAccess") { TerritoryRules.template(true) },
                ),
                listOf(
                    shortcut("Feature preservation", "Batch1-Preservation", "keep forest jungle citadel trees") {
                        FeaturePreservation.template(ruleset)
                    },
                    shortcut("Terrain passage", "Catch1-Passage", "movement natural wonders") { TerrainPassage.template() },
                ),
                listOf(
                    shortcut(CanalPassage.NAME, "Datch3-Canal", "boats ships fort citadel", CanalPassage.improvements(ruleset).isNotEmpty()) {
                        CanalPassage.template(ruleset)
                    },
                    shortcut(FeaturePlanting.NAME, "Datch3-Plant", "planting tree trees forest jungle", FeaturePlanting.features(ruleset).isNotEmpty()) {
                        FeaturePlanting.template(ruleset)
                    },
                    shortcut(TerrainConversion.NAME, "Datch3-Convert", "terraform convert", TerrainConversion.terrains(ruleset).isNotEmpty()) {
                        TerrainConversion.template(ruleset)
                    },
                ),
                listOf(
                    shortcut(ShorelineWork.NAME, "Datch3-Shoreline", "terraform coast ocean land water land reclamation",
                        ShorelineWork.targets(ruleset).any { ruleset.terrains[it]?.isCoast == true }) {
                        ShorelineWork.template(ruleset)
                    },
                    shortcut(Redeployment.TITLE, "Datch4-Redeployment", "airlift airport transfer road outposts") {
                        Redeployment.template(ruleset)
                    },
                ),
                listOf(
                    shortcut("New placement rule", "Batch1-NewPlacement") {
                        TileRule().apply {
                            id = UUID.randomUUID().toString()
                            terrain = ruleset.terrains.keys.sorted().first()
                        }
                    },
                    shortcut("New protection rule", "Batch1-NewProtection") {
                        TileRule().apply { id = UUID.randomUUID().toString(); type = "protection" }
                    },
                    shortcut("New territory rule", "Batch1-NewTerritory") {
                        TerritoryRules.template().apply { id = UUID.randomUUID().toString() }
                    },
                ),
            )
        }
    }
}

class TileRuleEditorPopup(screen: BaseScreen, info: GameInfo, category: CivilopediaCategories, entryName: String,
                          private val draft: TileRule)
    : QuickTweaksSavePopup(screen, info, category, entryName) {
    private val base = QuickTweaksCatalog.baseline(info)
    init {
        name = "Batch1-Editor"
        val width = stageToShowOn.width * 0.72f
        addGoodSizedLabel(when (draft.type) {
            TerrainPassage.TYPE -> "Terrain passage"
            CanalPassage.TYPE -> CanalPassage.NAME
            FeaturePlanting.TYPE -> FeaturePlanting.NAME
            TerrainConversion.TYPE -> TerrainConversion.NAME
            Redeployment.TYPE -> Redeployment.TITLE
            ShorelineWork.TYPE -> ShorelineWork.NAME
            FeaturePreservation.TYPE -> "Feature preservation"
            "placement" -> "Improvement placement"
            "territory" -> "Foreign territory access"
            else -> "Automated worker protection"
        }, 24).row()
        if (draft.type == TerrainPassage.TYPE) {
            addGoodSizedLabel("Allow ordinary movement onto selected impassable terrain. Borders, stacking and land/water rules still apply.").row()
            selector("Terrain", "Catch1-Terrain", TerrainPassage.terrains(base), draft.terrain, width) { draft.terrain = it }
            selector("Units", "Catch1-Units", AbilityRules.targets("Unit", base), draft.unitTarget, width) { draft.unitTarget = it }
            selector("Applies to", "Catch1-Scope", FeaturePreservation.scopes, draft.builders, width) { draft.builders = it }
            addGoodSizedLabel("For a Citadel on a Natural wonder, also add a placement rule allowing Great Improvements there.").row()
        } else if (draft.type == Redeployment.TYPE) {
            addGoodSizedLabel("Transfer units between owned outposts or eligible cities. The transfer spends the Unit's remaining turn.").width(width).row()
            selector("Units", "Datch4-Units", Redeployment.targets(base), draft.unitTarget, width) { draft.unitTarget = it }
            selector("Connection", "Datch4-Connection", linkedMapOf("road" to "Road or Railroad", "direct" to "Direct transfer"),
                if (draft.redeployByRoad) "road" else "direct", width) { draft.redeployByRoad = it == "road" }
            requiredTechnology("Datch4-WorkTech", width)
            allowedChoices(width, stageToShowOn.height * 0.24f)
        } else if (draft.type == CanalPassage.TYPE) {
            addGoodSizedLabel("Ships can use selected Improvements on passable land.").width(width).row()
            selector("Applies to", "Datch3-Scope", FeaturePreservation.scopes, draft.builders, width) { draft.builders = it }
            allowedChoices(width, stageToShowOn.height * 0.18f)
        } else if (TerrainWork.isRule(draft.type)) {
            val shoreline = draft.type == ShorelineWork.TYPE
            val help = when (draft.type) {
                FeaturePlanting.TYPE -> "Add Features on compatible land you own."
                ShorelineWork.TYPE -> "Flood or reclaim adjacent tiles you own. The target's contents are cleared."
                else -> "Change compatible base terrain on tiles you own."
            }
            addGoodSizedLabel(help).width(width).row()
            selector("Units", "Datch3-Planters", TerrainWork.units(draft.type, base), draft.unitTarget, width) { draft.unitTarget = it }
            if (base.unitPromotions.isNotEmpty()) {
                val promotions = linkedMapOf("" to "None")
                for (name in base.unitPromotions.keys.sorted()) promotions[name] = name
                selector("Promotion perk", "Datch3-WorkPromotion", promotions, draft.workPromotion, width) {
                    draft.workPromotion = it
                }
            }
            requiredTechnology("Datch3-WorkTech", width)
            val adjacent = linkedMapOf("" to "No adjacency condition").apply { putAll(Adjacency.filters(base)) }
            selector("Target adjacent to", "Datch3-WorkAdjacent", adjacent, draft.workAdjacent, width) {
                draft.workAdjacent = it
            }
            val durations = TerrainWork.durations.associate { it.toString() to TerrainWork.duration(it) }
            selector(if (shoreline) "Flood time" else "Work time", "Datch3-WorkTime", durations,
                draft.workTurns.toString(), width) { draft.workTurns = it.toInt() }
            if (shoreline) {
                selector("Reclaim time", "Datch3-ReclaimTime", durations, draft.reclaimTurns.toString(), width) {
                    draft.reclaimTurns = it.toInt()
                }
                add("Random bonus resource".toCheckBox(draft.rollBonusResource) {
                    draft.rollBonusResource = it
                }.apply { name = "Datch3-RollResource" }).pad(4f).row()
            }
            allowedChoices(width, stageToShowOn.height * 0.20f)
            add(QuickTweaksManagementUi.button("Work time by terrain", "Datch3-EditWorkTimes") {
                TerrainWorkTimesPopup(pedia, draft, base).open(force = true)
            }).pad(4f).row()
        } else if (draft.type == FeaturePreservation.TYPE) {
            addGoodSizedLabel("Keep Features when selected improvements are built. Placement rights and manual removal remain unchanged.").row()
            selector("Features", "Batch1-Features", FeaturePreservation.features(base), draft.terrain, width) { draft.terrain = it }
            selector("Applies to", "Batch1-PreservationScope", FeaturePreservation.scopes, draft.builders, width) { draft.builders = it }
            allowedChoices(width, stageToShowOn.height * 0.23f)
        } else if (draft.type == "placement") {
            addGoodSizedLabel("Choose terrain and the only improvements allowed there. Other requirements (technology, resources, worker abilities) still apply.").row()
            val terrainOptions = TileRules.terrainOptions(base)
            val terrain = SelectBox<String>(skin).apply {
                name = "Batch1-Terrain"; items = com.badlogic.gdx.utils.Array(terrainOptions.map { TileRules.terrainLabel(it) }.toTypedArray())
                selected = TileRules.terrainLabel(draft.terrain)
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) { draft.terrain = terrainOptions[selectedIndex] }
                })
            }
            add(terrain).width(width).pad(5f).row()
            add("Preserve this terrain feature when improving".toCheckBox(draft.preserveTerrain) { draft.preserveTerrain = it }
                .apply { name = "Batch1-Preserve" }).left().pad(4f).row()
            add("Keep normal road construction".toCheckBox(draft.allowRoads) { draft.allowRoads = it }
                .apply { name = "Batch1-Roads" }).left().pad(4f).row()
            allowedChoices(width, stageToShowOn.height * 0.23f)
        } else if (draft.type == "territory") {
            addGoodSizedLabel("Permit work in selected foreign territory. Your tiles and existing Road/Fort permissions stay normal.").row()
            selector("Territory owner", "Batch1-Owners", TerritoryRules.owners, draft.territoryOwners, width) { draft.territoryOwners = it }
            selector("Relationship", "Batch1-Relationship", TerritoryRules.relationships, draft.relationship, width) { draft.relationship = it }
            selector("Who may build", "Batch1-Builders", TerritoryRules.builders, draft.builders, width) { draft.builders = it }
            addGoodSizedLabel("City-states use influence/alliance. Other nations use attitude or treaties. Border entry and other build requirements still apply.").row()
            allowedChoices(width, stageToShowOn.height * 0.17f)
        } else {
            addGoodSizedLabel("Protect an existing improvement from automated replacement or removal. Human manual orders remain available.").row()
            val labels = linkedMapOf("@ruins" to "Ancient ruins and equivalents", "Great Improvement" to "Great Improvements",
                "All" to "Any existing improvement")
            base.tileImprovements.values.filter { TileRules.isRegular(it) }.sortedBy { it.name }.forEach { labels[it.name] = it.name }
            val filters = labels.keys.toList()
            val protected = SelectBox<String>(skin).apply {
                name = "Batch1-Protected"
                items = com.badlogic.gdx.utils.Array(labels.values.toTypedArray())
                selectedIndex = filters.indexOf(draft.protectedImprovement).coerceAtLeast(0)
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) { draft.protectedImprovement = filters[selectedIndex] }
                })
            }
            addGoodSizedLabel("What to protect:").row()
            add(protected).width(width).pad(6f).row()
            val scopes = TileRules.workerScopes.keys.toList()
            val workers = SelectBox<String>(skin).apply {
                name = "Batch1-Workers"; items = com.badlogic.gdx.utils.Array(TileRules.workerScopes.values.toTypedArray())
                selectedIndex = scopes.indexOf(draft.workers).coerceAtLeast(0)
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) { draft.workers = scopes[selectedIndex] }
                })
            }
            addGoodSizedLabel("Which workers:").row()
            add(workers).width(width).pad(6f).row()
            add("Allow roads and repairs that leave the improvement intact".toCheckBox(draft.allowRoads) { draft.allowRoads = it }
                .apply { name = "Batch1-Roads" }).left().pad(6f).row()
        }
        add(message).width(width).pad(5f).row()
        addCloseButton("Cancel")
        addButton("Apply and reload") {
            if (!busy) {
                val error = TileRules.validationError(draft, base)
                if (error != null) { message.setText(error); pack() }
                else {
                    val tweaks = info.quickTweaks?.copy() ?: QuickTweaks()
                    TileRules.upsert(tweaks, draft)
                    save(tweaks)
                }
            }
        }.actor.name = "Batch1-Apply"
    }

    private fun requiredTechnology(actorName: String, width: Float) {
        val technologies = linkedMapOf("" to "None")
        for (name in base.technologies.keys.sorted()) technologies[name] = name
        selector("Required Technology", actorName, technologies, draft.workTechnology, width) { draft.workTechnology = it }
    }

    private fun selector(label: String, actorName: String, choices: Map<String, String>, current: String, width: Float, changed: (String) -> Unit) {
        val keys = choices.keys.toList()
        val box = FocusedSelectBox<String>(skin).apply {
            name = actorName
            items = com.badlogic.gdx.utils.Array(choices.values.toTypedArray())
            selectedIndex = keys.indexOf(current).coerceAtLeast(0)
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) { changed(keys[selectedIndex]) }
            })
        }
        val row = Table()
        row.add(label.toLabel()).left().width(width * 0.28f).padRight(8f)
        row.add(box).width(width * 0.72f).height(38f)
        add(row).pad(4f).row()
    }

    private fun allowedChoices(width: Float, height: Float) {
        val redeploy = draft.type == Redeployment.TYPE
        val canal = draft.type == CanalPassage.TYPE
        val plant = draft.type == FeaturePlanting.TYPE
        val terrainWork = TerrainWork.isRule(draft.type)
        val improvements = CanalPassage.improvements(base)
        val search = UncivTextField(when {
            redeploy -> "Search Improvements or City buildings"
            plant -> "Search Features"
            terrainWork -> "Search terrains"
            canal -> "Search improvements"
            else -> "Search improvements or categories"
        }).apply { name = "Batch1-Search" }
        val choices = Table()
        val filters = when {
            terrainWork -> TerrainWork.targets(draft.type, base)
            redeploy -> Redeployment.endpoints(base)
            canal -> improvements
            draft.type == "territory" -> listOf("All", "Great Improvement") + improvements
            else -> listOf("Great Improvement", "All") + improvements
        }
        fun label(filter: String) = when {
            redeploy -> Redeployment.label(filter)
            terrainWork -> filter
            filter == "All" -> "All improvements"
            else -> TileRules.filterLabel(filter)
        }
        fun refresh() {
            choices.clear()
            for (filter in filters.filter { label(it).contains(search.text.trim(), true) }) {
                choices.add(label(filter).toCheckBox(filter in draft.allowed) { checked ->
                    if (checked) { if (filter !in draft.allowed) draft.allowed.add(filter) }
                    else {
                        draft.allowed.remove(filter)
                        if (terrainWork && draft.type != ShorelineWork.TYPE) draft.workTimes.remove(filter)
                    }
                }.apply { name = "Batch1-Allow-" + filter }).left().pad(3f).row()
            }
        }
        if (canal) {
            val shortcuts = Table()
            for (name in listOf("Citadel", "Fort").filter { it in improvements }) {
                shortcuts.add(QuickTweaksManagementUi.button("$name only", "Datch3-Only-" + name) {
                    draft.allowed = arrayListOf(name)
                    search.text = name
                    refresh()
                }).pad(4f)
            }
            add(shortcuts).row()
        }
        addGoodSizedLabel(when {
            plant -> "Features to plant"
            terrainWork -> "Allowed destinations"
            canal -> "Canal Improvements"
            else -> "Allowed choices (any checked choice):"
        }).row()
        search.addListener(object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) { refresh() } })
        add(search).width(width).pad(4f).row()
        add(ScrollPane(choices, skin).apply { setScrollingDisabled(true, false); setFadeScrollBars(false) })
            .width(width).height(height).row()
        refresh()
    }
}
