package com.unciv.logic

import com.unciv.json.json
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unit.BaseUnit
import java.security.MessageDigest

/** Save-local values. Null means inherit, including when the inherited value is zero. */
class UnitStatOverride : IsPartOfGameInfoSerialization {
    var strength: Int? = null
    var rangedStrength: Int? = null
    var movement: Int? = null
    var range: Int? = null
    var cost: Int? = null
    var sourceFingerprint = ""
    /** Null applies to everyone; otherwise the stable saved civilization ID. */
    var targetCiv: String? = null

    fun copy() = UnitStatOverride().also {
        it.strength = strength
        it.rangedStrength = rangedStrength
        it.movement = movement
        it.range = range
        it.cost = cost
        it.sourceFingerprint = sourceFingerprint
        it.targetCiv = targetCiv
    }

    fun isEmpty() = UnitStat.entries.all { it.overrideValue(this) == null }
}

class QuickTweaks : IsPartOfGameInfoSerialization {
    var eventRules = LinkedHashMap<String, com.unciv.quicktweaks.catch3.EventRule>()
    var governorsDisabled = false
    var governorSlots = 1
    var slotsFromPolicies = false
    var religiousVictory = false
    var aiPreferences = LinkedHashMap<String, Int>()
    var happinessVictory: com.unciv.quicktweaks.datch6.HappinessVictoryRule? = null
    var governorEffects = LinkedHashMap<String, com.unciv.quicktweaks.datch5.GovernorEffectEdit>()
    var storyPopups = false
    var schemaVersion = 1
    var originalAbilities = LinkedHashMap<String, com.unciv.quicktweaks.catch2.OriginalAbilityEdit>()
    var units = LinkedHashMap<String, UnitStatOverride>()
    var objects = LinkedHashMap<String, ObjectStatOverride>()
    var defaultMyNation = false
    var testMode: com.unciv.quicktweaks.testmode.TestModeRule? = null
    var citySettings=LinkedHashMap<String,com.unciv.quicktweaks.city.CitySetting>()
    var deployment: com.unciv.quicktweaks.datch2.DeploymentRule? = null
    var navalSlot: com.unciv.quicktweaks.datch1.navalslot.NavalSlotRule? = null
    var garrison: com.unciv.quicktweaks.datch1.GarrisonRule? = null
    var waterAccess: com.unciv.quicktweaks.batch4.WaterAccessRule? = null
    var accessRules = LinkedHashMap<String, com.unciv.quicktweaks.batch3.AccessRule>()
    var abilityRules = LinkedHashMap<String, com.unciv.quicktweaks.batch2.AbilityRule>()
    var tileRules = LinkedHashMap<String, com.unciv.quicktweaks.batch1.TileRule>()

    fun hasChanges() = aiPreferences.isNotEmpty() || happinessVictory != null || governorEffects.isNotEmpty() || religiousVictory || governorSlots != 1 || slotsFromPolicies || governorsDisabled || storyPopups || citySettings.isNotEmpty() || deployment != null || navalSlot != null || garrison != null || eventRules.isNotEmpty() || originalAbilities.isNotEmpty() || testMode != null || waterAccess != null || units.isNotEmpty() || objects.isNotEmpty() || tileRules.isNotEmpty() || abilityRules.isNotEmpty() || accessRules.isNotEmpty()

