package com.unciv.quicktweaks.batch3

import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.civilization.Civilization
import com.unciv.models.ruleset.Ruleset
import com.unciv.quicktweaks.conditions.RuleConditions
import yairm210.purity.annotations.Readonly

/** Saved field names remain compatible; shared validation and live native conditions do the work. */
class AccessConditions : IsPartOfGameInfoSerialization {
    var state = "Always"
    var technology = ""
    var policy = ""
    var relationship = "always"
    var otherNation = ""
    fun selection() = RuleConditions(state, technology, policy, relationship = relationship, otherNation = otherNation)
    fun set(selection: RuleConditions) {
        state=selection.state;technology=selection.technology;policy=selection.policy
        relationship=selection.relationship;otherNation=selection.otherNation
    }
    fun copy() = AccessConditions().also { it.set(selection()) }
    @delegate:Transient private val native by lazy {
        com.unciv.models.ruleset.unique.Unique(com.unciv.quicktweaks.batch2.AbilityRules.compose("Can move after attacking",selection().tags()))
    }
    @Readonly fun matches(civ: Civilization) = native.conditionalsApply(civ.state)
    fun problem(ruleset: Ruleset) = selection().problem(ruleset, false)
    fun description() = selection().description()
    companion object { val relationships get() = RuleConditions.relationships }
}
