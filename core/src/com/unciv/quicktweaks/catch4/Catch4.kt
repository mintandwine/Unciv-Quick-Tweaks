package com.unciv.quicktweaks.catch4

import com.unciv.logic.QuickTweaks
import com.unciv.models.ruleset.unique.Unique
import com.unciv.models.ruleset.unique.UniqueType

/** Only newer features need a newer save/preset marker; legacy presets remain readable. */
object Catch4 {
    fun required(t: QuickTweaks) = t.originalAbilities.values.any { it.kind in setOf("Unit","Building","Nation") } ||
        t.eventRules.values.any { it.event !in setOf("improvement","building","adopt","research","golden") ||
            it.effect !in setOf("claim","grant") || it.terrain.isNotEmpty() || it.relationship != "always" } ||
        t.accessRules.values.any { it.conditions.policy.isNotEmpty() } ||
        t.abilityRules.values.any { r -> r.conditions.any { Unique(it).type in setOf(UniqueType.ConditionalAfterPolicyOrBelief,UniqueType.ConditionalQuickTweaksRelationship) } }
}