    fun copy() = QuickTweaks().also { copy ->
        copy.schemaVersion = schemaVersion
        copy.governorsDisabled = governorsDisabled
        copy.governorSlots = governorSlots
        copy.slotsFromPolicies = slotsFromPolicies
        copy.religiousVictory = religiousVictory
        copy.aiPreferences.putAll(aiPreferences)
        copy.happinessVictory = happinessVictory?.copy()
        governorEffects.forEach { (role, edit) -> copy.governorEffects[role] = edit.copy() }
        copy.storyPopups = storyPopups
        eventRules.forEach { (id,rule) -> copy.eventRules[id]=rule.copy() }
        originalAbilities.forEach { (key, edit) -> copy.originalAbilities[key] = edit.copy() }
        units.forEach { (name, values) -> copy.units[name] = values.copy() }
        objects.forEach { (name, values) -> copy.objects[name] = values.copy() }
        copy.defaultMyNation = defaultMyNation
        citySettings.forEach { (id,setting)->copy.citySettings[id]=setting.copy() }
        copy.deployment = deployment?.copy()
        copy.navalSlot = navalSlot?.copy()
        copy.garrison = garrison?.copy()
        copy.waterAccess = waterAccess?.copy()
        copy.testMode = testMode?.copy()
        accessRules.forEach { (id, rule) -> copy.accessRules[id] = rule.copy() }
        tileRules.forEach { (id, rule) -> copy.tileRules[id] = rule.copy() }
        abilityRules.forEach { (id, rule) -> copy.abilityRules[id] = rule.copy() }
    }
}

/** Deliberately bounded: these are base stats, not an arbitrary ruleset patch language. */
enum class UnitStat(val label: String, val maximum: Int) {
    Strength("Strength", 1000),
    RangedStrength("Ranged strength", 1000),
    Movement("Movement", 20),
    Range("Range", 20),
    Cost("Production cost", 100000);

    fun value(unit: BaseUnit): Int = when (this) {
        Strength -> unit.strength
        RangedStrength -> unit.rangedStrength
        Movement -> unit.movement
        Range -> unit.range
        Cost -> unit.cost
    }

    fun overrideValue(values: UnitStatOverride): Int? = when (this) {
        Strength -> values.strength
        RangedStrength -> values.rangedStrength
        Movement -> values.movement
        Range -> values.range
        Cost -> values.cost
    }

    fun set(values: UnitStatOverride, value: Int?) {
        when (this) {
            Strength -> values.strength = value
            RangedStrength -> values.rangedStrength = value
            Movement -> values.movement = value
            Range -> values.range = value
            Cost -> values.cost = value
        }
    }

    fun set(unit: BaseUnit, value: Int) {
        when (this) {
            Strength -> unit.strength = value
            RangedStrength -> unit.rangedStrength = value
            Movement -> unit.movement = value
            Range -> unit.range = value
            Cost -> unit.cost = value
        }
    }
}

class QuickTweaksReviewException(
    val savedGame: GameInfo,
    val issues: LinkedHashMap<String, String>,
    val resetAll: Boolean = false
) : UncivShowableException(
    "Quick Tweaks needs review. Open Load Game and select this save to reset incompatible tweaks.\n" +
        issues.entries.joinToString("\n") { "${it.key}: ${it.value}" }
)

object QuickTweaksRules {
    // A fork-specific marker: stock 4.22.3 must reject these saves, not silently ignore tweaks.
    private val saveVersion = CompatibilityVersion(1000005, Version("4.22.3 Quick Tweaks 2", 1264))

