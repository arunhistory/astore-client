package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// 20 §5：レビュー（書く・直す・消す・役に立った・通報）。本文はいつも文字のまま出す（23 §6.2）。

@Serializable
data class ReviewSummary(val average: Double? = null, val count: Int = 0, val histogram: List<Int> = List(5) { 0 })

@Serializable
data class ReviewReply(val body: String, val created_at: String)

@Serializable
data class Review(
    val id: String,
    val rating: Int,
    val body: String = "",
    val version_name: String? = null,
    val author_name: String = "",
    val created_at: String = "",
    val edited: Boolean = false,
    val helpful_count: Int = 0,
    val reply: ReviewReply? = null,
    val mine: Boolean = false,
    val voted: Boolean = false,
)

@Serializable
data class ReviewPage(
    val summary: ReviewSummary = ReviewSummary(),
    val items: List<Review> = emptyList(),
    val next_cursor: String? = null,
)

object ReviewPolicy {
    const val MAX_BODY = 1000
    val sorts = listOf("helpful", "new", "rating_desc", "rating_asc")
    val reportReasons = listOf("offensive", "personal_info", "spam", "unrelated", "other")

    // 公開が 3 件未満なら平均を出さない（20 §5.6）。
    fun average(summary: ReviewSummary): String? =
        summary.average?.takeIf { summary.count >= 3 }?.let { String.format(java.util.Locale.ROOT, "%.1f", it) }

    // 書けない理由（20 §5.7 の 403）→ 画面の言葉。
    fun refusal(
        code: String,
        reason: String?,
    ): Int? =
        when {
            code == "not_eligible" && reason == "not_entitled" -> R.string.review_no_entitlement
            code == "not_eligible" -> R.string.review_inactive
            code == "review_blocked" -> R.string.review_blocked
            code == "account_suspended" -> R.string.review_suspended
            code == "blocked_by_parent" -> R.string.review_parent
            code == "staff_review" -> R.string.review_staff
            else -> null
        }

    fun canSubmit(
        rating: Int,
        body: String,
    ) = rating in 1..5 && body.length <= MAX_BODY

    fun putBody(
        rating: Int,
        body: String,
        version: String?,
    ): String =
        buildJsonObject {
            put("rating", rating)
            put("body", body)
            version?.let { put("version_name", it) }
        }.toString()
}

internal class ReviewsApi(private val api: StoreApi) {
    fun page(
        slug: String,
        sort: String,
        stars: Int?,
        cursor: String?,
    ): ReviewPage {
        val query =
            buildMap {
                put("sort", sort)
                stars?.let { put("stars", it.toString()) }
                cursor?.let { put("cursor", it) }
            }
        return api.json.decodeFromString(api.call("/v1/apps/$slug/reviews", query))
    }

    fun save(
        slug: String,
        rating: Int,
        body: String,
        version: String?,
    ) {
        api.call("/v1/apps/$slug/reviews/mine", method = "PUT", body = ReviewPolicy.putBody(rating, body, version))
    }

    fun remove(slug: String) {
        api.call("/v1/apps/$slug/reviews/mine", method = "DELETE", allowAnySuccess = true)
    }

    fun helpful(
        id: String,
        on: Boolean,
    ) {
        api.call("/v1/reviews/$id/helpful", method = if (on) "PUT" else "DELETE", allowAnySuccess = true)
    }

    fun report(
        id: String,
        reason: String,
        detail: String,
    ) {
        val body =
            buildJsonObject {
                put("reason", reason)
                put("detail", detail)
            }.toString()
        api.call("/v1/reviews/$id/report", body = body, allowAnySuccess = true)
    }
}

