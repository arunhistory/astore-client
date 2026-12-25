package com.arunhistory.store

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.time.Instant

// 22 §12G：家族の管理。子が 6 桁（60 秒・1 回限り）を出し、親がその場で入れてつなぐ。

@Serializable
data class FamilyControls(
    val acquire_approval: Boolean = false,
    val block_age_warning: Boolean = false,
    val block_reviews: Boolean = false,
    val block_remote: Boolean = false,
    val monthly_limit_yen: Int? = null,
)

@Serializable
data class FamilyMember(
    val id: String,
    val display_name: String,
    val linked_at: String,
    val controls: FamilyControls? = null,
)

@Serializable
data class Family(val parents: List<FamilyMember> = emptyList(), val children: List<FamilyMember> = emptyList())

@Serializable
data class FamilyCode(val code: String, val expires_at: String)

@Serializable
data class FamilyRequest(
    val id: String,
    val child_id: String,
    val child_display_name: String,
    val app_slug: String,
    val app_name: String,
    val source: String = "",
    val created_at: String,
)

@Serializable
private data class FamilyRequests(val items: List<FamilyRequest> = emptyList())

@Serializable
private data class LinkBody(val code: String)

object FamilyPolicy {
    const val SECONDS = 60L

    // 残りの秒（0 で時間切れ）。端末の時計がずれても 60 を超えない。
    fun remaining(
        expiresAt: Instant,
        now: Instant,
    ): Long = (expiresAt.epochSecond - now.epochSecond).coerceIn(0, SECONDS)

    fun validCode(code: String) = code.matches(Regex("[0-9]{6}"))

    fun reason(code: String): Int =
        when (code) {
            "code_invalid" -> R.string.family_code_invalid
            "not_minor" -> R.string.family_not_minor
            "parent_not_adult" -> R.string.family_parent_not_adult
            "billing_mismatch" -> R.string.family_billing_mismatch
            "limit_reached" -> R.string.family_limit_reached
            else -> R.string.account_failed
        }
}

internal class FamilyApi(private val api: StoreApi, private val identity: String) {
    private fun call(
        path: String,
        method: String = "GET",
        body: String? = null,
    ) = api.call("/v1/me$path", method = method, body = body, retryTransient = false, expectedIdentity = identity)

    fun family(): Family = api.json.decodeFromString(call("/family"))

    fun code(): FamilyCode = api.json.decodeFromString(call("/family/code", "POST", "{}"))

    fun link(code: String) {
        require(FamilyPolicy.validCode(code))
        call("/family/link", "POST", api.json.encodeToString(LinkBody(code)))
    }

    fun controls(
        child: String,
        controls: FamilyControls,
    ) {
        call("/family/children/$child/controls", "PUT", api.json.encodeToString(controls))
    }

    fun unlink(child: String) {
        call("/family/children/$child", "DELETE")
    }

    fun requests(): List<FamilyRequest> = api.json.decodeFromString<FamilyRequests>(call("/family/requests")).items

    fun decide(
        id: String,
        approve: Boolean,
    ) {
        call("/family/requests/$id/" + if (approve) "approve" else "deny", "POST", "{}")
    }
}

private enum class FamilyStep { MENU, CHILD_CODE, PARENT_ENTRY }

@Composable
internal fun FamilyForm(
    form: AccountEditor,
    me: Me,
) {
    val api = remember { FamilyApi((form.activity.application as StoreApplication).api, form.api.identity) }
    var family by remember { mutableStateOf<Family?>(null) }
    var requests by remember { mutableStateOf(emptyList<FamilyRequest>()) }
    var step by remember { mutableStateOf(FamilyStep.MENU) }
    var code by remember { mutableStateOf<FamilyCode?>(null) }
    var failure by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        form.execute({ api.family() to api.requests() }) {
            family = it.first
            requests = it.second
        }
    }
    val back: (Int?) -> Unit = { reason ->
        failure = reason
        step = FamilyStep.MENU
        code = null
        reload++
    }
    when (step) {
        FamilyStep.CHILD_CODE -> code?.let { ChildCode(it) { back(R.string.family_timeout) } }
        FamilyStep.PARENT_ENTRY -> ParentEntry(form, api, timeout = { back(R.string.family_timeout) }, failed = { back(it) }) { back(null) }
        FamilyStep.MENU -> {
            failure?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            val current = family ?: return
            current.parents.forEach { Text(stringResource(R.string.family_parent, it.display_name)) }
            if (current.parents.isEmpty()) {
                TextButton(onClick = {
                    failure = null
                    form.execute({ api.code() }) {
                        code = it
                        step = FamilyStep.CHILD_CODE
                    }
                }) { Text(stringResource(R.string.family_join)) }
            }
            current.children.forEach { child -> ChildControls(form, api, child) { reload++ } }
            requests.forEach { request ->
                Text(stringResource(R.string.family_request, request.child_display_name, request.app_name))
                Row {
                    TextButton(onClick = { form.execute({ decide(api, request.id, true) }) { reload++ } }) {
                        Text(stringResource(R.string.family_approve))
                    }
                    TextButton(onClick = { form.execute({ decide(api, request.id, false) }) { reload++ } }) {
                        Text(stringResource(R.string.family_deny))
                    }
                }
            }
            TextButton(onClick = {
                failure = null
                step = FamilyStep.PARENT_ENTRY
            }) { Text(stringResource(R.string.family_link_child)) }
        }
    }
}