    fun saveVersion(game: GameInfo): CompatibilityVersion =
        if (game.quickTweaks?.tileRules?.values?.any {
                it.type == "placement" && it.terrain == com.unciv.quicktweaks.batch1.TileRules.OASIS_AND_WONDERS
            } == true)
            CompatibilityVersion(1000039, Version("4.22.3 Quick Tweaks Combined placement", 1264))
        else if (game.quickTweaks?.aiPreferences?.isNotEmpty() == true)
            CompatibilityVersion(1000038, Version("4.22.3 Quick Tweaks AI preferences", 1264))
        else if (game.quickTweaks?.let { it.happinessVictory != null || it.governorEffects.isNotEmpty() ||
                it.eventRules.values.any { rule -> rule.governor != null } } == true)
            CompatibilityVersion(1000037, Version("4.22.3 Quick Tweaks Happiness and Governor effects", 1264))
        else if (game.quickTweaks?.let { it.religiousVictory || it.governorSlots != 1 || it.slotsFromPolicies ||
                it.citySettings.values.count { city -> city.governor != null } > 1 } == true)
            CompatibilityVersion(1000036, Version("4.22.3 Quick Tweaks Victory and Governor slots", 1264))
        else if (game.quickTweaks?.governorsDisabled == true)
            CompatibilityVersion(1000035, Version("4.22.3 Quick Tweaks Governor toggle", 1264))
        else if (game.quickTweaks?.citySettings?.values?.any { it.governor != null } == true)
            CompatibilityVersion(1000034, Version("4.22.3 Quick Tweaks Governors", 1264))
        else if (game.quickTweaks?.let(com.unciv.quicktweaks.eatch1.StoryPopups::usesFormat) == true)
            CompatibilityVersion(1000033, Version("4.22.3 Quick Tweaks Story popups", 1264))
        else if (game.quickTweaks?.tileRules?.get(com.unciv.quicktweaks.datch4.Redeployment.TYPE)
                ?.let(com.unciv.quicktweaks.datch4.Redeployment::usesTechnologyFormat) == true)
            CompatibilityVersion(1000032, Version("4.22.3 Quick Tweaks Redeployment technology", 1264))
        else if (game.quickTweaks?.tileRules?.containsKey(com.unciv.quicktweaks.datch4.Redeployment.TYPE) == true)
            CompatibilityVersion(1000031, Version("4.22.3 Quick Tweaks Outpost redeployment", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any(com.unciv.quicktweaks.datch3.TerrainWork::usesConditionsFormat) == true)
            CompatibilityVersion(1000030, Version("4.22.3 Quick Tweaks Terrain work conditions", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any(com.unciv.quicktweaks.datch3.TerrainWork::usesPromotionFormat) == true)
            CompatibilityVersion(1000029, Version("4.22.3 Quick Tweaks Terrain work perks", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any(com.unciv.quicktweaks.datch3.TerrainWork::usesShorelineFormat) == true)
            CompatibilityVersion(1000028, Version("4.22.3 Quick Tweaks Shoreline work", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any(com.unciv.quicktweaks.datch3.TerrainWork::usesNewFormat) == true)
            CompatibilityVersion(1000027, Version("4.22.3 Quick Tweaks Terrain work", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any { it.type == com.unciv.quicktweaks.datch3.FeaturePlanting.TYPE } == true)
            CompatibilityVersion(1000026, Version("4.22.3 Quick Tweaks Plant Features", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any { it.type == com.unciv.quicktweaks.datch3.CanalPassage.TYPE } == true)
            CompatibilityVersion(1000025, Version("4.22.3 Quick Tweaks Canal passage", 1264))
        else if (game.quickTweaks?.citySettings?.values?.any { it.deploymentOrder?.preferredTile != null } == true)
            CompatibilityVersion(1000024, Version("4.22.3 Quick Tweaks Preferred deployment tile", 1264))
        else if(game.quickTweaks?.citySettings?.isNotEmpty()==true)
            CompatibilityVersion(1000023, Version("4.22.3 Quick Tweaks City settings",1264))
        else if(game.quickTweaks?.deployment!=null)
            CompatibilityVersion(1000022, Version("4.22.3 Quick Tweaks Datch2",1264))
        else if(game.quickTweaks?.navalSlot?.area=="cityWater")
            CompatibilityVersion(1000021, Version("4.22.3 Quick Tweaks Naval slot experiment 2",1264))
        else if(game.quickTweaks?.navalSlot!=null)
            CompatibilityVersion(1000020, Version("4.22.3 Quick Tweaks Naval slot experiment",1264))
        else if (game.quickTweaks?.garrison != null)
            CompatibilityVersion(1000019, Version("4.22.3 Quick Tweaks Datch1", 1264))
        else if (game.quickTweaks?.let {com.unciv.quicktweaks.catch5.Adjacency.required(it)} == true)
            CompatibilityVersion(1000018, Version("4.22.3 Quick Tweaks Catch5", 1264))
        else if (game.quickTweaks?.let {com.unciv.quicktweaks.catch4.Catch4.required(it)} == true)
            CompatibilityVersion(1000017, Version("4.22.3 Quick Tweaks Catch4", 1264))
        else if (game.quickTweaks?.eventRules?.isNotEmpty() == true)
            CompatibilityVersion(1000016, Version("4.22.3 Quick Tweaks Catch3", 1264))
        else if (game.quickTweaks?.originalAbilities?.values?.any {it.kind!="Policy" || it.scope!="all"} == true)
            CompatibilityVersion(1000015, Version("4.22.3 Quick Tweaks Catch2 expanded", 1264))
        else if (game.quickTweaks?.originalAbilities?.isNotEmpty() == true)
            CompatibilityVersion(1000014, Version("4.22.3 Quick Tweaks Catch2", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any { it.type == "passage" } == true)
            CompatibilityVersion(1000013, Version("4.22.3 Quick Tweaks Catch1", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any { it.type == "preservation" } == true)
            CompatibilityVersion(1000012, Version("4.22.3 Quick Tweaks Feature preservation", 1264))
        else if (game.quickTweaks?.testMode != null)
            CompatibilityVersion(1000011, Version("4.22.3 Quick Tweaks test mode", 1264))
        else if (game.quickTweaks?.waterAccess != null)
            CompatibilityVersion(1000010, Version("4.22.3 Quick Tweaks water access", 1264))
        else if (game.quickTweaks?.accessRules?.isNotEmpty() == true)
            CompatibilityVersion(1000009, Version("4.22.3 Quick Tweaks access", 1264))
        else if (game.quickTweaks?.abilityRules?.isNotEmpty() == true)
            CompatibilityVersion(1000008, Version("4.22.3 Quick Tweaks abilities", 1264))
        else if (game.quickTweaks?.tileRules?.values?.any { it.type == "territory" } == true)
            CompatibilityVersion(1000007, Version("4.22.3 Quick Tweaks territory", 1264))
        else if (game.quickTweaks?.tileRules?.isNotEmpty() == true)
            CompatibilityVersion(1000006, Version("4.22.3 Quick Tweaks Batch 1", 1264))
        else if (game.quickTweaks?.hasChanges() == true) saveVersion
        else CompatibilityVersion.CURRENT_COMPATIBILITY_VERSION

    fun isTweakedSave(game: GameInfo): Boolean =
        game.quickTweaks != null && game.version.number in 1000004..1000039

    /** Copy definition fields only. Fresh lazy delegates and caches are essential here. */
    fun copyUnit(source: BaseUnit) = BaseUnit().also {
        it.name = source.name
        it.originRuleset = source.originRuleset
        it.uniques = ArrayList(source.uniques)
        // FormattedLine's definition properties are immutable.
        it.civilopediaText = source.civilopediaText.toList()
        it.cost = source.cost
        it.hurryCostModifier = source.hurryCostModifier
        it.movement = source.movement
        it.strength = source.strength
        it.rangedStrength = source.rangedStrength
        it.religiousStrength = source.religiousStrength
        it.range = source.range
        it.interceptRange = source.interceptRange
        it.unitType = source.unitType
        it.requiredTech = source.requiredTech
        it.requiredResource = source.requiredResource
        it.replacementTextForUniques = source.replacementTextForUniques
        it.promotions = HashSet(source.promotions)
        it.obsoleteTech = source.obsoleteTech
        it.upgradesTo = source.upgradesTo
        it.replaces = source.replaces
        it.uniqueTo = source.uniqueTo
        it.attackSound = source.attackSound
    }

    /** Stable across cache initialization and unordered promotion iteration. */
    fun fingerprint(unit: BaseUnit): String {
        val fields = arrayListOf(
            unit.name, unit.originRuleset, unit.unitType, unit.cost.toString(),
            unit.hurryCostModifier.toString(), unit.movement.toString(), unit.strength.toString(),
            unit.rangedStrength.toString(), unit.religiousStrength.toString(), unit.range.toString(),
            unit.interceptRange.toString(), unit.requiredTech, unit.requiredResource,
            unit.obsoleteTech, unit.upgradesTo, unit.replaces, unit.uniqueTo, unit.attackSound,
            unit.replacementTextForUniques, json().toJson(unit.uniques),
            json().toJson(ArrayList(unit.promotions.sorted()))
        )
        return MessageDigest.getInstance("SHA-256")
            .digest(json().toJson(fields).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    fun validationError(base: BaseUnit, values: UnitStatOverride): String? {
        for (stat in UnitStat.entries) {
            val value = stat.overrideValue(values) ?: continue
            // Existing unusual mod defaults may be inherited, never silently clamped.
            if (value != stat.value(base) && value !in 0..stat.maximum)
                return "${stat.label}: enter a whole number from 0 to ${stat.maximum}."
            if (stat == UnitStat.Cost && value != base.cost && value < 1)
                return "Production cost must be at least 1. Use Reset for the original value."
        }
        val strength = values.strength ?: base.strength
        val ranged = values.rangedStrength ?: base.rangedStrength
        if ((strength > 0) != (base.strength > 0) || (ranged > 0) != (base.rangedStrength > 0))
            return "Keep zero combat stats at zero and positive combat stats above zero. Changing unit roles is not supported."
        if (ranged > 0 && (values.range ?: base.range) < 1 && values.range != null)
            return "A ranged unit needs range of at least 1."
        return null
    }

    /** Validate everything before replacing anything. Called before unit/map transients. */
    fun apply(game: GameInfo, ruleset: Ruleset) {
        val tweaks = game.quickTweaks ?: return
        if (game.gameParameters.isOnlineMultiplayer && tweaks.hasChanges())
            throw UncivShowableException("Quick Tweaks is only supported in single-player games.")
        if (tweaks.schemaVersion != 1)
            throw QuickTweaksReviewException(game, linkedMapOf("Saved tweaks" to "Unsupported format"), true)
        val issues = LinkedHashMap<String, String>()
        for ((name, values) in tweaks.units) {
            val base = ruleset.units[name]
            val error = when {
                base == null -> "Unit is missing from the installed ruleset"
                values.sourceFingerprint != fingerprint(base) -> "Unit definition has changed"
                else -> validationError(base, values)
            }
            if (error != null) issues[name] = error
        }
        issues.putAll(com.unciv.quicktweaks.catch2.OriginalAbilities.issues(game, ruleset))
        issues.putAll(com.unciv.quicktweaks.catch3.EventRules.issues(game,ruleset))
        issues.putAll(com.unciv.quicktweaks.batch1.TileRules.validationIssues(tweaks, ruleset))
        issues.putAll(com.unciv.quicktweaks.batch2.AbilityRules.validationIssues(game, ruleset))
        issues.putAll(com.unciv.quicktweaks.batch3.AccessRules.issues(game, ruleset))
        if (tweaks.governorSlots !in 0..com.unciv.quicktweaks.datch5.GovernorRole.MAX_BASE_SLOTS)
            issues["Governor capacity/Governor capacity"] = "Governor slots are outside the supported range."
        if (tweaks.aiPreferences.any { (key, value) -> !com.unciv.quicktweaks.eatch2.AiPreference.valid(key, value) })
            issues["AI preferences/AI preferences"] = "Invalid AI preference."
        if (tweaks.happinessVictory?.isValid() == false)
            issues["Custom victories/Happiness"] = "Happiness Victory targets must be 1 to 100."
        for ((role, edit) in tweaks.governorEffects) {
            if (com.unciv.quicktweaks.datch5.GovernorRole.entries.none { it.name == role } || !edit.isValid())
                issues["Governor role effects/" + role] = "Invalid governor role or effects."
        }
        if (tweaks.religiousVictory && !game.isReligionEnabled())
            issues["Custom victories/Religious"] = "This campaign has religion disabled."
        for((id,setting) in tweaks.citySettings){
            val problem=if(id!=setting.cityId)"City identity does not match its saved key." else com.unciv.quicktweaks.city.CitySettings.problem(setting)
            if(problem!=null)issues["CitySettings/"+id]=problem
        }
        tweaks.deployment?.let {rule -> com.unciv.quicktweaks.datch2.Deployment.problem(rule,ruleset)?.let {
            issues["Deployment/Deployment locations"]=it
        }}
        tweaks.navalSlot?.let {rule -> com.unciv.quicktweaks.datch1.navalslot.NavalSlots.problem(rule)?.let {
            issues["NavalSlot/Naval slot (experimental)"]=it
        }}
        tweaks.garrison?.let {rule -> com.unciv.quicktweaks.datch1.GarrisonEligibility.problem(rule)?.let {
            issues["Garrison/Garrison eligibility"]=it
        }}
        tweaks.waterAccess?.let { rule -> com.unciv.quicktweaks.batch4.WaterAccess.problem(rule, ruleset)?.let {
            issues["WaterAccess/" + com.unciv.quicktweaks.batch4.WaterAccess.NAME] = it
        } }
        if (tweaks.testMode != null) com.unciv.quicktweaks.testmode.TestMode.problem(game)?.let { issues["TestMode/Testing tools"] = it }
        if (issues.isNotEmpty()) throw QuickTweaksReviewException(game, issues)
        com.unciv.quicktweaks.datch6.CustomVictories.install(tweaks, ruleset)
        for ((name, source) in ruleset.units.toMap()) {
            val copy = copyUnit(source)
            tweaks.units[name]?.takeIf { it.targetCiv == null }?.let { values ->
                for (stat in UnitStat.entries) stat.overrideValue(values)?.let { stat.set(copy, it) }
            }
            ruleset.units[name] = copy
        }
        QuickTweaksObjects.apply(game, ruleset)
        com.unciv.quicktweaks.batch2.AbilityRules.applyDefinitions(game, ruleset)
        com.unciv.quicktweaks.catch2.OriginalAbilities.apply(game, ruleset)
        game.quickTweaksUnits.clear()
        for ((name, values) in tweaks.units) {
            if (values.targetCiv == null) continue
            val civ=game.civilizations.firstOrNull {it.civID==values.targetCiv}
            val source=(if(civ?.isHuman()==true)game.quickTweaksOriginalAbilities["Unit/"+name] as? BaseUnit else null) ?: ruleset.units.getValue(name)
            val copy=copyUnit(source)
            for(stat in UnitStat.entries)stat.overrideValue(values)?.let {stat.set(copy,it)}
            copy.setRuleset(ruleset)
            game.quickTweaksUnits[name]=copy
        }
    }

    @yairm210.purity.annotations.Readonly
    fun unitFor(civ: com.unciv.logic.civilization.Civilization, name: String): BaseUnit? {
        val info = civ.gameInfo
        return if (info.quickTweaks?.units?.get(name)?.targetCiv == civ.civID)
            info.quickTweaksUnits[name] ?: info.ruleset.units[name]
        else com.unciv.quicktweaks.catch2.extensions.OriginalDefinitions.forCiv(civ,"Unit",name) as? BaseUnit ?: info.ruleset.units[name]
    }

    /** Construct an independent candidate; do not mutate the current game or its cached units. */
    fun candidate(snapshot: String, tweaks: QuickTweaks): GameInfo {
        val candidate = json().fromJson(GameInfo::class.java, snapshot)
        val previousRules = candidate.quickTweaks?.tileRules?.values?.map { it.copy() } ?: emptyList()
        candidate.quickTweaks = tweaks.copy()
        candidate.setTransients()
        com.unciv.quicktweaks.datch3.CanalPassage.validateChange(candidate, previousRules)
        com.unciv.quicktweaks.batch1.TerritoryRules.adoptLegacyWork(candidate, previousRules)
        com.unciv.quicktweaks.batch1.TerritoryRules.cancelInvalidForeignWork(candidate)
        com.unciv.quicktweaks.datch3.TerrainWork.cancelInvalid(candidate)
        for (civ in candidate.civilizations) for (unit in civ.units.getCivUnits())
            unit.currentMovement = unit.currentMovement.coerceAtMost(unit.getMaxMovement().toFloat())
        return candidate
    }
}
