package com.unciv.logic

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.unciv.UncivGame
import com.unciv.json.json
import com.unciv.logic.files.UncivFiles
import com.unciv.logic.files.savesBeyondLimit
import com.unciv.models.metadata.GameSettings
import com.unciv.quicktweaks.storage.QuickTweaksSaveRetention as Retention
import com.unciv.testing.BaseTestRunner
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(BaseTestRunner::class)
class QuickTweaksSaveRetentionTests {
    private lateinit var folder: FileHandle
    private lateinit var settings: GameSettings
    private fun name(index: Int, recovery: Boolean = false) =
        "Quick Tweaks" + (if (recovery) " recovery" else "") + "-12-" + (1700000000000L + index) + "-abcdef12"
    private fun write(index: Int, recovery: Boolean = false): FileHandle = folder.child(name(index, recovery)).apply {
        writeString("campaign-" + (index % 3) + "-" + index, false)
    }
    @Before fun setup() {
        folder = FileHandle(java.nio.file.Files.createTempDirectory("quick-tweaks-retention-").toFile())
        settings = GameSettings()
    }
    @After fun teardown() { folder.deleteDirectory() }

    @Test fun finiteDefaultsSurviveOldSettingsAndInvalidPreferencesStayBounded() {
        val oldSettings = json().fromJson(GameSettings::class.java, "{}")
        assertEquals(5, oldSettings.quickTweaksEditedSavesToKeep)
        assertEquals(5, oldSettings.quickTweaksRecoverySavesToKeep)
        settings.quickTweaksEditedSavesToKeep = -1
        settings.quickTweaksRecoverySavesToKeep = Int.MAX_VALUE
        for (i in 1..110) { write(i); write(i, true) }
        Retention.prune(folder, settings)
        assertEquals(101, folder.list().size)
        assertTrue(folder.child(name(110)).exists())
    }

    @Test fun independentLimitsAcrossCampaignsLeaveManualAutosaveLookalikeAndOtherFoldersAlone() {
        settings.quickTweaksEditedSavesToKeep = 2; settings.quickTweaksRecoverySavesToKeep = 3
        for (i in 1..9) { write(i); write(i, true) }
        val manualNames = listOf("My campaign", "Autosave-Rome-12", "QuickSave", "Quick Tweaks-my-save",
            "Quick Tweaks-12-1700000000001-abcdef12.json", "Quick Tweaks recovery-12-123-abcdef12", ".temporary-save.tmp")
        for (name in manualNames) folder.child(name).writeString("manual", false)
        val child = folder.child(name(99)).apply { mkdirs(); child("keep").writeString("nested", false) }
        assertEquals(13, Retention.prune(folder, settings))
        assertEquals(0, Retention.prune(folder, settings))
        for (i in 1..9) {
            assertEquals(i >= 8, folder.child(name(i)).exists())
            assertEquals(i >= 7, folder.child(name(i, true)).exists())
        }
        for (name in manualNames) assertEquals("manual", folder.child(name).readString())
        assertTrue(child.child("keep").exists())
    }

    @Test fun manualOverwriteOfGeneratedNameStaysProtectedAfterSettingsReload() {
        val manual = write(1)
        assertTrue(Retention.protectManualSave(settings, manual.name()))
        assertFalse(Retention.protectManualSave(settings, "Ordinary player save"))
        val loaded = json().fromJson(GameSettings::class.java, json().toJson(settings))
        loaded.quickTweaksEditedSavesToKeep = 1
        write(2); write(3)
        Retention.prune(folder, loaded)
        assertEquals(2, folder.list().size)
        assertEquals("campaign-1-1", manual.readString())
        assertTrue(folder.child(name(3)).exists())
    }

    @Test fun newlyWrittenRecoveryAndEditAreKeptWhenClockMovesBackwards() {
        settings.quickTweaksEditedSavesToKeep = 1; settings.quickTweaksRecoverySavesToKeep = 1
        for (i in 1..3) { write(i); write(i, true) }
        Retention.prune(folder, settings, setOf(name(1), name(1, true)))
        assertEquals(setOf(name(1), name(1, true)), folder.list().map { it.name() }.toSet())
    }

    @Test fun repeatedAutomaticWritesAndChangingLimitsRemainBoundedAndKeepRetainedContents() {
        for (i in 1..40) {
            write(i); write(i, true)
            Retention.prune(folder, settings, setOf(name(i), name(i, true)))
            assertTrue(folder.list().size <= 10)
        }
        settings.quickTweaksEditedSavesToKeep = 2; settings.quickTweaksRecoverySavesToKeep = 1
        Retention.prune(folder, settings)
        assertEquals(3, folder.list().size)
        assertEquals("campaign-1-40", folder.child(name(40, true)).readString())
        settings.quickTweaksEditedSavesToKeep = 8
        for (i in 41..50) { write(i); Retention.prune(folder, settings) }
        assertEquals(9, folder.list().size)
    }

