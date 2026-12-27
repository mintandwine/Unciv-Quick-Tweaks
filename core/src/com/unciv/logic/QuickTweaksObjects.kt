package com.unciv.logic

import com.unciv.models.ruleset.*
import com.unciv.models.ruleset.nation.Nation
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.stats.Stat
import com.unciv.models.stats.Stats
import java.lang.reflect.Modifier

class ObjectStatOverride : IsPartOfGameInfoSerialization {
    var values = LinkedHashMap<String, Double>()
    fun copy() = ObjectStatOverride().also { it.values.putAll(values) }
}

/** Small field registry: add a field here to expose it in both the editor and save loader. */
data class TweakField(
    val key: String, val label: String, val minimum: Double, val maximum: Double,
    val whole: Boolean = false,
    val read: (IRulesetObject) -> Double,
    val write: (IRulesetObject, Double) -> Unit
)

object QuickTweaksObjects {
    private val yields = Stat.entries.map { stat ->
        TweakField(stat.name, stat.name, -1000.0, 1000.0,
            read = { (it as Stats)[stat].toDouble() },
            write = { obj, value -> (obj as Stats)[stat] = value.toFloat() })
    }
    private val building = listOf(
        TweakField("cost", "Production cost", 1.0, 100000.0, true, { (it as Building).cost.toDouble() }, { o, v -> (o as Building).cost = v.toInt() }),
        TweakField("maintenance", "Gold upkeep", 0.0, 1000.0, true, { (it as Building).maintenance.toDouble() }, { o, v -> (o as Building).maintenance = v.toInt() }),
        TweakField("cityStrength", "City strength", 0.0, 1000.0, false, { (it as Building).cityStrength }, { o, v -> (o as Building).cityStrength = v }),
        TweakField("cityHealth", "City health", 0.0, 10000.0, true, { (it as Building).cityHealth.toDouble() }, { o, v -> (o as Building).cityHealth = v.toInt() })
    ) + yields
    private val improvement = listOf(
        TweakField("turnsToBuild", "Base build turns", 1.0, 1000.0, true, { (it as TileImprovement).turnsToBuild.toDouble() }, { o, v -> (o as TileImprovement).turnsToBuild = v.toInt() })
    ) + yields
    private fun bonus(key: String, label: String, min: Double, max: Double, text: (Double) -> String) =
        TweakField(key, label, min, max, read = { 0.0 }, write = { o, v -> if (v != 0.0) o.uniques.add(text(v)) })
    private val nation = Stat.entries.filter { it != Stat.Happiness }.map { stat ->
        bonus(stat.name, "Extra ${stat.name} %", -90.0, 1000.0) { "[${number(it)}]% [${stat.name}]" }
    } + listOf(
        bonus("strength", "Extra combat strength %", -90.0, 1000.0) { "[${number(it)}]% Strength" },
        TweakField("movement", "Extra unit movement", 0.0, 20.0, true, { 0.0 }, { o, v -> if (v != 0.0) o.uniques.add("[${v.toInt()}] Movement") })
    )
    fun number(value: Double) = if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
    fun fields(kind: String): List<TweakField> = when (kind) {
        "Building", "Wonder" -> building
        "Improvement" -> improvement
        "Nation" -> nation
        else -> emptyList()
    }
    fun key(kind: String, name: String) = "${if (kind == "Wonder") "Building" else kind}/$name"
    fun find(ruleset: Ruleset, kind: String, name: String): IRulesetObject? = when (kind) {
        "Building", "Wonder" -> ruleset.buildings[name]
        "Improvement" -> ruleset.tileImprovements[name]
        "Nation" -> ruleset.nations[name]
        else -> null
    }
    // Copy definition fields, leaving runtime caches/lazy delegates fresh. Only the copy's
    // primitive stats and uniques are edited; other definition collections remain read-only.
    fun copyDefinition(source: IRulesetObject): IRulesetObject {
        val result = source.javaClass.getDeclaredConstructor().newInstance()
        var type: Class<*>? = source.javaClass
        while (type != null && type != Any::class.java) {
            for (field in type.declaredFields) {
                if (Modifier.isStatic(field.modifiers) || Modifier.isTransient(field.modifiers) ||
                    field.name.contains('$') || field.name == "ruleset" || field.name.startsWith("cached")) continue
                field.isAccessible = true
                field.set(result, field.get(source))
            }
            type = type.superclass
        }
        result.uniques = ArrayList(source.uniques)
        return result
    }
    fun apply(game: GameInfo, ruleset: Ruleset) {
        for ((key, patch) in game.quickTweaks!!.objects) {
            val kind = key.substringBefore('/')
            val name = key.substringAfter('/')
            val source = find(ruleset, kind, name)
                ?: throw QuickTweaksReviewException(game, linkedMapOf(key to "Definition is missing"), true)
            val fields = fields(kind).associateBy { it.key }
            val copy = copyDefinition(source)
            for ((fieldName, value) in patch.values) {
                val field = fields[fieldName]
                    ?: throw QuickTweaksReviewException(game, linkedMapOf(key to "Unsupported field $fieldName"), true)
                require(value.isFinite() && value in field.minimum..field.maximum && (!field.whole || value % 1.0 == 0.0)) {
                    "${field.label}: invalid saved value"
                }
                field.write(copy, value)
            }
            when (copy) {
                is Building -> ruleset.buildings[name] = copy
                is TileImprovement -> ruleset.tileImprovements[name] = copy
                is Nation -> { copy.setTransients(); ruleset.nations[name] = copy }
            }
        }
    }
}
