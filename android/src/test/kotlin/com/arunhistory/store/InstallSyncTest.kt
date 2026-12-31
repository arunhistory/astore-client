package com.arunhistory.store

import android.content.pm.PackageInstaller
import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

// 更新が終わっても詳細のボタンが「更新」のままだった不具合（2026-12-27）。
class InstallSyncTest {
    init {
        TestWords.install()
    }

    private val pkg = "jp.arun.kingdom30"
    private val build =
        Build(
            "android",
            "available",
            listOf(BuildFile("7df14f41-51ac-4bca-b99e-6dc0b7e96f1c", "universal", 10, "a".repeat(64), 16, "signer")),
        )
    private val old = Installed(15, "signer")
    private val new = Installed(16, "signer")

    private fun entry(
        state: AppState,
        owned: Boolean = true,
    ) = LibraryEntry(
        AppDetail(
            "kingdom30",
            "30日王国",
            android_package = pkg,
            products = listOf(Product("p", "kingdom30.free", "30日王国", "free", listOf("android"), owned = owned)),
        ),
        build,
        state,
    )

    private fun after(
        entry: LibraryEntry,
        found: Installed?,
    ) = InstallSync.recheck(entry, InstallSync.owned(entry.detail), mapOf(pkg to found))

    private fun job(
        outcome: String,
        install: String? = outcome,
        state: WorkInfo.State = WorkInfo.State.SUCCEEDED,
    ) = AppDownload(UUID.randomUUID(), DownloadJobs.Target(pkg, false, 16, true), state, "", install, outcome, 0, 0)

    @Test
    fun silentUpdateTurnsIntoOpen() {
        val before = after(entry(AppState.UPDATE), old)
        assertEquals("更新", stateText(before.state))
        // 確認画面なしで入れている間は「更新」を押せる形に戻さない。
        val running = job(Words.get(R.string.ui_dl_installing))
        assertTrue(DownloadsPolicy.visible(true, "", running.outcome))
        assertFalse(running.idle)
        assertEquals(running, DownloadsPolicy.pick(listOf(running), before))

        val code = InstallSync.code(PackageInstaller.STATUS_SUCCESS, false, "INSTALL_SUCCEEDED")
        assertEquals(InstallCode.DONE, code)
        assertEquals("更新しました", InstallSync.doneText(true))
        assertEquals("開く", stateText(after(before, new).state))
        // ライブラリの行も同じ決め方。
        assertEquals(AppState.OPEN, InstallSync.recheck(before, true, mapOf(pkg to new)).state)
    }

    @Test
    fun confirmedInstallTurnsIntoOpen() {
        val before = after(entry(AppState.INSTALL), null)
        assertEquals(AppState.INSTALL, before.state)
        val waiting = job(Words.get(R.string.ui_dl_confirming))
        assertTrue(DownloadsPolicy.visible(true, "", waiting.outcome))
        assertTrue(waiting.idle)
        assertEquals(InstallCode.DONE, InstallSync.code(PackageInstaller.STATUS_SUCCESS, true, null))
        assertEquals("インストールしました", InstallSync.doneText(false))
        assertEquals("開く", stateText(after(before, new).state))
    }

    @Test
    fun uninstallTurnsIntoInstall() {
        assertEquals("インストール", stateText(after(entry(AppState.OPEN), null).state))
        assertEquals("入手", stateText(after(entry(AppState.OPEN, owned = false), null).state))
        // 調べていないアプリは変えない。
        val other = entry(AppState.OPEN)
        assertEquals(other, InstallSync.recheck(other, true, mapOf("jp.arun.other" to null)))
        assertEquals(setOf(pkg), InstallSync.packages(other, listOf(other)))
    }

    @Test
    fun pressingAgainOnLatestRefreshes() {
        val stale = entry(AppState.UPDATE)
        assertEquals("すでに最新版が入っています", InstallSync.workText(DownloadJobs.LATEST_MESSAGE))
        assertNull(InstallSync.workText("一時停止"))
        val fixed = after(stale, new)
        assertEquals("開く", stateText(fixed.state))
        // 最新版が入ったら、前の失敗は出さない。
        val failed = job("空き容量が足りないため、インストールに失敗しました")
        assertEquals(failed, DownloadsPolicy.pick(listOf(failed), stale))
        assertNull(DownloadsPolicy.pick(listOf(failed), fixed))
    }

    @Test
    fun abortedBySystemIsShownButOwnCancelIsNot() {
        val aborted = PackageInstaller.STATUS_FAILURE_ABORTED
        val silent = InstallSync.code(aborted, false, null)
        assertEquals(InstallCode.STOPPED, silent)
        val verifier = InstallSync.code(aborted, true, "INSTALL_FAILED_VERIFICATION_FAILURE: Install not allowed")
        assertEquals(InstallCode.STOPPED, verifier)
        val reason = InstallSync.text(aborted, silent)
        assertTrue(DownloadsPolicy.visible(true, "", reason))
        assertTrue(DownloadsPolicy.needsAction(reason))

        val own = InstallSync.code(aborted, true, "INSTALL_FAILED_ABORTED: User rejected permissions")
        assertEquals(InstallCode.CANCELLED, own)
        assertFalse(DownloadsPolicy.visible(true, "", InstallSync.text(aborted, own)))

        val blocked = PackageInstaller.STATUS_FAILURE_BLOCKED
        assertTrue(DownloadsPolicy.needsAction(InstallSync.text(blocked, InstallSync.code(blocked, false, null))))
        assertTrue(DownloadsPolicy.needsAction(DownloadJobs.SIGNOFF_MESSAGE))
        // 止められても、前の版が残っていればボタンは「更新」のまま。
        assertEquals(AppState.UPDATE, after(entry(AppState.UPDATE), old).state)
    }

    // 「インストール中」のまま戻れなくなった不具合（2026-12-28）。
    @Test
    fun stuckInstallIsReleased() {
        val minute = 60_000L
        assertEquals(InstallStuck.DONE, InstallSync.stuck(16, 16, false, null))
        assertEquals(InstallStuck.DONE, InstallSync.stuck(17, 16, true, minute))
        assertEquals(InstallStuck.WAIT, InstallSync.stuck(null, 16, true, 30 * minute))
        assertEquals(InstallStuck.WAIT, InstallSync.stuck(15, 16, false, minute))
        assertEquals(InstallStuck.LOST, InstallSync.stuck(null, 16, false, 2 * minute))
        assertEquals(InstallStuck.LOST, InstallSync.stuck(null, 16, true, 24 * 60 * minute))
        // 1.3.2 までに始めて残ったもの（時刻の記録が無い）
        assertEquals(InstallStuck.LOST, InstallSync.stuck(null, 1, true, null))
        // 時計が戻されたもの
        assertEquals(InstallStuck.LOST, InstallSync.stuck(null, 1, true, -1))
    }

    @Test
    fun restartButtonAppears() {
        val installing = Words.get(R.string.ui_dl_installing)
        assertTrue(InstallSync.mayRestart(Words.get(R.string.ui_dl_confirming), 0))
        assertFalse(InstallSync.mayRestart(installing, 119_000))
        assertTrue(InstallSync.mayRestart(installing, 120_000))
        assertTrue(InstallSync.mayRestart(installing, null))
        assertFalse(InstallSync.mayRestart(null, null))
        val lost = job(Words.get(R.string.ui_install_lost))
        assertTrue(DownloadsPolicy.needsAction(lost.outcome))
        assertTrue(DownloadsPolicy.visible(true, "", lost.outcome))
        assertTrue(lost.idle)
    }
}
