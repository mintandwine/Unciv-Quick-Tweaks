package com.unciv.quicktweaks.storage

import com.badlogic.gdx.files.FileHandle
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.files.savesBeyondLimit
import com.unciv.models.metadata.GameSettings

/** Readable names alone never confer ownership; manual saves are excluded. */
object QuickTweaksSaveRetention {
    const val DEFAULT_KEEP = 5
    const val MAX_KEEP = 100
    private const val BACKUP = " (backup)"
    private val legacyName = Regex("""^Quick Tweaks( recovery)?-[0-9]+-([0-9]{13})-[0-9a-f]{8}$""")
    private val reviewedName = Regex("""^Quick Tweaks reviewed-([0-9]{13})$""")
    private val shortName = Regex("""^Quick Tweaks-[^<>:"/\\|?*\p{Cntrl}]+-[0-9]+(?:-[0-9]+)?(?: \(backup\))?$""", RegexOption.IGNORE_CASE)
    private val manualLegacyName = Regex(legacyName.pattern, RegexOption.IGNORE_CASE)
    private val manualReviewedName = Regex(reviewedName.pattern, RegexOption.IGNORE_CASE)
    data class Names(val edited: String, val recovery: String)
    private enum class Kind { Edited, Recovery }
    private data class Managed(val file: FileHandle, val kind: Kind, val time: Long)

    fun saveFolder(files: UncivFiles): FileHandle = files.getLocalFile("SaveFiles")
    fun checkedLimit(value: Int): Int = value.coerceIn(1, MAX_KEEP)
    private fun recognizedName(name: String) = shortName.matches(name) || manualLegacyName.matches(name) || manualReviewedName.matches(name)
    fun isGeneratedName(name: String) = recognizedName(name) ||
        name.startsWith(".") && name.endsWith(".tmp") && recognizedName(name.removePrefix(".").removeSuffix(".tmp"))
    private fun isManual(settings: GameSettings, name: String) = settings.quickTweaksManualSaves.any { it.equals(name, true) }
    private fun isOwnedName(settings: GameSettings, name: String) =
        legacyName.matches(name) || reviewedName.matches(name) ||
            shortName.matches(name) && name in settings.quickTweaksAutomaticSaves

    /** A manual overwrite transfers ownership, including case-only variations on Windows. */
    @Synchronized
    fun protectManualSave(settings: GameSettings, name: String): Boolean {
        if (!isGeneratedName(name)) return false
        val removed = settings.quickTweaksAutomaticSaves.keys.removeAll { it.equals(name, true) }
        return settings.quickTweaksManualSaves.add(name) || removed
    }
    private fun managed(folder: FileHandle, settings: GameSettings) = folder.list().asSequence()
        .filter { !it.isDirectory && !isManual(settings, it.name()) }
        .mapNotNull { file ->
            val name = file.name()
            val legacy = legacyName.matchEntire(name)
            val reviewed = reviewedName.matchEntire(name)
            when {
                legacy != null -> Managed(file, if (legacy.groupValues[1].isEmpty()) Kind.Edited else Kind.Recovery, legacy.groupValues[2].toLong())
                reviewed != null -> Managed(file, Kind.Edited, reviewed.groupValues[1].toLong())
                shortName.matches(name) && name in settings.quickTweaksAutomaticSaves ->
                    Managed(file, if (name.endsWith(BACKUP)) Kind.Recovery else Kind.Edited, settings.quickTweaksAutomaticSaves.getValue(name))
                else -> null
            }
        }.toList()

    /** Persist ownership before writing; interrupted writes remain identifiable without sidecar files. */
    @Synchronized
    fun reserveNames(files: UncivFiles, settings: GameSettings, nation: String, turn: Int, includeBackup: Boolean = true): Names {
        val folder = saveFolder(files)
        prune(folder, settings) // Failed cleanup must prevent another pair on each retry.
        val safeNation = nation.replace(Regex("""[<>:"/\\|?*\p{Cntrl}]"""), "-").trim(' ', '.', '-').take(32).ifEmpty { "Game" }
        val stem = "Quick Tweaks-" + safeNation + "-" + turn.coerceAtLeast(0)
        var number = 1
        var edited: String
        var recovery: String
        do {
            edited = stem + if (number == 1) "" else "-" + number
            recovery = edited + BACKUP
            number++
        } while (listOf(edited, recovery).any { name ->
            folder.child(name).exists() || folder.child("." + name + ".tmp").exists() || isManual(settings, name)
        })
        val names = if (includeBackup) listOf(edited, recovery) else listOf(edited)
        // Ordering survives same-millisecond writes and a backwards clock without IDs in filenames.
        val time = maxOf(System.currentTimeMillis(), (managed(folder, settings).maxOfOrNull { it.time } ?: 0L) + 1)
        for (name in names) settings.quickTweaksAutomaticSaves[name] = time
        try { files.setGeneralSettings(settings) }
        catch (ex: Exception) {
            for (name in names) settings.quickTweaksAutomaticSaves.remove(name)
            throw ex
        }
        return Names(edited, recovery)
    }

    @Synchronized
    fun prune(folder: FileHandle, settings: GameSettings, protect: Set<String> = emptySet()): Int {
        var removed = 0
        for (file in folder.list().filter { !it.isDirectory }) {
            val name = file.name()
            if (!isManual(settings, name) && name.startsWith(".") && name.endsWith(".tmp") &&
                isOwnedName(settings, name.removePrefix(".").removeSuffix(".tmp"))) {
                check(file.delete()) { "Could not remove an interrupted automatic save: " + name }
                removed++
            }
        }
        settings.quickTweaksAutomaticSaves.keys.removeAll {
            !shortName.matches(it) || !folder.child(it).exists() || isManual(settings, it)
        }
        val limits = mapOf(Kind.Edited to checkedLimit(settings.quickTweaksEditedSavesToKeep),
            Kind.Recovery to checkedLimit(settings.quickTweaksRecoverySavesToKeep))
        for ((kind, entries) in managed(folder, settings).groupBy { it.kind }) {
            val ordered = entries.sortedWith(compareByDescending<Managed> { it.file.name() in protect }
                .thenByDescending { it.time }.thenByDescending { it.file.name() })
            for (file in savesBeyondLimit(ordered.asSequence().map { it.file }, limits.getValue(kind))) {
                check(file.name() !in protect) { "Too many protected automatic saves." }
                check(file.delete()) { "Could not remove an old automatic save: " + file.name() }
                settings.quickTweaksAutomaticSaves.remove(file.name())
                removed++
            }
        }
        return removed
    }
}