@Composable
fun ReviewsSection(
    activity: MainActivity,
    app: AppDetail,
    version: String?,
) {
    val api = remember { ReviewsApi((activity.application as StoreApplication).api) }
    val owner = activity.state.me?.id
    var sort by remember(app.slug) { mutableStateOf(ReviewPolicy.sorts.first()) }
    var stars by remember(app.slug) { mutableStateOf<Int?>(null) }
    var page by remember(app.slug, owner) { mutableStateOf<ReviewPage?>(null) }
    var message by remember(app.slug, owner) { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(app.slug, owner, sort, stars, reload) {
        activity.task({ api.page(app.slug, sort, stars, null) }) { page = it }
    }
    Text(stringResource(R.string.review_title), style = MaterialTheme.typography.titleMedium)
    val current = page ?: return
    val average = ReviewPolicy.average(current.summary)
    Text(
        if (average == null) {
            stringResource(R.string.review_few)
        } else {
            stringResource(R.string.review_average, average, current.summary.count)
        },
    )
    Row {
        ReviewPolicy.sorts.forEach { key ->
            FilterChip(selected = sort == key, onClick = { sort = key }, label = { Text(sortLabel(key)) })
        }
    }
    Row {
        FilterChip(selected = stars == null, onClick = { stars = null }, label = { Text(stringResource(R.string.review_all)) })
        (5 downTo 1).forEach { n ->
            FilterChip(selected = stars == n, onClick = { stars = n }, label = { Text("★$n") })
        }
    }
    if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
    if (owner != null && SupportPolicy.allowed(activity.state.me?.status, StoreAction.REVIEW)) {
        val mine = current.items.firstOrNull { it.mine }
        ReviewForm(mine) { rating, body ->
            activity.task({ api.save(app.slug, rating, body, version) }, { e ->
                message = refusalText(activity, e)
                true
            }) {
                message = ""
                reload++
            }
        }
        if (mine != null) {
            TextButton(onClick = {
                activity.task({ api.remove(app.slug) }) { reload++ }
            }) { Text(stringResource(R.string.review_delete)) }
        }
    }
    val canAct = owner != null && SupportPolicy.allowed(activity.state.me?.status, StoreAction.REVIEW)
    current.items.forEach { review -> ReviewCard(activity, api, review, canAct) { reload++ } }
}

private fun refusalText(
    activity: MainActivity,
    e: ApiException,
): String =
    ReviewPolicy.refusal(e.code, e.reason)?.let(activity::getString)
        ?: e.message ?: activity.getString(R.string.account_failed)

@Composable
private fun sortLabel(key: String) =
    stringResource(
        when (key) {
            "new" -> R.string.review_sort_new
            "rating_desc" -> R.string.review_sort_high
            "rating_asc" -> R.string.review_sort_low
            else -> R.string.review_sort_helpful
        },
    )

@Composable
private fun ReviewForm(
    mine: Review?,
    submit: (Int, String) -> Unit,
) {
    var rating by remember(mine?.id) { mutableIntStateOf(mine?.rating ?: 0) }
    var body by remember(mine?.id) { mutableStateOf(mine?.body.orEmpty()) }
    Text(stringResource(if (mine == null) R.string.review_write else R.string.review_edit))
    Row {
        (1..5).forEach { n ->
            FilterChip(selected = rating == n, onClick = { rating = n }, label = { Text("★$n") })
        }
    }
    OutlinedTextField(
        body,
        { if (it.length <= ReviewPolicy.MAX_BODY) body = it },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.review_body)) },
        supportingText = { Text("${body.length}/${ReviewPolicy.MAX_BODY}") },
    )
    Button(enabled = ReviewPolicy.canSubmit(rating, body), onClick = { submit(rating, body) }) {
        Text(stringResource(R.string.review_send))
    }
}

@Composable
private fun ReviewCard(
    activity: MainActivity,
    api: ReviewsApi,
    review: Review,
    loggedIn: Boolean,
    changed: () -> Unit,
) {
    var reporting by remember(review.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("★".repeat(review.rating) + "☆".repeat(5 - review.rating) + "  " + review.author_name)
        review.version_name?.let { Text(stringResource(R.string.review_version, it)) }
        // Text は HTML を解かない（<b>x</b> もそのまま出る）。
        if (review.body.isNotEmpty()) Text(review.body)
        if (review.edited) Text(stringResource(R.string.review_edited))
        review.reply?.let { Text(stringResource(R.string.review_reply, it.body)) }
        Row {
            Text(stringResource(R.string.review_helpful_count, review.helpful_count))
            if (loggedIn && !review.mine) {
                TextButton(onClick = { activity.task({ api.helpful(review.id, !review.voted) }) { changed() } }) {
                    Text(stringResource(if (review.voted) R.string.review_unhelpful else R.string.review_helpful))
                }
                TextButton(onClick = { reporting = true }) { Text(stringResource(R.string.review_report)) }
            }
        }
    }
    if (reporting) {
        ReportDialog(onDismiss = { reporting = false }) { reason, detail ->
            reporting = false
            activity.task({ api.report(review.id, reason, detail) }) {
                activity.state.error = activity.getString(R.string.review_reported)
            }
        }
    }
}

@Composable
private fun ReportDialog(
    onDismiss: () -> Unit,
    send: (String, String) -> Unit,
) {
    var reason by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.review_report)) },
        text = {
            Column {
                ReviewPolicy.reportReasons.forEach { key ->
                    FilterChip(selected = reason == key, onClick = { reason = key }, label = { Text(reportLabel(key)) })
                }
                OutlinedTextField(
                    detail,
                    { if (it.length <= 500) detail = it },
                    label = { Text(stringResource(R.string.review_report_detail)) },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = reason != null, onClick = { reason?.let { send(it, detail) } }) {
                Text(stringResource(R.string.review_send))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.account_close)) } },
    )
}

@Composable
private fun reportLabel(key: String) =
    stringResource(
        when (key) {
            "offensive" -> R.string.report_offensive
            "personal_info" -> R.string.report_personal
            "spam" -> R.string.report_spam
            "unrelated" -> R.string.report_unrelated
            else -> R.string.report_other
        },
    )
