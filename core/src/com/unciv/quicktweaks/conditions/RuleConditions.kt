package com.unciv.quicktweaks.conditions

import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.civilization.diplomacy.RelationshipLevel
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unique.*
import com.unciv.models.ruleset.validation.UniqueValidator
import yairm210.purity.annotations.Readonly

/** Editor adapter only: existing save fields and native condition strings stay authoritative. */
data class RuleConditions(
    var state: String = "Always", var technology: String = "", var policy: String = "",
    var terrain: String = "", var relationship: String = "always", var otherNation: String = "", var adjacent: String = ""
) {
    // Allocates an owned result list without mutating the selection or game.
    @Readonly @Suppress("purity") fun tags(): List<String> = listOfNotNull(
        states[state]?.takeIf {it.isNotEmpty()},
        technology.takeIf {it.isNotEmpty()}?.let {"after discovering ["+it+"]"},
        policy.takeIf {it.isNotEmpty()}?.let {"after adopting ["+it+"]"},
        terrain.takeIf {it.isNotEmpty()}?.let {"in ["+it+"] tiles"},
        adjacent.takeIf {it.isNotEmpty()}?.let {"in tiles adjacent to ["+it+"] tiles"},
        if(relationship=="always")null else "when our relationship with ["+otherNation+"] is ["+relationship+"]"
    )
    fun problem(ruleset: Ruleset, allowTile: Boolean = true): String? = when {
        state !in states -> "Choose a supported state condition."
        technology.isNotEmpty() && technology !in ruleset.technologies -> "Condition Technology is missing."
        policy.isNotEmpty() && policy !in ruleset.policies && policy !in ruleset.beliefs -> "Condition Policy / Belief is missing."
        relationship !in relationships -> "Choose a supported relationship condition."
        relationship != "always" && otherNation !in ruleset.nations -> "Choose the other nation for this condition."
        (terrain.isNotEmpty() || adjacent.isNotEmpty()) && !allowTile -> "This target has no reliable tile context."
        else -> validate(tags(), ruleset, allowTile)
    }
    @Readonly fun matches(context: GameContext) = Unique("Can move after attacking" + tags().joinToString("") { " <" + it + ">" }).conditionalsApply(context)
    fun description() = tags().joinToString(" AND ").ifEmpty { "Always" }

    companion object {
        val states = linkedMapOf("Always" to "", "During a Golden Age" to "during a Golden Age",
            "Outside a Golden Age" to "when not in a Golden Age", "At war" to "when at war", "At peace" to "when not at war")
        val relationships = linkedMapOf("always" to "No relationship condition", "allied" to "Allied / Ally attitude",
            "friendly" to "Friendly or allied", "friendship" to "Declaration of friendship", "pact" to "Defensive pact",
            "peace" to "Not at war", "capital" to "Currently own their original capital")
        val types = setOf(UniqueType.ConditionalGoldenAge, UniqueType.ConditionalNotGoldenAge,
            UniqueType.ConditionalWar, UniqueType.ConditionalNotWar, UniqueType.ConditionalTech,
            UniqueType.ConditionalAfterPolicyOrBelief, UniqueType.ConditionalInTiles, UniqueType.ConditionalAdjacentTo, UniqueType.ConditionalQuickTweaksRelationship)

        fun fromTags(tags: List<String>): RuleConditions = RuleConditions().apply {
            state = states.entries.firstOrNull { it.value.isNotEmpty() && it.value in tags }?.key ?: "Always"
            for (tag in tags) {
                val u = Unique(tag)
                when (u.type) {
                    UniqueType.ConditionalTech -> technology = u.params[0]
                    UniqueType.ConditionalAfterPolicyOrBelief -> policy = u.params[0]
                    UniqueType.ConditionalInTiles -> terrain = u.params[0]
                    UniqueType.ConditionalAdjacentTo -> adjacent = u.params[0]
                    UniqueType.ConditionalQuickTweaksRelationship -> { otherNation = u.params[0]; relationship = u.params[1] }
                    else -> Unit
                }
            }
        }
        fun validate(tags: List<String>, ruleset: Ruleset, allowTile: Boolean): String? {
            if (tags.size > 12) return "Keep at most 12 shared conditions."
            for (tag in tags) {
                val u = Unique(tag)
                if (u.type !in types) return "Unsupported shared condition."
                if (u.type in setOf(UniqueType.ConditionalInTiles,UniqueType.ConditionalAdjacentTo) && !allowTile) return "Tile conditions need a Unit, Improvement or located event."
                if (u.type == UniqueType.ConditionalQuickTweaksRelationship &&
                    (u.params.getOrNull(0) !in ruleset.nations || u.params.getOrNull(1) !in relationships.keys - "always"))
                    return "Choose a valid other nation and relationship."
                if (UniqueValidator(ruleset).checkUnique(u, null).isNotOK()) return "A condition references missing or invalid content."
            }
            return null
        }
        @Readonly fun relationshipMatches(civ: Civilization, otherName: String, relation: String): Boolean {
            val other = civ.gameInfo.civilizations.firstOrNull { it.civName == otherName } ?: return false
            if (other == civ) return false
            if (relation == "capital") return civ.cities.any { it.isOriginalCapital && it.foundingCivObject == other }
            if (civ.isAtWarWith(other)) return false
            if (relation == "peace") return true
            val diplomacy = other.getDiplomacyManager(civ) ?: return false
            return when (relation) {
                "allied" -> diplomacy.relationshipIgnoreAfraid() == RelationshipLevel.Ally
                "friendly" -> diplomacy.relationshipIgnoreAfraid() >= RelationshipLevel.Friend
                "friendship" -> diplomacy.hasFlag(DiplomacyFlags.DeclarationOfFriendship)
                "pact" -> diplomacy.hasFlag(DiplomacyFlags.DefensivePact)
                else -> false
            }
        }
    }
}
