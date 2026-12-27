package com.unciv.logic

import com.unciv.quicktweaks.eatch1.StoryPopups
import com.unciv.quicktweaks.datch5.GovernorRole
import com.unciv.quicktweaks.datch6.CustomVictories
import com.unciv.quicktweaks.datch6.HappinessVictoryRule
import com.unciv.quicktweaks.datch5.GovernorEffectEdit
import com.unciv.quicktweaks.eatch2.AiPreference

import com.badlogic.gdx.files.FileHandle
import com.unciv.json.json
import com.unciv.quicktweaks.batch1.TileRule
import com.unciv.quicktweaks.batch1.TileRules
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Data-only edit. General entries are portable; City entries explicitly validate campaign/City identity. */
class QuickTweakEntry {
    var eventRule: com.unciv.quicktweaks.catch3.EventRule? = null
    var originalAbility: com.unciv.quicktweaks.catch2.OriginalAbilityEdit? = null
    var kind = ""
    var name = ""
    var scope = "all" // all, my, or nation (a specific nation name)
    var nation = ""
    var values = LinkedHashMap<String, Double>()
    var accessRule: com.unciv.quicktweaks.batch3.AccessRule? = null
    var citySetting: com.unciv.quicktweaks.city.CitySetting? = null
    var deployment: com.unciv.quicktweaks.datch2.DeploymentRule? = null
    var navalSlot: com.unciv.quicktweaks.datch1.navalslot.NavalSlotRule? = null
    var garrison: com.unciv.quicktweaks.datch1.GarrisonRule? = null
    var waterAccess: com.unciv.quicktweaks.batch4.WaterAccessRule? = null
    var testMode: com.unciv.quicktweaks.testmode.TestModeRule? = null
    var tileRule: TileRule? = null
    var abilityRule: com.unciv.quicktweaks.batch2.AbilityRule? = null
    fun copy() = QuickTweakEntry().also {
        it.eventRule=eventRule?.copy()
        it.originalAbility = originalAbility?.copy(); it.kind = kind; it.name = name; it.scope = scope; it.nation = nation
        it.values.putAll(values)
        it.accessRule = accessRule?.copy()
        it.citySetting = citySetting?.copy()
        it.deployment = deployment?.copy()
        it.navalSlot = navalSlot?.copy()
        it.garrison = garrison?.copy()
        it.waterAccess = waterAccess?.copy()
        it.testMode = testMode?.copy()
        it.tileRule = tileRule?.copy()
        it.abilityRule = abilityRule?.copy()
    }
    fun key() = citySetting?.let {kind+"/"+it.cityId} ?: navalSlot?.let {kind+"/"+com.unciv.quicktweaks.datch1.navalslot.NavalSlots.NAME} ?: eventRule?.let { kind+"/"+it.id } ?: originalAbility?.let { kind + "/" + com.unciv.quicktweaks.catch2.OriginalAbilities.key(it) } ?: QuickTweaksObjects.key(kind, accessRule?.id ?: abilityRule?.id ?: tileRule?.id ?: name)
}

class QuickTweaksPreset {
    var formatVersion = 1
    var name = ""
    var sourceRuleset = ""
    var sourceMods = ArrayList<String>()
    var entries = ArrayList<QuickTweakEntry>()
}

data class QuickTweakPreview(val entry: QuickTweakEntry, val problem: String?)
data class QuickTweaksPresetFile(val filename: String, val preset: QuickTweaksPreset?, val problem: String?)

/** Shared bridge used by the overview, presets, compatibility preview, and reset. */
object QuickTweaksCatalog {
    fun baseline(info: GameInfo) = RulesetCache.getComplexRuleset(info.gameParameters)

