package com.arunhistory.store.admin

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainTest {
    @Test
    fun wp17cU02PublicHost() {
        // 管理ホストと公開ホストを分離したまま、既定値と設定による上書きを確認する。
        val host = System.getenv("ASTORE_STORE_HOST") ?: "penaceoc.com"
        assertEquals(host, BuildConfig.STORE_HOST)
        val policy = AdminPolicy("admin.example.ts.net", BuildConfig.STORE_HOST)
        val url = "https://$host/v1/github/manifest-start?state=" + "a".repeat(43)
        assertEquals(Navigation.CUSTOM_TAB, policy.navigation(url, policy.origin + "/admin/github", true))
        assertEquals("https://admin.example.ts.net:8443", policy.origin)
    }
}
