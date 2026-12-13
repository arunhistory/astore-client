package com.arunhistory.store.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.javascript.Context
import java.io.File
import java.net.URI

// 管理アプリはA17を既存のmTLS WebViewで表示する。
// 画面が実際に使用する共有関数をJVMで実行し、重複実装を検査対象にしない。
class DemographicsTest {
    private fun js(expression: String): String {
        val context = Context.enter()
        try {
            context.optimizationLevel = -1
            val scope = context.initStandardObjects()
            val path = requireNotNull(System.getProperty("astore.demographics.contract"))
            val source = File(path).readText().replace("export function ", "function ")
            context.evaluateString(scope, source, "demographics-contract.js", 1, null)
            return Context.toString(context.evaluateString(scope, expression, "test", 1, null))
        } finally {
            Context.exit()
        }
    }

    private val filter = "{from:'2026-12-01',to:'2026-12-12',app_id:'app'}"
    private val cell = "{age_band:'18_24',gender:'female',count:null}"

    @Test
    fun wp18a05() {
        val policy = AdminPolicy("fixture.ts.net", "penaceoc.com")
        assertTrue(policy.adminResource(policy.origin + "/admin/demographics"))
        assertEquals("—", js("countLabel(null)"))
        assertEquals("0", js("countLabel(0)"))
    }

    @Test
    fun wp18a06() {
        val path = URI(js("topPath($filter,$cell)"))
        assertEquals("/admin/v1/stats/demographics/top", path.path)
        assertTrue(path.query.contains("age_band=18_24"))
        assertTrue(path.query.contains("gender=female"))
        assertTrue(path.query.contains("limit=20"))
        assertFalse(path.query.contains("metric="))
        assertFalse(path.query.contains("app_id="))
    }

    @Test
    fun wp18a07() {
        for (granularity in listOf("day", "week", "month")) {
            val path = URI(js("seriesPath($filter,'$granularity',$cell)"))
            assertEquals("/admin/v1/stats/demographics/series", path.path)
            assertTrue(path.query.contains("granularity=$granularity"))
            assertTrue(path.query.contains("app_id=app"))
            assertTrue(path.query.contains("age_band=18_24"))
            assertFalse(path.query.contains("metric="))
        }
    }
}