    fun entries(info: GameInfo): List<QuickTweakEntry> {
        val tweaks = info.quickTweaks ?: return emptyList()
        val entries = ArrayList<QuickTweakEntry>()
        for ((name, patch) in tweaks.units) {
            val entry = QuickTweakEntry().also { it.kind = "Unit"; it.name = name }
            for (stat in UnitStat.entries) stat.overrideValue(patch)?.let { entry.values[stat.name] = it.toDouble() }
            if (patch.targetCiv != null) {
                val civ = info.civilizations.firstOrNull { it.civID == patch.targetCiv }
                entry.scope = if (civ?.isHuman() == true) "my" else "nation"
                entry.nation = civ?.civName ?: "Missing nation"
            }
            if (entry.values.isNotEmpty()) entries.add(entry)
        }
        for ((key, patch) in tweaks.objects) {
            val entry = QuickTweakEntry().also {
                it.kind = key.substringBefore('/'); it.name = key.substringAfter('/')
                it.values.putAll(patch.values)
                if (it.kind == "Nation") { it.scope = "nation"; it.nation = it.name }
            }
            if (entry.values.isNotEmpty()) entries.add(entry)
        }
        for (rule in tweaks.tileRules.values)
            entries.add(QuickTweakEntry().also { it.kind = TileRules.KIND; it.name = rule.title(); it.tileRule = rule.copy() })
        for (rule in tweaks.abilityRules.values)
            entries.add(QuickTweakEntry().also { it.kind = com.unciv.quicktweaks.batch2.AbilityRules.KIND; it.name = rule.name; it.abilityRule = rule.copy() })
        for (rule in tweaks.accessRules.values)
            entries.add(QuickTweakEntry().also { it.kind = com.unciv.quicktweaks.batch3.AccessRules.KIND; it.name = rule.name; it.accessRule = rule.copy() })
        for(setting in tweaks.citySettings.values)entries.add(QuickTweakEntry().also {
            it.kind=com.unciv.quicktweaks.city.CitySettings.KIND
            it.name=com.unciv.quicktweaks.city.CitySettings.find(info,setting.cityId)?.name ?: setting.cityName
            it.citySetting=setting.copy()
        })
        tweaks.deployment?.let {rule -> entries.add(QuickTweakEntry().also {
            it.kind=com.unciv.quicktweaks.datch2.Deployment.KIND
            it.name=com.unciv.quicktweaks.datch2.Deployment.NAME;it.deployment=rule.copy()
        })}
        tweaks.navalSlot?.let {rule -> entries.add(QuickTweakEntry().also {
            it.kind=com.unciv.quicktweaks.datch1.navalslot.NavalSlots.KIND
            it.name=com.unciv.quicktweaks.datch1.navalslot.NavalSlots.NAME;it.navalSlot=rule.copy()
        })}
        tweaks.garrison?.let {rule -> entries.add(QuickTweakEntry().also {
            it.kind=com.unciv.quicktweaks.datch1.GarrisonEligibility.KIND
            it.name=com.unciv.quicktweaks.datch1.GarrisonEligibility.NAME;it.garrison=rule.copy()
        })}
        tweaks.waterAccess?.let { rule -> entries.add(QuickTweakEntry().also {
            it.kind = com.unciv.quicktweaks.batch4.WaterAccess.KIND; it.name = com.unciv.quicktweaks.batch4.WaterAccess.NAME; it.waterAccess = rule.copy()
        }) }
        tweaks.testMode?.let { rule -> entries.add(QuickTweakEntry().also {
            it.kind = com.unciv.quicktweaks.testmode.TestMode.KIND; it.name = com.unciv.quicktweaks.testmode.TestMode.NAME; it.testMode = rule.copy()
        }) }
        for (edit in tweaks.originalAbilities.values) entries.add(QuickTweakEntry().also {
            it.kind = com.unciv.quicktweaks.catch2.OriginalAbilities.KIND; it.name = edit.name; it.originalAbility = edit.copy()
        })
        if (tweaks.governorSlots != 1 || tweaks.slotsFromPolicies) entries.add(QuickTweakEntry().also {
            it.kind = GovernorRole.CAPACITY_KIND; it.name = GovernorRole.CAPACITY_KIND
            it.values[GovernorRole.BASE] = tweaks.governorSlots.toDouble()
            it.values[GovernorRole.POLICIES] = if (tweaks.slotsFromPolicies) 1.0 else 0.0
        })
        for ((role, edit) in tweaks.governorEffects) entries.add(QuickTweakEntry().also {
            it.kind = GovernorEffectEdit.KIND; it.name = role; it.values.putAll(edit.values())
        })
        if (tweaks.aiPreferences.isNotEmpty()) entries.add(QuickTweakEntry().also { entry ->
            entry.kind = AiPreference.KIND; entry.name = AiPreference.KIND
            tweaks.aiPreferences.forEach { (key, value) -> entry.values[key] = value.toDouble() }
        })
        tweaks.happinessVictory?.let { rule -> entries.add(QuickTweakEntry().also {
            it.kind = CustomVictories.KIND; it.name = CustomVictories.HAPPINESS
            it.values["goldenAges"] = rule.goldenAges.toDouble()
            it.values["celebrations"] = rule.celebrations.toDouble()
        }) }
        if (tweaks.religiousVictory) entries.add(QuickTweakEntry().also {
            it.kind = CustomVictories.KIND; it.name = CustomVictories.RELIGIOUS
        })
        if (tweaks.governorsDisabled) entries.add(QuickTweakEntry().also {
            it.kind = GovernorRole.SETTINGS_KIND; it.name = GovernorRole.DISABLED_NAME; it.scope = "all"
        })
        if (tweaks.storyPopups) entries.add(QuickTweakEntry().also {
            it.kind = StoryPopups.KIND; it.name = StoryPopups.ENABLED_NAME; it.scope = "my"
        })
        for(rule in tweaks.eventRules.values) entries.add(QuickTweakEntry().also {
            it.kind=com.unciv.quicktweaks.catch3.EventRules.KIND;it.name=rule.name;it.eventRule=rule.copy()
        })
        return entries.sortedWith(compareBy({ it.kind }, { it.name }))
    }