    @Test fun sharedBaseGameSelectionKeepsTheLimitAndDeletesOldestFirst() {
        val newestFirst = (10 downTo 1).map { FileHandle("Autosave-Rome-" + it) }
        assertEquals(listOf("Autosave-Rome-1", "Autosave-Rome-2", "Autosave-Rome-3", "Autosave-Rome-4"),
            savesBeyondLimit(newestFirst.asSequence(), 6).map { it.name() })
        assertTrue(savesBeyondLimit(newestFirst.asSequence(), 20).isEmpty())
    }

    @Test fun deletionFailureIsReportedAndNeverDeletesTheLatestSave() {
        settings.quickTweaksEditedSavesToKeep = 1
        var attempts = 0
        val old = object : FileHandle(name(1)) { override fun delete(): Boolean { attempts++; return false } }
        val latest = object : FileHandle(name(2)) { override fun delete(): Boolean { fail("Latest save must be kept"); return false } }
        val contents = arrayOf(old, latest)
        val deniedFolder = object : FileHandle(folder.file()) { override fun list() = contents }
        repeat(2) {
            try { Retention.prune(deniedFolder, settings); fail("Cleanup failure must prevent further automatic writes") }
            catch (_: IllegalStateException) { }
        }
        assertEquals(2, attempts)
    }
    @Test fun ordinarySaveWriterPersistsManualOwnershipAndKeepsTheSaveReadable() {
        UncivGame.Current = UncivGame()
        val files = UncivFiles(Gdx.files, folder.path())
        UncivGame.Current.files = files
        UncivGame.Current.settings = settings
        val manual = folder.child("SaveFiles").child(name(1))
        files.saveGame(GameInfo(), manual)
        assertTrue(manual.exists())
        assertTrue(name(1) in files.getGeneralSettings().quickTweaksManualSaves)
        val content = manual.readBytes()
        folder.child("SaveFiles").child(name(2)).writeString("newer automatic", false)
        settings.quickTweaksEditedSavesToKeep = 1
        Retention.prune(Retention.saveFolder(files), settings)
        assertArrayEquals(content, manual.readBytes())
    }
    @Test fun interruptedAutomaticTemporarySavesAreCleanedWithoutTouchingOtherTemporaryFiles() {
        folder.child("." + name(1) + ".tmp").writeString("partial automatic", false)
        folder.child("." + name(1, true) + ".tmp").writeString("partial recovery", false)
        val manual = folder.child(".My manual save.tmp").apply { writeString("manual", false) }
        write(2)
        assertEquals(2, Retention.prune(folder, settings))
        assertEquals("manual", manual.readString())
        assertEquals(2, folder.list().size)
    }

    @Test fun actualBaseGameAutosavesStayBoundedDuringRepeatedTurnsWithoutExtraTemporaryFiles() {
        val backend = object : com.badlogic.gdx.Files by Gdx.files {
            override fun isExternalStorageAvailable() = false
        }
        val files = UncivFiles(backend, folder.path())
        settings.maxAutosavesStored = 2
        files.setGeneralSettings(settings)
        val saves = Retention.saveFolder(files)
        saves.child("My manual campaign").writeString("keep", false)
        val game = GameInfo().apply { currentPlayer = "Test" }
        for (turn in 1..12) {
            for (file in saves.list()) if (file.name().startsWith("Autosave-"))
                file.file().setLastModified(1000L + file.name().substringAfterLast('-').toLong())
            game.turns = turn
            files.autosaves.autoSave(game, nextTurn = true)
            Retention.prune(saves, settings)
            assertTrue(saves.list().size <= 4) // Two numbered autosaves, current Autosave, manual save.
            assertTrue(saves.list().none { it.name().endsWith(".tmp") })
        }
        assertTrue(saves.child("Autosave-Test-12").exists())
        assertTrue(saves.child("Autosave-Test-11").exists())
        assertEquals("keep", saves.child("My manual campaign").readString())
    }

    private fun runtime(): UncivFiles {
        UncivGame.Current = UncivGame()
        UncivGame.Current.settings = settings
        val backend = object : com.badlogic.gdx.Files by Gdx.files {
            override fun isExternalStorageAvailable() = false
        }
        return UncivFiles(backend, folder.path()).also { UncivGame.Current.files = it }
    }
    private fun pair(files: UncivFiles, turn: Int, text: String = "snapshot"): Retention.Names {
        val names = Retention.reserveNames(files, settings, "Rome", turn)
        val saves = Retention.saveFolder(files)
        com.unciv.ui.screens.civilopediascreen.QuickTweaksController.writeNewSave(saves.child(names.recovery), "before-" + text)
        com.unciv.ui.screens.civilopediascreen.QuickTweaksController.writeNewSave(saves.child(names.edited), "after-" + text)
        Retention.prune(saves, settings, setOf(names.edited, names.recovery))
        return names
    }

