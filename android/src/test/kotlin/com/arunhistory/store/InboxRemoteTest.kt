package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class InboxRemoteTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")

    // 20 §15.2：受信箱は 3 時間、受け取りオンで 15 分。
    @Test
    fun inboxInterval() {
        assertEquals(180, InboxPolicy.intervalMinutes(false))
        assertEquals(15, InboxPolicy.intervalMinutes(true))
        assertEquals(5, InboxPolicy.initialDelayMinutes(ZonedDateTime.of(2026, 12, 23, 10, 10, 0, 0, tokyo), true))
    }

    // 20 §15.2：チャンネルの振り分け。
    @Test
    fun channels() {
        assertEquals("update", InboxPolicy.channel("update"))
        assertEquals("news", InboxPolicy.channel("new_app"))
        assertEquals("news", InboxPolicy.channel("release_prereg"))
        assertEquals("review", InboxPolicy.channel("review_reply"))
        assertEquals("remote", InboxPolicy.channel("remote_install"))
        assertEquals("account", InboxPolicy.channel("account"))
        assertEquals("notice", InboxPolicy.channel("maintenance"))
    }

    // 20 §15.2：リモートインストールの Wi-Fi 待ち。
    @Test
    fun remoteWaitsForWifi() {
        assertEquals(RemoteAction.WAIT_WIFI, RemotePolicy.decide("requested", true, true, wifiOnly = true, onWifi = false))
        assertEquals(RemoteAction.UPDATE_SILENTLY, RemotePolicy.decide("requested", true, true, wifiOnly = false, onWifi = false))
        assertNull(RemotePolicy.nextStatus(RemoteAction.WAIT_WIFI))
    }

    // 20 §15.2：新規は通知、更新は確認なし。
    @Test
    fun remoteNewNotifiesUpdateSilent() {
        assertEquals(RemoteAction.DOWNLOAD_AND_NOTIFY, RemotePolicy.decide("requested", true, false, true, true))
        assertEquals(RemoteAction.UPDATE_SILENTLY, RemotePolicy.decide("requested", true, true, true, true))
        assertEquals("downloading", RemotePolicy.nextStatus(RemoteAction.UPDATE_SILENTLY))
        assertEquals("waiting_user", RemoteTracker.statusFor(PackageInstallerStatus.NEEDS_USER))
        assertEquals("installed", RemoteTracker.statusFor(PackageInstallerStatus.SUCCESS))
        assertEquals(RemoteAction.NOTHING, RemotePolicy.decide("installed", true, true, true, true))
    }

    // 20 §15.2：受け取りオフで未完了を取り消す。
    @Test
    fun remoteOffCancels() {
        listOf("requested", "downloading", "waiting_user").forEach {
            assertEquals(RemoteAction.CANCEL, RemotePolicy.decide(it, false, true, true, true))
        }
        assertEquals(RemoteAction.NOTHING, RemotePolicy.decide("cancelled", false, true, true, true))
        assertEquals("cancelled", RemotePolicy.nextStatus(RemoteAction.CANCEL))
    }
}