    fun capture(info: GameInfo, name: String) = QuickTweaksPreset().also {
        it.name = validName(name)
        it.sourceRuleset = info.gameParameters.baseRuleset
        it.sourceMods.addAll(info.gameParameters.mods)
        it.entries.addAll(entries(info).map { entry -> entry.copy() })
        if (it.entries.any { entry -> entry.kind == TileRules.KIND }) it.formatVersion = 2
        if (it.entries.any { entry -> entry.abilityRule != null }) it.formatVersion = 3
        if (it.entries.any { entry -> entry.accessRule != null }) it.formatVersion = 4
        if (it.entries.any { entry -> entry.waterAccess != null }) it.formatVersion = 5
        if (it.entries.any { entry -> entry.testMode != null }) it.formatVersion = 6
        if (it.entries.any { entry -> entry.tileRule?.type == "preservation" }) it.formatVersion = 7
        if (it.entries.any { entry -> entry.tileRule?.type == "passage" }) it.formatVersion = 8
        if (it.entries.any { entry -> entry.originalAbility != null }) it.formatVersion = 9
        if (it.entries.any { entry -> entry.originalAbility?.let {edit -> edit.kind!="Policy" || edit.scope!="all"} == true }) it.formatVersion = 10
        if(it.entries.any {entry -> entry.eventRule!=null})it.formatVersion=11
        if(info.quickTweaks?.let {t -> com.unciv.quicktweaks.catch4.Catch4.required(t)}==true)it.formatVersion=12
        if(info.quickTweaks?.let {t -> com.unciv.quicktweaks.catch5.Adjacency.required(t)}==true)it.formatVersion=13
        if(info.quickTweaks?.garrison!=null)it.formatVersion=14
        if(info.quickTweaks?.navalSlot!=null)it.formatVersion=15
        if(info.quickTweaks?.navalSlot?.area=="cityWater")it.formatVersion=16
        if(info.quickTweaks?.deployment!=null)it.formatVersion=17
        if(info.quickTweaks?.citySettings?.isNotEmpty()==true)it.formatVersion=18
        if (it.entries.any { entry -> entry.citySetting?.deploymentOrder?.preferredTile != null }) it.formatVersion = 19
        if (it.entries.any { entry -> entry.tileRule?.type == com.unciv.quicktweaks.datch3.CanalPassage.TYPE })
            it.formatVersion = 20
        if (it.entries.any { entry -> entry.tileRule?.type == com.unciv.quicktweaks.datch3.FeaturePlanting.TYPE })
            it.formatVersion = 21
        if (it.entries.any { entry -> entry.tileRule?.let(com.unciv.quicktweaks.datch3.TerrainWork::usesNewFormat) == true })
            it.formatVersion = 22
        if (it.entries.any { entry -> entry.tileRule?.let(com.unciv.quicktweaks.datch3.TerrainWork::usesShorelineFormat) == true })
            it.formatVersion = 23
        if (it.entries.any { entry -> entry.tileRule?.let(com.unciv.quicktweaks.datch3.TerrainWork::usesPromotionFormat) == true })
            it.formatVersion = 24
        if (it.entries.any { entry -> entry.tileRule?.let(com.unciv.quicktweaks.datch3.TerrainWork::usesConditionsFormat) == true })
            it.formatVersion = 25
        if (it.entries.any { entry -> entry.tileRule?.type == com.unciv.quicktweaks.datch4.Redeployment.TYPE })
            it.formatVersion = 26
        if (it.entries.any { entry -> entry.tileRule?.let(com.unciv.quicktweaks.datch4.Redeployment::usesTechnologyFormat) == true })
            it.formatVersion = 27
        if (it.entries.any { entry -> entry.kind == StoryPopups.KIND || entry.eventRule?.let(StoryPopups::hasStory) == true })
            it.formatVersion = 28
        if (it.entries.any { entry -> entry.citySetting?.governor != null })
            it.formatVersion = 29
        if (it.entries.any { entry -> entry.kind == GovernorRole.SETTINGS_KIND })
            it.formatVersion = 30
        if (it.entries.any { entry -> entry.kind == GovernorRole.CAPACITY_KIND || entry.kind == CustomVictories.KIND } ||
            it.entries.count { entry -> entry.citySetting?.governor != null } > 1)
            it.formatVersion = 31
        if (it.entries.any { entry -> entry.kind == GovernorEffectEdit.KIND ||
                entry.name == CustomVictories.HAPPINESS && entry.kind == CustomVictories.KIND ||
                entry.eventRule?.governor != null })
            it.formatVersion = 32
        if (it.entries.any { entry -> entry.kind == AiPreference.KIND }) it.formatVersion = 33
        if (it.entries.any { entry -> entry.tileRule?.let { rule ->
                rule.type == "placement" && rule.terrain == TileRules.OASIS_AND_WONDERS
            } == true }) it.formatVersion = 34
    }

    fun validName(name: String): String {
        val result = name.trim()
        require(result.isNotEmpty() && result.length <= 80 && result.none { it.isISOControl() }) {
            "Enter a preset name from 1 to 80 characters."
        }
        return result
    }

    fun category(entry: QuickTweakEntry, base: Ruleset): String =
        if(entry.citySetting!=null)"City settings" else if(entry.deployment!=null)"Deployment locations" else if(entry.navalSlot!=null)"Naval slot" else if (entry.garrison != null) "Garrison eligibility" else if (entry.eventRule != null) "Event rules" else if (entry.originalAbility != null) "Original abilities" else if (entry.testMode != null) "Test mode" else if (entry.waterAccess != null) "Owned-water access" else if (entry.accessRule != null) "Access / upgrades / promotions" else if (entry.abilityRule != null) "Ability bundles" else if (entry.kind == TileRules.KIND) "Tile rules" else if (entry.kind == "Building" && base.buildings[entry.name]?.isAnyWonder() == true) "Wonder" else entry.kind

