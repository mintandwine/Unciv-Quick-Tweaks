package com.unciv.quicktweaks.batch3

import com.unciv.logic.map.mapunit.MapUnit
import com.unciv.models.ruleset.unit.Promotion

/** Per-unit picker views; original definitions, acquired perks and XP costs remain native. */
object PromotionAccess {
    @yairm210.purity.annotations.Readonly
    fun view(unit: MapUnit): Collection<Promotion> {
        val source = unit.civ.gameInfo.ruleset.unitPromotions
        if (unit.civ.gameInfo.quickTweaks?.accessRules.isNullOrEmpty()) return source.values
        @yairm210.purity.annotations.LocalState val eligible = LinkedHashSet<String>()
        @yairm210.purity.annotations.LocalState val roots = LinkedHashSet<String>()
        fun include(name: String) {
            if (!eligible.add(name)) return
            source[name]?.prerequisites?.forEach { include(it) }
        }
        for (rule in AccessRules.rules(unit.civ, "promotion").filter { AccessRules.matches(unit, it.source) }) {
            for (name in rule.targets) {
                if (rule.asRoots) { eligible.add(name); roots.add(name) }
                else if (rule.includePrerequisites) include(name)
                else eligible.add(name)
            }
        }
        if (eligible.isEmpty()) return source.values
        return source.values.map { original ->
            if (original.name !in eligible) return@map original
            @yairm210.purity.annotations.LocalState val copy = Promotion()
            copy.name = original.name; copy.uniques = ArrayList(original.uniques)
            copy.prerequisites = if (original.name in roots) emptyList() else original.prerequisites.toList()
            copy.unitTypes = (original.unitTypes + unit.type.name).distinct()
            copy.row = original.row; copy.column = original.column
            copy.innerColor = original.innerColor?.toList(); copy.outerColor = original.outerColor?.toList()
            copy
        }
    }
}