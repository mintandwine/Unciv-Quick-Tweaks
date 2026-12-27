package com.unciv.quicktweaks.batch1

import com.unciv.logic.GameInfo
import com.unciv.logic.civilization.Civilization
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.civilization.diplomacy.RelationshipLevel
import com.unciv.logic.map.tile.Tile
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.GameContext
import com.unciv.models.ruleset.unique.UniqueType
import yairm210.purity.annotations.Readonly

/** Additional border permission; terrain, technology, resources and unit abilities remain independent. */
object TerritoryRules {
    val owners = linkedMapOf("cityStates" to "City-states", "majorCivs" to "Other nations", "allForeign" to "Both")
    val relationships = linkedMapOf("allied" to "Allied / Ally attitude", "friendlyOrAllied" to "Friendly or allied",
        "friendlyOnly" to "Friendly only", "notAtWar" to "Not at war", "all" to "All (including war)",
        "friendship" to "Declaration of friendship (nations)", "defensivePact" to "Defensive pact (nations)",
        "openBorders" to "Open borders granted to you (nations)")
    val builders = linkedMapOf("human" to "My nation", "all" to "All nations", "ai" to "AI nations", "cityStates" to "City-states")

    fun template(friendly: Boolean = false) = TileRule().apply {
        id = if (friendly) "city-state-friendly-access" else "city-state-allied-access"
        type = "territory"; allowed = arrayListOf("All")
        relationship = if (friendly) "friendlyOrAllied" else "allied"
    }

    fun title(rule: TileRule) = "Improve foreign territory: " + (owners[rule.territoryOwners] ?: rule.territoryOwners)
    fun description(rule: TileRule) = (builders[rule.builders] ?: rule.builders) + " may build " +
        rule.allowed.joinToString(" or ") { if (it == "All") "all improvements" else TileRules.filterLabel(it) } +
        " in " + (owners[rule.territoryOwners] ?: rule.territoryOwners) + " territory when " +
        (relationships[rule.relationship] ?: rule.relationship) +
        ". Own territory and existing Road/Fort permissions stay normal."

    fun validationError(rule: TileRule): String? = when {
        rule.territoryOwners !in owners -> "Unsupported territory owner selection."
        rule.relationship !in relationships -> "Unsupported relationship selection."
        rule.builders !in builders -> "Unsupported builder selection."
        rule.territoryOwners == "cityStates" && rule.relationship in listOf("friendship", "defensivePact", "openBorders") ->
            "Choose Other nations or Both for a treaty-based option."
        else -> null
    }

    @Readonly
    private fun builderMatches(rule: TileRule, civ: Civilization): Boolean = when (rule.builders) {
        "human" -> civ.isHuman()
        "all" -> !civ.isBarbarian && !civ.isSpectator()
        "ai" -> !civ.isHuman() && !civ.isBarbarian && !civ.isSpectator()
        "cityStates" -> civ.isCityState
        else -> false
    }

    @Readonly
    private fun eligible(rule: TileRule, civ: Civilization, owner: Civilization): Boolean {
        if (rule.type != "territory" || owner == civ || !builderMatches(rule, civ)) return false
        val targetMatches = when (rule.territoryOwners) {
            "cityStates" -> owner.isCityState
            "majorCivs" -> owner.isMajorCiv()
            "allForeign" -> owner.isCityState || owner.isMajorCiv()
            else -> false
        }
        if (!targetMatches) return false
        if (rule.relationship == "all") return true
        if (civ.isAtWarWith(owner)) return false
        if (rule.relationship == "notAtWar") return true
        val diplomacy = owner.getDiplomacyManager(civ) ?: return false
        return when (rule.relationship) {
            "allied" -> diplomacy.relationshipIgnoreAfraid() == RelationshipLevel.Ally
            "friendlyOrAllied" -> diplomacy.relationshipIgnoreAfraid() >= RelationshipLevel.Friend
            "friendlyOnly" -> diplomacy.relationshipIgnoreAfraid() == RelationshipLevel.Friend
            "friendship" -> owner.isMajorCiv() && diplomacy.hasFlag(DiplomacyFlags.DeclarationOfFriendship)
            "defensivePact" -> owner.isMajorCiv() && diplomacy.hasFlag(DiplomacyFlags.DefensivePact)
            "openBorders" -> owner.isMajorCiv() && civ.getDiplomacyManager(owner)?.hasOpenBorders == true
            else -> false
        }
    }