    fun scopeLabel(entry: QuickTweakEntry, info: GameInfo): String = if (entry.kind == AiPreference.KIND) "AI major civilizations" else if(entry.citySetting!=null)"City: "+entry.name+(if(com.unciv.quicktweaks.city.CitySettings.presetProblem(info,entry.citySetting!!)!=null)" (inactive target)" else "") else if(entry.deployment!=null)if(entry.deployment!!.scope=="my")"My nation" else "All nations" else if(entry.navalSlot!=null)if(entry.navalSlot!!.scope=="my")"My nation" else "All nations" else if(entry.garrison!=null) com.unciv.quicktweaks.datch1.GarrisonEligibility.scopes[entry.garrison!!.scope] ?: "Unsupported scope" else if (entry.eventRule != null) com.unciv.quicktweaks.catch3.EventRules.scopes[entry.eventRule!!.scope] ?: "Unsupported scope"
        else if (entry.originalAbility != null)
        com.unciv.quicktweaks.catch2.OriginalAbilities.scopes[entry.originalAbility!!.scope] ?: "Unsupported scope"
        else if (entry.testMode != null) "My nation"
        else if (entry.waterAccess != null)
        if (entry.waterAccess!!.scope == "my") "My nation" else "All nations"
        else if (entry.accessRule != null)
        if (entry.accessRule!!.scope == "my") "My nation" else "All nations"
        else if (entry.abilityRule != null)
        if (com.unciv.quicktweaks.batch2.AbilityRules.supportsMy(entry.abilityRule!!.kind) && entry.abilityRule!!.scope == "my") "My nation" else "All / named target"
        else if (entry.tileRule?.type in listOf("preservation", "passage", com.unciv.quicktweaks.datch3.CanalPassage.TYPE))
        com.unciv.quicktweaks.batch1.preservation.FeaturePreservation.scopes[entry.tileRule!!.builders] ?: "Unsupported scope"
        else if (com.unciv.quicktweaks.datch3.TerrainWork.isRule(entry.tileRule?.type)) "Manual Units"
        else if (entry.tileRule?.type == "territory")
        com.unciv.quicktweaks.batch1.TerritoryRules.builders[entry.tileRule!!.builders] ?: "Unsupported builder scope"
        else if (entry.tileRule?.type == "protection")
        TileRules.workerScopes[entry.tileRule!!.workers] ?: "Unsupported worker scope"
        else when (entry.scope) {
        "my" -> "My nation (${info.civilizations.firstOrNull { it.isHuman() }?.civName ?: "missing"})"
        "nation" -> "${entry.nation} only"
        else -> "All nations"
    }

    fun description(entry: QuickTweakEntry, base: Ruleset): String = if(entry.citySetting!=null)com.unciv.quicktweaks.city.CitySettings.description(entry.citySetting!!) else if(entry.deployment!=null)com.unciv.quicktweaks.datch2.Deployment.description(entry.deployment!!) else if(entry.navalSlot!=null)com.unciv.quicktweaks.datch1.navalslot.NavalSlots.description(entry.navalSlot!!) else if(entry.garrison!=null) com.unciv.quicktweaks.datch1.GarrisonEligibility.description(entry.garrison!!) else if (entry.eventRule != null) com.unciv.quicktweaks.catch3.EventRules.description(entry.eventRule!!)
        else if (entry.originalAbility != null)
        com.unciv.quicktweaks.catch2.OriginalAbilities.description(entry.originalAbility!!)
        else if (entry.kind == AiPreference.KIND) AiPreference.summary(entry.values)
        else if (entry.kind == GovernorEffectEdit.KIND) GovernorEffectEdit.parse(entry.values)?.let {
            "+" + it.amount + " " + it.stat + " | +" + it.buildingProduction + "% building Production" +
                if (it.exampleReward) " | Example completion reward" else ""
        } ?: "Invalid governor effects"
        else if (entry.kind == CustomVictories.KIND) if (entry.name == CustomVictories.HAPPINESS)
            entry.values["goldenAges"]?.toInt().toString() + " Golden Ages | " +
                entry.values["celebrations"]?.toInt() + " City celebrations"
            else "Religious Victory enabled"
        else if (entry.kind == GovernorRole.CAPACITY_KIND)
            "Base slots: " + entry.values[GovernorRole.BASE]?.toInt() +
                if (entry.values[GovernorRole.POLICIES] == 1.0) " | +1 per completed Policy branch" else ""
        else if (entry.kind == GovernorRole.SETTINGS_KIND) "Governor bonuses are paused for this campaign"
        else if (entry.kind == StoryPopups.KIND) "Story popups are enabled for this campaign"
        else if (entry.testMode != null)
        com.unciv.quicktweaks.testmode.TestMode.description(entry.testMode!!)
        else if (entry.waterAccess != null)
        com.unciv.quicktweaks.batch4.WaterAccess.description(entry.waterAccess!!)
        else if (entry.accessRule != null)
        com.unciv.quicktweaks.batch3.AccessRules.description(entry.accessRule!!, base)
        else if (entry.abilityRule != null)
        com.unciv.quicktweaks.batch2.AbilityRules.description(entry.abilityRule!!, base)
        else if (entry.tileRule != null)
        TileRules.description(entry.tileRule!!)
        else entry.values.entries.joinToString("; ") { (key, value) ->
        val unitStat = if (entry.kind == "Unit") UnitStat.entries.firstOrNull { it.name == key } else null
        val field = QuickTweaksObjects.fields(entry.kind).firstOrNull { it.key == key }
        val obj = QuickTweaksObjects.find(base, entry.kind, entry.name)
        val original = if (unitStat != null) base.units[entry.name]?.let { unitStat.value(it).toDouble() }
            else if (field != null && obj != null) field.read(obj) else null
        "${unitStat?.label ?: field?.label ?: key}: ${original?.let { QuickTweaksObjects.number(it) } ?: "?"} -> ${QuickTweaksObjects.number(value)}"
    }