    @Test fun shortNamesAreReadablePairedCollisionSafeAndOwnershipIsPersistedBeforeWriting() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        saves.child("Quick Tweaks-Rome-42").writeString("manual", false)
        saves.child("Quick Tweaks-Rome-42 (backup)").writeString("manual backup", false)
        val names = Retention.reserveNames(files, settings, "Rome", 42)
        assertEquals("Quick Tweaks-Rome-42-2", names.edited)
        assertEquals("Quick Tweaks-Rome-42-2 (backup)", names.recovery)
        assertEquals(setOf(names.edited, names.recovery), files.getGeneralSettings().quickTweaksAutomaticSaves.keys)
        assertFalse(saves.child(names.edited).exists())
        assertEquals(0, Retention.prune(saves, settings)) // Unwritten reservations expire, not manual files.
        assertTrue(settings.quickTweaksAutomaticSaves.isEmpty())
        assertEquals("manual", saves.child("Quick Tweaks-Rome-42").readString())
        assertEquals("manual backup", saves.child("Quick Tweaks-Rome-42 (backup)").readString())
    }
    @Test fun sameTurnWritesAndSettingsReloadKeepIndependentCapsAndNewestContentsWithoutMetadataGrowth() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        settings.quickTweaksEditedSavesToKeep = 2; settings.quickTweaksRecoverySavesToKeep = 3
        var latest: Retention.Names? = null
        for (i in 1..50) {
            latest = pair(files, 42, i.toString())
            val all = saves.list().filter { it.name().startsWith("Quick Tweaks-") }
            assertEquals(minOf(i, 2), all.count { !it.name().endsWith(" (backup)") })
            assertEquals(minOf(i, 3), all.count { it.name().endsWith(" (backup)") })
            assertTrue(settings.quickTweaksAutomaticSaves.size <= 5)
            assertTrue(files.getGeneralSettings().quickTweaksAutomaticSaves.size <= 7) // At most one reserved pair beyond retained files.
        }
        settings = files.getGeneralSettings()
        Retention.prune(saves, settings)
        assertEquals(5, settings.quickTweaksAutomaticSaves.size)
        assertEquals("after-50", saves.child(latest!!.edited).readString())
        assertEquals("before-50", saves.child(latest.recovery).readString())
        assertTrue(saves.list().none { it.name().endsWith(".tmp") })
    }
    @Test fun oldAndShortAutomaticNamesShareCapsWhileUnregisteredLookalikesRemainManual() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        settings.quickTweaksEditedSavesToKeep = 2; settings.quickTweaksRecoverySavesToKeep = 2
        for (i in 1..6) {
            saves.child(name(i)).writeString("old edit", false)
            saves.child(name(i, true)).writeString("old recovery", false)
        }
        val manual = saves.child("Quick Tweaks-Rome-999").apply { writeString("manual lookalike", false) }
        val oldManual = saves.child(name(1)).apply { writeString("manual legacy", false) }
        Retention.protectManualSave(settings, oldManual.name())
        val current = pair(files, 42)
        assertEquals(6, saves.list().size) // Two automatic kinds with two files each, plus two manual files.
        assertEquals("manual lookalike", manual.readString())
        assertEquals("manual legacy", oldManual.readString())
        assertTrue(saves.child(current.edited).exists()); assertTrue(saves.child(current.recovery).exists())
    }
    @Test fun manualOverwriteOfShortNamePersistsOwnershipTransferIncludingCaseChanges() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        val automatic = pair(files, 42)
        val manual = saves.child(automatic.edited.lowercase())
        files.saveGame(GameInfo(), manual)
        val bytes = manual.readBytes()
        settings = files.getGeneralSettings()
        assertFalse(automatic.edited in settings.quickTweaksAutomaticSaves)
        assertTrue(settings.quickTweaksManualSaves.any { it.equals(automatic.edited, true) })
        settings.quickTweaksEditedSavesToKeep = 1; settings.quickTweaksRecoverySavesToKeep = 1
        for (i in 43..48) pair(files, i)
        Retention.prune(saves, settings)
        assertArrayEquals(bytes, manual.readBytes())
        assertEquals(2, settings.quickTweaksAutomaticSaves.size)
    }
    @Test fun interruptedReadableSavesAreCleanedButManualAndUnknownTemporaryFilesAreNot() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        val names = Retention.reserveNames(files, settings, "Rome", 42)
        val manual = saves.child("." + names.edited + ".tmp")
        files.saveGame(GameInfo(), manual)
        val bytes = manual.readBytes()
        saves.child("." + names.recovery + ".tmp").writeString("partial automatic", false)
        val unknown = saves.child(".Quick Tweaks-Rome-999.tmp").apply { writeString("unowned", false) }
        settings = files.getGeneralSettings()
        assertEquals(1, Retention.prune(saves, settings))
        assertArrayEquals(bytes, manual.readBytes())
        assertEquals("unowned", unknown.readString())
        assertTrue(settings.quickTweaksAutomaticSaves.isEmpty())
    }
    @Test fun safeNamesAndReviewSavesUseTheSameSingleReservationPath() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        val readable = Retention.reserveNames(files, settings, "Rome", 42, includeBackup = false)
        assertEquals("Quick Tweaks-Rome-42", readable.edited)
        assertEquals(setOf(readable.edited), settings.quickTweaksAutomaticSaves.keys)
        com.unciv.ui.screens.civilopediascreen.QuickTweaksController.writeNewSave(saves.child(readable.edited), "reviewed")
        Retention.prune(saves, settings, setOf(readable.edited))
        val strange = Retention.reserveNames(files, settings, "../A:B/C\\D?*|\n" + "x".repeat(100), 43)
        assertTrue(strange.edited.length < 70)
        assertTrue(strange.edited.none { it in "<>:\"/\\|?*" || it.isISOControl() })
        assertTrue(Retention.isGeneratedName(strange.edited))
        assertFalse(saves.child(readable.recovery).exists())
    }
    @Test fun failedOwnershipPersistenceDoesNotCreateUnmanagedAutomaticSavesOrGrowRecords() {
        val files = runtime()
        folder.child("GameSettings.json").mkdirs()
        repeat(3) {
            try { Retention.reserveNames(files, settings, "Rome", 42); fail("Settings persistence must succeed before automatic files") }
            catch (_: com.badlogic.gdx.utils.GdxRuntimeException) { }
            assertTrue(settings.quickTweaksAutomaticSaves.isEmpty())
            assertTrue(Retention.saveFolder(files).list().isEmpty())
        }
    }
    @Test fun bothRealCleanupPathsKeepTheirOwnCountsSettingsAndFilesDuringRepeatedTurns() {
        val files = runtime(); val saves = Retention.saveFolder(files)
        settings.maxAutosavesStored = 2
        settings.quickTweaksEditedSavesToKeep = 3; settings.quickTweaksRecoverySavesToKeep = 1
        val manual = saves.child("My manual campaign").apply { writeString("keep me", false) }
        val game = GameInfo().apply { currentPlayer = "Test" }
        for (turn in 1..16) {
            val ownBefore = saves.list().filter { it.name().startsWith("Quick Tweaks-") }.associate { it.name() to it.readString() }
            if (turn == 9) settings.maxAutosavesStored = 4
            files.setGeneralSettings(settings)
            for (file in saves.list().filter { it.name().startsWith("Autosave-") })
                file.file().setLastModified(1000L + file.name().substringAfterLast('-').toLong())
            game.turns = turn
            files.autosaves.autoSave(game, nextTurn = true)
            assertEquals(ownBefore, saves.list().filter { it.name().startsWith("Quick Tweaks-") }.associate { it.name() to it.readString() })
            val baseBefore = saves.list().filter { it.name().startsWith("Autosave") }.associate { it.name() to it.readString() }
            if (turn == 7) { settings.quickTweaksEditedSavesToKeep = 1; settings.quickTweaksRecoverySavesToKeep = 3 }
            pair(files, turn)
            assertEquals(baseBefore, saves.list().filter { it.name().startsWith("Autosave") }.associate { it.name() to it.readString() })
            assertTrue(baseBefore.size <= settings.maxAutosavesStored + 1)
            assertTrue(saves.list().count { it.name().startsWith("Quick Tweaks-") && !it.name().endsWith(" (backup)") } <= settings.quickTweaksEditedSavesToKeep)
            assertTrue(saves.list().count { it.name().endsWith(" (backup)") } <= settings.quickTweaksRecoverySavesToKeep)
            assertEquals(settings.maxAutosavesStored, files.getGeneralSettings().maxAutosavesStored)
            assertEquals("keep me", manual.readString())
            assertTrue(saves.list().none { it.name().endsWith(".tmp") })
        }
        assertTrue(saves.child("Autosave-Test-16").exists())
        assertTrue(saves.child("Autosave-Test-15").exists())
        assertTrue(saves.child("Autosave").exists())
    }

}
