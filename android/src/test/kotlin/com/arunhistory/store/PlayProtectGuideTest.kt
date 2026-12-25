package com.arunhistory.store

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayProtectGuideTest {
    init {
        TestWords.install()
    }

    @Test
    fun wp14cJ01FirstInstallOnly() {
        assertFalse(PlayProtectGuide.shouldShow(false, null))
        assertTrue(PlayProtectGuide.shouldShow(true, null))
        assertEquals("acknowledged", PlayProtectGuide.afterAcknowledgement(false))
        assertFalse(PlayProtectGuide.shouldShow(true, PlayProtectGuide.afterAcknowledgement(false)))
    }

    @Test
    fun wp14cJ02Suppress() {
        assertEquals("suppressed", PlayProtectGuide.afterAcknowledgement(true))
        assertFalse(PlayProtectGuide.shouldShow(true, PlayProtectGuide.afterAcknowledgement(true)))
    }

    @Test
    fun wp14cJ03Blocked() {
        assertEquals(
            "Google Play プロテクトがインストールを止めました。時間をおいて再試行するか、運営者にお知らせください",
            PlayProtectGuide.installResult(PackageInstaller.STATUS_FAILURE_BLOCKED),
        )
        assertEquals("インストール完了", PlayProtectGuide.installResult(PackageInstaller.STATUS_SUCCESS))
        assertEquals("ファイルが壊れていたため、インストールに失敗しました", PlayProtectGuide.installResult(4))
        assertEquals("インストールを取り消しました", PlayProtectGuide.installResult(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals("インストールに失敗しました（99）", PlayProtectGuide.installResult(99))
    }
}