    private fun happinessRule(entry: QuickTweakEntry): HappinessVictoryRule? {
        if (entry.values.size != 2) return null
        val ages = entry.values["goldenAges"] ?: return null
        val celebrations = entry.values["celebrations"] ?: return null
        if (ages != ages.toInt().toDouble() || celebrations != celebrations.toInt().toDouble()) return null
        return HappinessVictoryRule().apply {
            goldenAges = ages.toInt()
            this.celebrations = celebrations.toInt()
        }.takeIf { it.isValid() }
    }

    fun validationError(info: GameInfo, base: Ruleset, entry: QuickTweakEntry): String? {
        if (entry.kind in listOf(GovernorRole.SETTINGS_KIND, GovernorRole.CAPACITY_KIND, GovernorEffectEdit.KIND,
                CustomVictories.KIND, StoryPopups.KIND, AiPreference.KIND)) {
            val matches = when (entry.kind) {
                GovernorRole.CAPACITY_KIND -> {
                    val slots = entry.values[GovernorRole.BASE]
                    entry.name == GovernorRole.CAPACITY_KIND && entry.scope == "all" && entry.values.size == 2 &&
                        slots != null && slots == slots.toInt().toDouble() && slots.toInt() in 0..GovernorRole.MAX_BASE_SLOTS &&
                        entry.values[GovernorRole.POLICIES] in listOf(0.0, 1.0)
                }
                AiPreference.KIND -> entry.name == AiPreference.KIND && entry.scope == "all" &&
                    entry.values.isNotEmpty() && entry.values.all { (key, value) ->
                        value == value.toInt().toDouble() && AiPreference.valid(key, value.toInt())
                    }
                GovernorEffectEdit.KIND -> entry.scope == "all" && GovernorRole.entries.any { it.name == entry.name } &&
                    GovernorEffectEdit.parse(entry.values) != null
                CustomVictories.KIND -> when (entry.name) {
                    CustomVictories.HAPPINESS -> entry.scope == "all" && happinessRule(entry) != null
                    CustomVictories.RELIGIOUS -> {
                        if (!info.isReligionEnabled()) return "This campaign has religion disabled."
                        entry.scope == "all" && entry.values.isEmpty()
                    }
                    else -> false
                }
                GovernorRole.SETTINGS_KIND -> entry.name == GovernorRole.DISABLED_NAME && entry.scope == "all" && entry.values.isEmpty()
                else -> entry.name == StoryPopups.ENABLED_NAME && entry.scope == "my" && entry.values.isEmpty()
            }
            return if (matches &&
                entry.eventRule == null && entry.originalAbility == null && entry.tileRule == null &&
                entry.abilityRule == null && entry.accessRule == null && entry.testMode == null &&
                entry.waterAccess == null && entry.garrison == null && entry.navalSlot == null &&
                entry.deployment == null && entry.citySetting == null) null else "Invalid campaign setting."
        }
        if(entry.citySetting!=null || entry.kind==com.unciv.quicktweaks.city.CitySettings.KIND){
            val setting=entry.citySetting ?: return "City settings data is missing."
            if(entry.kind!=com.unciv.quicktweaks.city.CitySettings.KIND || entry.scope!="all" ||
                entry.values.isNotEmpty() || entry.deployment!=null || entry.navalSlot!=null || entry.garrison!=null ||
                entry.eventRule!=null || entry.originalAbility!=null || entry.testMode!=null ||
                entry.waterAccess!=null || entry.accessRule!=null || entry.abilityRule!=null || entry.tileRule!=null)
                return "Invalid City settings entry."
            return com.unciv.quicktweaks.city.CitySettings.presetProblem(info,setting)
        }
        if(entry.deployment!=null || entry.kind==com.unciv.quicktweaks.datch2.Deployment.KIND){
            val rule=entry.deployment ?: return "Deployment data is missing."
            if(entry.kind!=com.unciv.quicktweaks.datch2.Deployment.KIND ||
                entry.name!=com.unciv.quicktweaks.datch2.Deployment.NAME || entry.scope!="all" ||
                entry.values.isNotEmpty() || entry.navalSlot!=null || entry.garrison!=null || entry.eventRule!=null ||
                entry.originalAbility!=null || entry.testMode!=null || entry.waterAccess!=null ||
                entry.accessRule!=null || entry.abilityRule!=null || entry.tileRule!=null)
                return "Invalid deployment entry."
            return com.unciv.quicktweaks.datch2.Deployment.problem(rule,base)
        }
        if(entry.navalSlot!=null || entry.kind==com.unciv.quicktweaks.datch1.navalslot.NavalSlots.KIND){
            val rule=entry.navalSlot ?: return "Naval slot data is missing."
            if(entry.kind!=com.unciv.quicktweaks.datch1.navalslot.NavalSlots.KIND ||
                entry.name !in listOf(com.unciv.quicktweaks.datch1.navalslot.NavalSlots.NAME,com.unciv.quicktweaks.datch1.navalslot.NavalSlots.LEGACY_NAME) || entry.scope!="all" ||
                entry.values.isNotEmpty() || entry.garrison!=null || entry.eventRule!=null || entry.originalAbility!=null ||
                entry.testMode!=null || entry.waterAccess!=null || entry.accessRule!=null || entry.abilityRule!=null || entry.tileRule!=null)
                return "Invalid naval slot entry."
            return com.unciv.quicktweaks.datch1.navalslot.NavalSlots.problem(rule)
        }
        if(entry.garrison!=null || entry.kind==com.unciv.quicktweaks.datch1.GarrisonEligibility.KIND){
            val rule=entry.garrison ?: return "Garrison eligibility data is missing."
            if(entry.kind!=com.unciv.quicktweaks.datch1.GarrisonEligibility.KIND ||
                entry.name!=com.unciv.quicktweaks.datch1.GarrisonEligibility.NAME || entry.scope!="all" ||
                entry.values.isNotEmpty() || entry.eventRule!=null || entry.originalAbility!=null ||
                entry.testMode!=null || entry.waterAccess!=null || entry.accessRule!=null || entry.abilityRule!=null || entry.tileRule!=null)
                return "Invalid garrison eligibility entry."
            return com.unciv.quicktweaks.datch1.GarrisonEligibility.problem(rule)
        }
        if(entry.kind==com.unciv.quicktweaks.catch3.EventRules.KIND){
            val rule=entry.eventRule ?: return "Event rule data is missing."
            if(entry.name!=rule.name || entry.scope!="all" || entry.values.isNotEmpty() || entry.originalAbility!=null ||
                entry.testMode!=null || entry.waterAccess!=null || entry.accessRule!=null || entry.abilityRule!=null || entry.tileRule!=null)
                return "Invalid event rule entry."
            return com.unciv.quicktweaks.catch3.EventRules.problem(rule,base)
        }
        if(entry.eventRule!=null)return "Unexpected event rule data."
        if (entry.kind == com.unciv.quicktweaks.catch2.OriginalAbilities.KIND) {
            val edit = entry.originalAbility ?: return "Original ability data is missing."
            if (entry.scope != "all" || entry.name != edit.name || entry.values.isNotEmpty() || entry.testMode != null ||
                entry.waterAccess != null || entry.accessRule != null || entry.abilityRule != null || entry.tileRule != null)
                return "Invalid original-ability entry."
            if(edit.scope=="my" && info.civilizations.count {it.isHuman() && !it.isSpectator()}!=1) return "My nation requires one human player."
            return com.unciv.quicktweaks.catch2.OriginalAbilities.problem(edit, base)
        }
        if (entry.originalAbility != null) return "Unexpected original-ability data."
        if (entry.kind == com.unciv.quicktweaks.testmode.TestMode.KIND) {
            if (entry.testMode == null) return "Test mode data is missing."
            if (entry.name != com.unciv.quicktweaks.testmode.TestMode.NAME || entry.scope != "all" || entry.values.isNotEmpty() ||
                entry.waterAccess != null || entry.accessRule != null || entry.abilityRule != null || entry.tileRule != null) return "Invalid Test mode entry."
            return com.unciv.quicktweaks.testmode.TestMode.problem(info)
        }
        if (entry.testMode != null) return "Unexpected Test mode data."
        if (entry.kind == com.unciv.quicktweaks.batch4.WaterAccess.KIND) {
            val rule = entry.waterAccess ?: return "Owned-water access data is missing."
            if (entry.name != com.unciv.quicktweaks.batch4.WaterAccess.NAME || entry.scope != "all" || entry.values.isNotEmpty() ||
                entry.accessRule != null || entry.abilityRule != null || entry.tileRule != null) return "Invalid owned-water access entry."
            return com.unciv.quicktweaks.batch4.WaterAccess.problem(rule, base)
        }
        if (entry.waterAccess != null) return "Unexpected owned-water access data."
        if (entry.kind == com.unciv.quicktweaks.batch3.AccessRules.KIND) {
            val rule = entry.accessRule ?: return "Access rule data is missing."
            if (entry.scope != "all" || entry.values.isNotEmpty() || entry.tileRule != null || entry.abilityRule != null)
                return "Invalid access rule entry."
            return com.unciv.quicktweaks.batch3.AccessRules.problem(rule, base)
        }
        if (entry.accessRule != null) return "Unexpected access rule data."
        if (entry.kind == com.unciv.quicktweaks.batch2.AbilityRules.KIND) {
            val rule = entry.abilityRule ?: return "Ability bundle data is missing."
            if (entry.scope != "all" || entry.values.isNotEmpty() || entry.tileRule != null) return "Invalid ability bundle entry."
            return com.unciv.quicktweaks.batch2.AbilityRules.validationError(rule, base)
        }
        if (entry.abilityRule != null) return "Unexpected ability bundle data."
        if (entry.kind == TileRules.KIND) {
            val rule = entry.tileRule ?: return "Tile rule data is missing."
            if (entry.scope != "all" || entry.values.isNotEmpty()) return "Invalid tile rule entry."
            return TileRules.validationError(rule, base)
        }
        if (entry.tileRule != null) return "Unexpected tile rule data."
        if (entry.values.isEmpty()) return "This entry has no values."
        if (entry.scope !in listOf("all", "my", "nation")) return "Unsupported scope: ${entry.scope}"
        if (entry.scope == "my" && info.civilizations.count { it.isHuman() && !it.isSpectator() } != 1)
            return "A single human nation is required."
        if (entry.scope == "nation" && info.civilizations.none { it.civName == entry.nation })
            return "Nation ${entry.nation} is not in this campaign."
        if (entry.kind == "Unit") {
            val unit = base.units[entry.name] ?: return "Unit is missing from this ruleset."
            val patch = UnitStatOverride()
            for ((key, value) in entry.values) {
                val field = UnitStat.entries.firstOrNull { it.name == key } ?: return "Unsupported field: $key"
                if (!value.isFinite() || value % 1.0 != 0.0 || value < Int.MIN_VALUE || value > Int.MAX_VALUE)
                    return "${field.label} needs a whole number."
                field.set(patch, value.toInt())
            }
            return QuickTweaksRules.validationError(unit, patch)
        }
        val obj = QuickTweaksObjects.find(base, entry.kind, entry.name) ?: return "Entry is missing or its category is unsupported."
        if (entry.kind == "Nation" && (entry.scope != "nation" || entry.nation != entry.name))
            return "A nation bonus must target its own nation."
        if (entry.kind != "Nation" && entry.scope != "all") return "This category currently supports all-nations scope only."
        val fields = QuickTweaksObjects.fields(entry.kind).associateBy { it.key }
        for ((key, value) in entry.values) {
            val field = fields[key] ?: return "Unsupported field: $key"
            if (!value.isFinite() || (value != field.read(obj) &&
                    (value !in field.minimum..field.maximum || field.whole && value % 1.0 != 0.0)))
                return "${field.label}: value is outside the allowed range."
        }
        return null
    }

