package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import kotlinx.serialization.encodeToString

// 22 §12E：問い合わせはアプリのアカウント画面から（Web では受け付けない）。
// §12F：停止中の人は、ライブラリ（開く・更新）と異議の問い合わせだけ使える。

@Serializable
data class DeviceInfo(val model: String, val os_version: String, val app_version: String)

@Serializable
data class InquiryInput(
    val category: String,
    val app_slug: String = "",
    val body: String,
    val device_info: DeviceInfo? = null,
)

@Serializable
data class TicketItem(
    val number: Long,
    val category: String,
    val status: String,
    val updated_at: String,
    val unread: Boolean = false,
)

@Serializable
data class TicketList(val items: List<TicketItem> = emptyList())

@Serializable
data class TicketMessage(val author: String, val body: String, val created_at: String)

@Serializable
data class TicketThread(
    val number: Long,
    val category: String,
    val subject: String = "",
    val status: String,
    val messages: List<TicketMessage> = emptyList(),
)

@Serializable
private data class Appended(val body: String)

enum class StoreAction { BROWSE, ACQUIRE, OPEN, UPDATE, REVIEW, LISTS, INQUIRY, APPEAL, SETTINGS }

object SupportPolicy {
    val categories = listOf("bug", "request", "payment", "report", "account", "privacy_request", "other")
    const val MAX_BODY = 4000

    // 端末情報は本人が選んだときだけ付ける。
    fun input(
        category: String,
        slug: String,
        body: String,
        attach: Boolean,
        device: DeviceInfo,
    ): InquiryInput {
        require(category in categories && body.isNotBlank() && body.length <= MAX_BODY)
        return InquiryInput(category, slug, body.trim(), device.takeIf { attach })
    }

    fun allowed(
        status: String?,
        action: StoreAction,
    ): Boolean = status != "suspended" || action in setOf(StoreAction.BROWSE, StoreAction.OPEN, StoreAction.UPDATE, StoreAction.APPEAL)

    // 停止中の人の問い合わせは異議（account）だけ。
    fun categoriesFor(status: String?) = if (status == "suspended") listOf("account") else categories
}

internal class SupportApi(private val api: StoreApi, private val identity: String) {
    fun list(): List<TicketItem> = api.json.decodeFromString<TicketList>(api.call("/v1/me/tickets", expectedIdentity = identity)).items

    fun thread(number: Long): TicketThread = api.json.decodeFromString(api.call("/v1/support/tickets/$number", expectedIdentity = identity))

    fun create(input: InquiryInput) {
        api.call("/v1/support/tickets", body = api.json.encodeToString(input), retryTransient = false, expectedIdentity = identity)
    }

    fun append(
        number: Long,
        body: String,
    ) {
        require(body.isNotBlank() && body.length <= SupportPolicy.MAX_BODY)
        api.call(
            "/v1/support/tickets/$number/messages",
            body = api.json.encodeToString(Appended(body.trim())),
            retryTransient = false,
            expectedIdentity = identity,
        )
    }
}

internal fun currentDeviceInfo() =
    DeviceInfo(
        android.os.Build.MODEL.take(60),
        ("Android " + android.os.Build.VERSION.RELEASE).take(40),
        BuildConfig.VERSION_NAME.take(40),
    )

@Composable
internal fun SupportForm(
    form: AccountEditor,
    me: Me,
) {
    val api = remember { SupportApi((form.activity.application as StoreApplication).api, form.api.identity) }
    var items by remember { mutableStateOf<List<TicketItem>?>(null) }
    var open by remember { mutableStateOf<TicketThread?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { form.execute({ api.list() }) { items = it } }
    val thread = open
    if (thread != null) {
        TicketView(form, api, thread, back = { open = null }) { number ->
            form.execute({ api.thread(number) }) { open = it }
        }
        return
    }
    if (me.status == "suspended") Text(stringResource(R.string.support_appeal_lead))
    NewInquiry(form, me) { input ->
        form.execute({ api.create(input) }) {
            form.message = form.activity.getString(R.string.support_sent)
            reload++
        }
    }
    Text(stringResource(R.string.support_history))
    items.orEmpty().forEach { item ->
        TextButton(onClick = { form.execute({ api.thread(item.number) }) { open = it } }) {
            Text("#${item.number} ${categoryLabel(item.category)} ${statusLabel(item.status)}" + if (item.unread) " ●" else "")
        }
    }
}

@Composable
private fun NewInquiry(
    form: AccountEditor,
    me: Me,
    send: (InquiryInput) -> Unit,
) {
    val choices = SupportPolicy.categoriesFor(me.status)
    val from = form.activity.state.inquiry
    var category by remember { mutableStateOf(if (from != null && "bug" in choices) "bug" else choices.first()) }
    var body by remember { mutableStateOf(from?.let { form.activity.getString(R.string.support_from_app, it.first, it.second) }.orEmpty()) }
    var attach by remember { mutableStateOf(false) }
    Text(stringResource(R.string.support_new))
    Column {
        choices.forEach { key ->
            FilterChip(selected = category == key, onClick = { category = key }, label = { Text(categoryLabel(key)) })
        }
    }
    OutlinedTextField(
        body,
        { if (it.length <= SupportPolicy.MAX_BODY) body = it },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.support_body)) },
    )
    Row {
        Checkbox(attach, { attach = it })
        Text(stringResource(R.string.support_attach_device))
    }
    AccountSubmit(form, body.isNotBlank(), R.string.review_send) {
        send(SupportPolicy.input(category, from?.first.orEmpty(), body, attach, currentDeviceInfo()))
        body = ""
    }
}

@Composable
private fun TicketView(
    form: AccountEditor,
    api: SupportApi,
    thread: TicketThread,
    back: () -> Unit,
    reload: (Long) -> Unit,
) {
    var body by remember(thread.number) { mutableStateOf("") }
    TextButton(onClick = back) { Text(stringResource(R.string.support_back)) }
    Text("#${thread.number} ${categoryLabel(thread.category)} ${statusLabel(thread.status)}")
    thread.messages.forEach { message ->
        Column(Modifier.padding(vertical = 4.dp)) {
            val who = if (message.author == "user") R.string.support_you else R.string.support_staff
            Text(stringResource(who) + "  " + message.created_at.take(16))
            Text(message.body)
        }
    }
    if (thread.status != "closed") {
        OutlinedTextField(
            body,
            { if (it.length <= SupportPolicy.MAX_BODY) body = it },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.support_append)) },
        )
        AccountSubmit(form, body.isNotBlank(), R.string.review_send) {
            form.execute({ api.append(thread.number, body) }) {
                body = ""
                reload(thread.number)
            }
        }
    }
}

@Composable
private fun categoryLabel(key: String) =
    stringResource(
        when (key) {
            "bug" -> R.string.support_cat_bug
            "request" -> R.string.support_cat_request
            "payment" -> R.string.support_cat_payment
            "report" -> R.string.support_cat_report
            "account" -> R.string.support_cat_account
            "privacy_request" -> R.string.support_cat_privacy
            else -> R.string.support_cat_other
        },
    )

@Composable
private fun statusLabel(key: String) =
    stringResource(
        when (key) {
            "open" -> R.string.support_open
            "waiting" -> R.string.support_waiting
            "resolved" -> R.string.support_resolved
            else -> R.string.support_closed
        },
    )

@Composable
fun SuspendedBanner(activity: MainActivity) {
    if (activity.state.me?.status != "suspended") return
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.suspended_title))
        Text(stringResource(R.string.suspended_lead))
    }
}
