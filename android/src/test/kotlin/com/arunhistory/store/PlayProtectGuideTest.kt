package com.arunhistory.store

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayProtectGuideTest {
    @Test
    fun wp14cJ01FirstInstallOnly() {
        assertFalse(PlayProtectGuide.shouldShow(false, false))
        assertTrue(PlayProtectGuide.shouldShow(true, false))
        assertFalse(PlayProtectGuide.shouldShow(true, PlayProtectGuide.afterAcknowledgement(false)))
    }

    @Test
    fun wp14cJ02Suppress() {
        assertFalse(PlayProtectGuide.shouldShow(true, PlayProtectGuide.afterAcknowledgement(true)))
    }

    @Test
    fun wp14cJ03Blocked() {
        assertEquals("Google Play プロテクトがインストールを止めました。時間をおいて再試行するか、運営者にお知らせください",
            PlayProtectGuide.installResult(PackageInstaller.STATUS_FAILURE_BLOCKED))
        assertEquals("インストール完了", PlayProtectGuide.installResult(PackageInstaller.STATUS_SUCCESS))
        assertEquals("インストールに失敗しました（4）", PlayProtectGuide.installResult(4))
    }
}