    fun preview(info: GameInfo, preset: QuickTweaksPreset): List<QuickTweakPreview> {
        require(preset.formatVersion in 1..34) { "Unsupported preset format: ${preset.formatVersion}" }
        val base = baseline(info)
        val duplicates = preset.entries.groupingBy { it.key() }.eachCount().filterValues { it > 1 }.keys
        return preset.entries.map {
            QuickTweakPreview(it.copy(), if (it.key() in duplicates) "Duplicate entry in this preset." else validationError(info, base, it))
        }
    }

    /** Replace whole matching entries. Unrelated entries and campaign settings are preserved. */
    fun applyEntries(info: GameInfo, selected: List<QuickTweakEntry>, replaceAll: Boolean): QuickTweaks {
        val base = baseline(info)
        val result = if (replaceAll) QuickTweaks().also { it.defaultMyNation = info.quickTweaks?.defaultMyNation ?: false }
            else info.quickTweaks?.copy() ?: QuickTweaks()
        require(selected.map { it.key() }.distinct().size == selected.size) { "Duplicate selected entries." }
        val singleGovernor = selected.singleOrNull { it.citySetting?.governor != null }
            ?.takeUnless { selected.any { entry -> entry.kind == GovernorRole.CAPACITY_KIND } }
        for (entry in selected) {
            validationError(info, base, entry)?.let { throw IllegalArgumentException("${entry.name}: $it") }
            remove(result, entry)
            if (entry.kind == CustomVictories.KIND) {
                if (entry.name == CustomVictories.HAPPINESS) result.happinessVictory = happinessRule(entry)
                else result.religiousVictory = true
                continue
            }
            if (entry.kind == AiPreference.KIND) {
                entry.values.forEach { (key, value) -> result.aiPreferences[key] = value.toInt() }
                continue
            }
            if (entry.kind == GovernorEffectEdit.KIND) {
                result.governorEffects[entry.name] = checkNotNull(GovernorEffectEdit.parse(entry.values))
                continue
            }
            if (entry.kind == GovernorRole.CAPACITY_KIND) {
                result.governorSlots = entry.values.getValue(GovernorRole.BASE).toInt()
                result.slotsFromPolicies = entry.values.getValue(GovernorRole.POLICIES) == 1.0
                continue
            }
            if (entry.kind == GovernorRole.SETTINGS_KIND) {
                result.governorsDisabled = true
                continue
            }
            if (entry.kind == StoryPopups.KIND) {
                result.storyPopups = true
                continue
            }
            if(entry.eventRule!=null){
                val rule=entry.eventRule!!.copy();result.eventRules[rule.id]=rule;continue
            }
            if (entry.originalAbility != null) {
                val edit = entry.originalAbility!!.copy(); result.originalAbilities[com.unciv.quicktweaks.catch2.OriginalAbilities.key(edit)] = edit
                continue
            }
            if (entry.testMode != null) {
                result.testMode = entry.testMode!!.copy()
                continue
            }
            val citySetting = entry.citySetting
            if (citySetting != null) {
                val city = com.unciv.quicktweaks.city.CitySettings.find(info, citySetting.cityId)
                val move = entry === singleGovernor && city != null && GovernorRole.capacity(city.civ, result) == 1 &&
                    GovernorRole.appointments(city.civ).size == 1
                com.unciv.quicktweaks.city.CitySettings.store(result, citySetting.copy(), moveGovernor = move)
                continue
            }
            if(entry.deployment!=null){result.deployment=entry.deployment!!.copy();continue}
            if(entry.navalSlot!=null){result.navalSlot=entry.navalSlot!!.copy();continue}
            if(entry.garrison!=null){result.garrison=entry.garrison!!.copy();continue}
            if (entry.waterAccess != null) {
                result.waterAccess = entry.waterAccess!!.copy()
                continue
            }
            if (entry.accessRule != null) {
                val rule = entry.accessRule!!.copy(); result.accessRules[rule.id] = rule
                continue
            }
            if (entry.abilityRule != null) {
                val rule = entry.abilityRule!!.copy(); result.abilityRules[rule.id] = rule
                continue
            }
            if (entry.kind == TileRules.KIND) {
                TileRules.upsert(result, entry.tileRule!!)
                continue
            }
            if (entry.kind == "Unit") {
                val original = base.units.getValue(entry.name)
                val patch = UnitStatOverride()
                for ((key, value) in entry.values) {
                    val field = UnitStat.valueOf(key)
                    if (value.toInt() != field.value(original)) field.set(patch, value.toInt())
                }
                patch.sourceFingerprint = QuickTweaksRules.fingerprint(original)
                patch.targetCiv = when (entry.scope) {
                    "my" -> info.civilizations.first { it.isHuman() && !it.isSpectator() }.civID
                    "nation" -> info.civilizations.first { it.civName == entry.nation }.civID
                    else -> null
                }
                if (!patch.isEmpty()) result.units[entry.name] = patch
            } else {
                val patch = ObjectStatOverride()
                val original = QuickTweaksObjects.find(base, entry.kind, entry.name)!!
                val fields = QuickTweaksObjects.fields(entry.kind).associateBy { it.key }
                for ((key, value) in entry.values) if (value != fields.getValue(key).read(original)) patch.values[key] = value
                if (patch.values.isNotEmpty()) result.objects[entry.key()] = patch
            }
        }
        return result
    }

