package com.unciv.quicktweaks.conditions

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.utils.Array as GdxArray
import com.unciv.logic.GameInfo
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.comfort.FocusedSelectBox
import com.unciv.ui.components.extensions.toLabel
import com.unciv.ui.screens.basescreen.BaseScreen

/** One condition form for bundles, access and events; capability-specific fields stay disabled. */
class ConditionsTable(base: Ruleset, info: GameInfo, width: Float, private val prefix: String,
                      initial: RuleConditions, private val changed: () -> Unit) : Table() {
    private fun box(id: String, choices: List<String>, selected: String) = FocusedSelectBox<String>(BaseScreen.skin).apply {
        name = prefix + "-" + id; items = GdxArray(choices.toTypedArray())
        if (selected in choices) this.selected = selected
    }
    private val state = box("State", RuleConditions.states.keys.toList(), initial.state)
    private val tech = box("Tech", listOf("No technology condition") + base.technologies.keys.sorted(), initial.technology.ifEmpty { "No technology condition" })
    private val policy = box("Policy", listOf("No Policy / Belief condition") + (base.policies.keys + base.beliefs.keys).distinct().sorted(), initial.policy.ifEmpty { "No Policy / Belief condition" })
    private val terrain = box("Terrain", listOf("No terrain condition", "Land", "Water", "Natural Wonder") + base.terrains.keys.sorted(), initial.terrain.ifEmpty { "No terrain condition" })
    private val relation = box("Relation", RuleConditions.relationships.values.toList(), RuleConditions.relationships[initial.relationship] ?: "")
    private val nation = box("Nation", listOf("Choose nation") + info.civilizations.filter { !it.isBarbarian && !it.isSpectator() }.map { it.civName }.sorted(), initial.otherNation.ifEmpty { "Choose nation" })
    private val adjacentChoices=linkedMapOf("" to "No adjacency condition").apply {putAll(com.unciv.quicktweaks.catch5.Adjacency.filters(base))}
    private val adjacent=box("Adjacent",adjacentChoices.values.toList(),adjacentChoices[initial.adjacent] ?: initial.adjacent)
    var allowTile = true
        set(value) { field = value; terrain.isDisabled = !value; adjacent.isDisabled = !value }
    init {
        fun row(label: String, actor: Actor) {
            val line = Table(); line.add(label.toLabel()).width(width * 0.28f).left()
            line.add(actor).width(width * 0.70f).height(36f); add(line).pad(3f).row()
        }
        row("If: state", state); row("If: Technology", tech); row("If: Policy / Belief", policy)
        row("If: terrain", terrain); row("If: adjacent to", adjacent); row("If: relationship", relation); row("Other nation", nation)
        nation.isDisabled = relation.selectedIndex == 0
        val listener = object : ChangeListener() { override fun changed(event: ChangeEvent?, actor: Actor?) {
            nation.isDisabled = relation.selectedIndex == 0; changed()
        } }
        for (actor in listOf(state, tech, policy, terrain, adjacent, relation, nation)) actor.addListener(listener)
    }
    fun read() = RuleConditions(state.selected, if (tech.selectedIndex > 0) tech.selected else "",
        if (policy.selectedIndex > 0) policy.selected else "", if (allowTile && terrain.selectedIndex > 0) terrain.selected else "",
        RuleConditions.relationships.keys.elementAt(relation.selectedIndex),
        if (!nation.isDisabled && nation.selectedIndex > 0) nation.selected else "",
        if(allowTile)adjacentChoices.keys.elementAt(adjacent.selectedIndex) else "")
}
