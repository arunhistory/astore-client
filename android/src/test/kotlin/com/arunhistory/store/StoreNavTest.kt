package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreNavTest {
    // 左上の「←」：下の画面は親へ、詳細やお知らせは来たもとのタブへ。
    @Test
    fun backGoesToParent() {
        assertEquals(Screen.SETTINGS, StoreNav.parent(Screen.ACCOUNT, Screen.HOME))
        assertEquals(Screen.SETTINGS, StoreNav.parent(Screen.ORDERS, Screen.SEARCH))
        assertEquals(Screen.SETTINGS, StoreNav.parent(Screen.DEVICES, Screen.LIBRARY))
        assertEquals(Screen.SEARCH, StoreNav.parent(Screen.DETAIL, Screen.SEARCH))
        assertEquals(Screen.LIBRARY, StoreNav.parent(Screen.INBOX, Screen.LIBRARY))
        assertEquals(Screen.HOME, StoreNav.parent(Screen.DETAIL, Screen.DETAIL))
        for (tab in StoreNav.tabs) assertEquals(tab, StoreNav.parent(tab, Screen.HOME))
    }

    // 下のメニューは 4 つ。「設定」ではなく「マイページ」。
    @Test
    fun tabsAndTitles() {
        assertEquals(listOf(Screen.HOME, Screen.SEARCH, Screen.LIBRARY, Screen.SETTINGS), StoreNav.tabs)
        assertTrue(StoreNav.isTop(Screen.SETTINGS))
        assertFalse(StoreNav.isTop(Screen.ACCOUNT))
        assertEquals(R.string.ui_title_account, StoreNav.title(Screen.ACCOUNT))
        assertNull(StoreNav.title(Screen.LOGIN))
    }

    // 本人確認は 1 回通れば 9 分は聞き直さない（サーバーは 10 分）。
    @Test
    fun reauthWindow() {
        val now = 1_000_000L
        val until = ReauthWindow.until(now)
        assertTrue(ReauthWindow.valid(until, now + 8 * 60 * 1000L))
        assertFalse(ReauthWindow.valid(until, now + 9 * 60 * 1000L))
        assertFalse(ReauthWindow.valid(0L, now))
    }

    @Test
    fun libraryFilter() {
        assertTrue(LibraryFilter.UPDATE.matches(AppState.UPDATE))
        assertFalse(LibraryFilter.UPDATE.matches(AppState.OPEN))
        assertTrue(LibraryFilter.INSTALLED.matches(AppState.OPEN))
        assertTrue(LibraryFilter.INSTALLED.matches(AppState.UPDATE))
        assertTrue(LibraryFilter.NOT_INSTALLED.matches(AppState.INSTALL))
        assertFalse(LibraryFilter.NOT_INSTALLED.matches(AppState.OPEN))
        for (state in AppState.entries) assertTrue(LibraryFilter.ALL.matches(state))
    }

    // ダウンロード画面：終わった記録（最新版です・インストール完了）は出さず、失敗や一時停止は出す。
    @Test
    fun downloadsShowOnlyWhatNeedsAttention() {
        assertTrue(DownloadsPolicy.visible(false, "", ""))
        assertFalse(DownloadsPolicy.visible(true, "", "最新版です"))
        assertFalse(DownloadsPolicy.visible(true, "", "インストール完了"))
        assertFalse(DownloadsPolicy.visible(true, "", "更新を準備しました"))
        // 確認画面で自分で取り消したもの（旧表示の（3）を含む）は残さない。失敗は残す。
        assertFalse(DownloadsPolicy.visible(true, "", "インストールに失敗しました（3）"))
        assertFalse(DownloadsPolicy.visible(true, "", "インストールを取り消しました"))
        assertTrue(DownloadsPolicy.visible(true, "", "インストールに失敗しました（9）"))
        assertTrue(DownloadsPolicy.visible(true, "", "空き容量が足りないため、インストールに失敗しました"))
        assertTrue(DownloadsPolicy.visible(true, "", "一時停止"))
        assertTrue(DownloadsPolicy.visible(true, "", DownloadJobs.CONSENT_MESSAGE))
        assertFalse(DownloadsPolicy.visible(true, "cancel", "インストールに失敗しました（9）"))
    }
}