    fun remove(tweaks: QuickTweaks, entry: QuickTweakEntry) {
        if (entry.kind == CustomVictories.KIND) {
            if (entry.name == CustomVictories.HAPPINESS) tweaks.happinessVictory = null
            else tweaks.religiousVictory = false
            return
        }
        if (entry.kind == AiPreference.KIND) {
            tweaks.aiPreferences.clear()
            return
        }
        if (entry.kind == GovernorEffectEdit.KIND) {
            tweaks.governorEffects.remove(entry.name)
            return
        }
        if (entry.kind == GovernorRole.CAPACITY_KIND) {
            tweaks.governorSlots = 1
            tweaks.slotsFromPolicies = false
            return
        }
        if (entry.kind == GovernorRole.SETTINGS_KIND) {
            tweaks.governorsDisabled = false
            return
        }
        if (entry.kind == StoryPopups.KIND) {
            tweaks.storyPopups = false
            return
        }
        if(entry.citySetting!=null)tweaks.citySettings.remove(entry.citySetting!!.cityId) else if(entry.deployment!=null)tweaks.deployment=null else if(entry.navalSlot!=null)tweaks.navalSlot=null else if(entry.garrison!=null)tweaks.garrison=null else if (entry.eventRule != null) tweaks.eventRules.remove(entry.eventRule!!.id) else if (entry.originalAbility != null) tweaks.originalAbilities.remove(com.unciv.quicktweaks.catch2.OriginalAbilities.key(entry.originalAbility!!)) else if (entry.testMode != null) tweaks.testMode = null else if (entry.waterAccess != null) tweaks.waterAccess = null else if (entry.accessRule != null) tweaks.accessRules.remove(entry.accessRule!!.id) else if (entry.abilityRule != null) tweaks.abilityRules.remove(entry.abilityRule!!.id) else if (entry.kind == TileRules.KIND) tweaks.tileRules.remove(entry.tileRule?.id)
        else if (entry.kind == "Unit") tweaks.units.remove(entry.name) else tweaks.objects.remove(entry.key())
    }
}