    /** Cheap target filter for automation; actual improvement permission is checked separately. */
    @Readonly
    fun hasAccess(civ: Civilization, tile: Tile): Boolean {
        val owner = tile.getOwner() ?: return false
        return civ.gameInfo.quickTweaks?.tileRules?.values?.any { eligible(it, civ, owner) } == true
    }

    @Readonly
    fun allows(civ: Civilization, tile: Tile, improvement: TileImprovement, context: GameContext,
               rules: Collection<TileRule> = civ.gameInfo.quickTweaks?.tileRules?.values ?: emptyList()): Boolean {
        val owner = tile.getOwner() ?: return false
        return rules.any { rule ->
            eligible(rule, civ, owner) && rule.allowed.any { TileRules.matches(improvement, it, context) }
        }
    }

    @Readonly
    fun nativeBorderPermission(civ: Civilization, tile: Tile, improvement: TileImprovement, context: GameContext): Boolean =
        tile.getOwner() == civ || improvement.hasUnique(UniqueType.CanBuildOutsideBorders, context) ||
            improvement.hasUnique(UniqueType.CanBuildJustOutsideBorders, context) && tile.neighbors.any { it.getOwner() == civ }

    @Readonly
    fun canBuildAcrossBorder(civ: Civilization, tile: Tile, improvement: TileImprovement, context: GameContext): Boolean =
        nativeBorderPermission(civ, tile, improvement, context) || allows(civ, tile, improvement, context)

    /** Only a job that borrowed this feature's permission gets its border access rechecked. */
    @Readonly
    fun canContinue(civ: Civilization, tile: Tile, improvement: TileImprovement): Boolean {
        val job = tile.improvementQueue.firstOrNull() ?: return true
        if (job.quickTweaksBuilder == null || job.improvement != improvement.name) return true
        return canBuildAcrossBorder(civ, tile, improvement, GameContext(civInfo = civ, tile = tile))
    }

    /** Migrate eligible jobs from the first territory release, without claiming native jobs. */
    fun adoptLegacyWork(game: GameInfo, rules: Collection<TileRule> = game.quickTweaks?.tileRules?.values ?: emptyList()) {
        if (rules.none { it.type == "territory" }) return
        for (civ in game.civilizations) for (unit in civ.units.getCivUnits()) {
            val tile = unit.getTile()
            val job = tile.improvementQueue.firstOrNull() ?: continue
            if (job.quickTweaksBuilder != null || tile.isMarkedForCreatesOneImprovement()) continue
            val pending = tile.getTileImprovementInProgress() ?: continue
            val context = GameContext(civInfo = civ, unit = unit, tile = tile)
            if (unit.canBuildImprovement(pending, tile) && !nativeBorderPermission(civ, tile, pending, context) &&
                allows(civ, tile, pending, context, rules)) job.quickTweaksBuilder = civ.civID
        }
    }

    /** Reset also checks unattended feature-created jobs, leaving ordinary queues intact. */
    fun cancelInvalidForeignWork(game: GameInfo) {
        for (tile in game.tileMap.values) {
            if (tile.isMarkedForCreatesOneImprovement()) continue
            val job = tile.improvementQueue.firstOrNull() ?: continue
            val builder = job.quickTweaksBuilder ?: continue
            val civ = game.civilizations.firstOrNull { it.civID == builder }
            val pending = tile.getTileImprovementInProgress()
            if (civ == null || pending == null) { tile.stopWorkingOnImprovement(); continue }
            val context = GameContext(civInfo = civ, tile = tile)
            if (nativeBorderPermission(civ, tile, pending, context)) job.quickTweaksBuilder = null
            else if (!allows(civ, tile, pending, context)) tile.stopWorkingOnImprovement()
        }
    }
}