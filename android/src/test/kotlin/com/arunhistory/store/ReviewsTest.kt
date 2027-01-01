package com.arunhistory.store

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewsTest {
    // 20 §15.2：レビューを書く画面の書けない理由 4 種（＋保護者）を 1 件で。
    @Test
    fun refusalReasons() {
        assertEquals(R.string.review_no_entitlement, ReviewPolicy.refusal("not_eligible", "not_entitled"))
        assertEquals(R.string.review_inactive, ReviewPolicy.refusal("not_eligible", "account_inactive"))
        assertEquals(R.string.review_blocked, ReviewPolicy.refusal("review_blocked", null))
        assertEquals(R.string.review_suspended, ReviewPolicy.refusal("account_suspended", null))
        assertEquals(R.string.review_parent, ReviewPolicy.refusal("blocked_by_parent", null))
        assertEquals(R.string.review_staff, ReviewPolicy.refusal("staff_review", null))
        assertNull(ReviewPolicy.refusal("rate_limited", null))
    }

    // 20 §15.2：星の平均は公開 3 件未満なら出さない。
    @Test
    fun averageNeedsThree() {
        assertNull(ReviewPolicy.average(ReviewSummary(4.0, 2)))
        assertEquals("4.3", ReviewPolicy.average(ReviewSummary(4.333, 3)))
        assertNull(ReviewPolicy.average(ReviewSummary(null, 5)))
    }

    // 20 §15.2：ほしいもの・事前登録のボタンの状態。
    @Test
    fun listButtons() {
        assertEquals(ListButton.LOGIN, ListPolicy.wish("published", false, null))
        assertEquals(ListButton.HIDDEN, ListPolicy.wish("published", true, null))
        assertEquals(ListButton.ADD, ListPolicy.wish("published", true, false))
        assertEquals(ListButton.REMOVE, ListPolicy.wish("published", true, true))
        assertEquals(ListButton.HIDDEN, ListPolicy.wish("coming_soon", true, false))
        assertEquals(ListButton.ADD, ListPolicy.preregistration("coming_soon", true, null))
        assertEquals(ListButton.REMOVE, ListPolicy.preregistration("coming_soon", true, "notify"))
        assertEquals(ListButton.HIDDEN, ListPolicy.preregistration("published", true, null))
    }

    // 23 §6.2：レビュー本文 <b>x</b> は文字のまま（読み取りで変えない・送る形も 1000 文字まで）。
    @Test
    fun bodyStaysText() {
        val page =
            Json { ignoreUnknownKeys = true }.decodeFromString<ReviewPage>(
                """{"summary":{"average":null,"count":1,"histogram":[0,0,0,0,1]},
            "items":[{"id":"r1","rating":5,"body":"<b>x</b>","author_name":"a"}],"next_cursor":null}""",
            )
        assertEquals("<b>x</b>", page.items.single().body)
        assertTrue(ReviewPolicy.canSubmit(5, "x".repeat(1000)))
        assertFalse(ReviewPolicy.canSubmit(5, "x".repeat(1001)))
        assertFalse(ReviewPolicy.canSubmit(0, ""))
        assertEquals("""{"rating":4,"body":"","version_name":"1.2.0"}""", ReviewPolicy.putBody(4, "", "1.2.0"))
    }
}