/** Named JSON documents live outside campaign saves. Filenames are independent of user-facing names. */
class QuickTweaksPresetStore(private val folder: FileHandle) {
    private fun file(filename: String): FileHandle {
        require(filename.matches(Regex("[A-Za-z0-9_-]+\\.json"))) { "Invalid preset filename." }
        return folder.child(filename)
    }
    fun list(): List<QuickTweaksPresetFile> {
        if (!folder.exists()) return emptyList()
        return folder.list().filter { !it.isDirectory && it.extension().equals("json", true) }.map { handle ->
            try {
                val preset = json().fromJson(QuickTweaksPreset::class.java, handle.readString("UTF-8"))
                require(preset.formatVersion in 1..34) { "Unsupported preset format: ${preset.formatVersion}" }
                QuickTweaksCatalog.validName(preset.name)
                QuickTweaksPresetFile(handle.name(), preset, null)
            } catch (ex: Exception) { QuickTweaksPresetFile(handle.name(), null, ex.message ?: "Unreadable preset") }
        }.sortedBy { it.preset?.name?.lowercase() ?: it.filename }
    }
    fun save(preset: QuickTweaksPreset, filename: String? = null, overwrite: Boolean = false): String {
        QuickTweaksCatalog.validName(preset.name)
        require(preset.formatVersion in 1..34) { "Unsupported preset format." }
        val destination = file(filename ?: "${UUID.randomUUID()}.json")
        require(overwrite || !destination.exists()) { "A preset already exists with this filename." }
        require(list().none { it.filename != destination.name() && it.preset?.name?.equals(preset.name.trim(), true) == true }) {
            "That preset name already exists. Use Overwrite or choose another name."
        }
        folder.mkdirs()
        val temporary = destination.sibling(".${destination.name()}.${UUID.randomUUID()}.tmp")
        try {
            temporary.writeString(json().prettyPrint(preset), false, "UTF-8")
            if (overwrite) {
                try { Files.move(temporary.file().toPath(), destination.file().toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
                catch (_: AtomicMoveNotSupportedException) { Files.move(temporary.file().toPath(), destination.file().toPath(), StandardCopyOption.REPLACE_EXISTING) }
            } else Files.move(temporary.file().toPath(), destination.file().toPath())
        } finally { if (temporary.exists()) temporary.delete() }
        return destination.name()
    }
    fun rename(record: QuickTweaksPresetFile, name: String) {
        val preset = record.preset ?: throw IllegalArgumentException("This preset cannot be read.")
        val copy = json().fromJson(QuickTweaksPreset::class.java, json().toJson(preset))
        copy.name = QuickTweaksCatalog.validName(name)
        save(copy, record.filename, overwrite = true)
    }
    fun delete(record: QuickTweaksPresetFile) { check(file(record.filename).delete()) { "Could not delete preset." } }
}