private fun decide(
    api: FamilyApi,
    id: String,
    approve: Boolean,
) = api.decide(id, approve)

// 秒を数え、0 になったら timeout を呼ぶ。
@Composable
private fun Countdown(
    expiresAt: Instant,
    timeout: () -> Unit,
): Long {
    var left by remember(expiresAt) { mutableLongStateOf(FamilyPolicy.remaining(expiresAt, Instant.now())) }
    LaunchedEffect(expiresAt) {
        while (true) {
            left = FamilyPolicy.remaining(expiresAt, Instant.now())
            if (left == 0L) {
                timeout()
                return@LaunchedEffect
            }
            delay(250)
        }
    }
    return left
}

@Composable
private fun ChildCode(
    code: FamilyCode,
    timeout: () -> Unit,
) {
    val left = Countdown(Instant.parse(code.expires_at), timeout)
    Text(stringResource(R.string.family_show_parent))
    Text(code.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displaySmall)
    Text(stringResource(R.string.family_seconds_left, left))
}

@Composable
private fun ParentEntry(
    form: AccountEditor,
    api: FamilyApi,
    timeout: () -> Unit,
    failed: (Int) -> Unit,
    linked: () -> Unit,
) {
    val started = remember { Instant.now().plusSeconds(FamilyPolicy.SECONDS) }
    val left = Countdown(started, timeout)
    var code by remember { mutableStateOf("") }
    Text(stringResource(R.string.family_enter_code))
    OutlinedTextField(code, { value -> code = value.filter(Char::isDigit).take(6) }, label = { Text(stringResource(R.string.family_code)) })
    Text(stringResource(R.string.family_seconds_left, left))
    AccountSubmit(form, FamilyPolicy.validCode(code) && left > 0, R.string.family_link_child) {
        form.linkFamily(api, code, failed, linked)
    }
}

private fun AccountEditor.linkFamily(
    api: FamilyApi,
    code: String,
    failed: (Int) -> Unit,
    linked: () -> Unit,
) {
    execute({ runCatching { api.link(code) }.exceptionOrNull() }) { error ->
        when (error) {
            null -> {
                message = activity.getString(R.string.family_linked)
                linked()
            }
            is ApiException -> failed(FamilyPolicy.reason(error.code))
            else -> failed(R.string.account_failed)
        }
    }
}

@Composable
private fun ChildControls(
    form: AccountEditor,
    api: FamilyApi,
    child: FamilyMember,
    changed: () -> Unit,
) {
    var controls by remember(child.id) { mutableStateOf(child.controls ?: FamilyControls()) }
    Text(stringResource(R.string.family_child, child.display_name), style = MaterialTheme.typography.titleSmall)
    val rows =
        listOf(
            R.string.family_acquire_approval to controls.acquire_approval,
            R.string.family_block_age to controls.block_age_warning,
            R.string.family_block_reviews to controls.block_reviews,
            R.string.family_block_remote to controls.block_remote,
        )
    rows.forEachIndexed { index, (label, on) ->
        Row {
            Text(stringResource(label))
            Switch(on, enabled = !form.busy, onCheckedChange = { value ->
                val next =
                    when (index) {
                        0 -> controls.copy(acquire_approval = value)
                        1 -> controls.copy(block_age_warning = value)
                        2 -> controls.copy(block_reviews = value)
                        else -> controls.copy(block_remote = value)
                    }
                form.execute({ api.controls(child.id, next) }) { controls = next }
            })
        }
    }
    TextButton(onClick = { form.execute({ api.unlink(child.id) }) { changed() } }) { Text(stringResource(R.string.family_unlink)) }
}
