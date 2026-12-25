package com.arunhistory.store

import android.app.Activity
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

// 22 §5A：パスキー。options の public_key をそのまま Credential Manager に渡し、結果もそのまま送る。

/** Credential Manager の口。試験では偽物に差し替える。取り消しは null。 */
interface PasskeyBridge {
    suspend fun create(requestJson: String): String?

    suspend fun get(requestJson: String): String?
}

class AndroidPasskeyBridge(private val activity: Activity) : PasskeyBridge {
    private val manager = CredentialManager.create(activity)

    override suspend fun create(requestJson: String): String? =
        try {
            val result = manager.createCredential(activity, CreatePublicKeyCredentialRequest(requestJson))
            (result as? CreatePublicKeyCredentialResponse)?.registrationResponseJson
        } catch (_: CreateCredentialCancellationException) {
            null
        }

    override suspend fun get(requestJson: String): String? =
        try {
            val request = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(requestJson)))
            (manager.getCredential(activity, request).credential as? PublicKeyCredential)?.authenticationResponseJson
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (_: NoCredentialException) {
            null
        }
}

@Serializable
data class PasskeyItem(val id: String, val name: String, val created_at: String, val last_used_at: String? = null)

@Serializable
internal data class PasskeyList(val items: List<PasskeyItem> = emptyList())

/** サーバーとの受け渡し。post(path, body, authenticated) は StoreApi.call を包んだもの。 */
class PasskeyClient(
    private val bridge: PasskeyBridge,
    private val post: suspend (String, String, Boolean) -> String,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private fun options(raw: String): Pair<String, String> {
        val body = json.decodeFromString<JsonObject>(raw)
        val id = json.decodeFromString<String>(body.getValue("challenge_id").toString())
        require(id.length == 36)
        return id to body.getValue("public_key").toString()
    }

    private fun finishBody(
        id: String,
        result: String,
        extra: Map<String, String>,
    ): String =
        buildJsonObject {
            put("challenge_id", id)
            put("credential", json.decodeFromString<JsonElement>(result).jsonObject)
            extra.forEach { (k, v) -> put(k, v) }
        }.toString()

    /** ストアアプリのログイン。新しい端末のコードと二段階認証は省かれる。取り消しは null。 */
    suspend fun login(device: Map<String, String>): String? {
        val (id, request) = options(post("/v1/app/auth/passkey/start", "{}", false))
        val result = bridge.get(request) ?: return null
        return post("/v1/app/auth/passkey/finish", finishBody(id, result, device), false)
    }

    /** 登録（ログイン中・本人の確認のあと）。名前は 1〜40 文字。取り消しは false。 */
    suspend fun register(name: String): Boolean {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.codePointCount(0, trimmed.length) <= 40)
        val (id, request) = options(post("/v1/me/passkeys/register/start", "{}", true))
        val result = bridge.create(request) ?: return false
        post("/v1/me/passkeys/register/finish", finishBody(id, result, mapOf("name" to trimmed)), true)
        return true
    }
}

internal fun StoreApi.passkeyClient(
    bridge: PasskeyBridge,
    identity: String?,
): PasskeyClient {
    val send: suspend (String, String, Boolean) -> String = { path, body, authenticated ->
        withContext(Dispatchers.IO) {
            call(
                path,
                body = body,
                authenticated = authenticated,
                allowAnySuccess = !authenticated,
                retryTransient = false,
                expectedIdentity = if (authenticated) identity else null,
            )
        }
    }
    return PasskeyClient(bridge, send, json)
}

@Composable
internal fun PasskeyForm(
    form: AccountEditor,
    me: Me,
) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<PasskeyItem>?>(null) }
    var name by remember { mutableStateOf(android.os.Build.MODEL.take(40)) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { form.execute({ passkeys() }) { items = it } }
    Text(stringResource(R.string.passkey_lead))
    items.orEmpty().forEach { item ->
        Row {
            Text(item.name + "  " + item.created_at.take(10))
            TextButton(onClick = { form.execute({ removePasskey(item.id) }) { reload++ } }) {
                Text(stringResource(R.string.passkey_remove))
            }
        }
    }
    OutlinedTextField(name, { if (it.length <= 40) name = it }, label = { Text(stringResource(R.string.passkey_name)) })
    AccountSubmit(form, name.isNotBlank() && !form.busy, R.string.passkey_add) {
        val api = (form.activity.application as StoreApplication).api
        val client = api.passkeyClient(AndroidPasskeyBridge(form.activity), form.api.identity)
        scope.launch {
            val added = runCatching { client.register(name) }
            added.onSuccess { ok ->
                form.message = form.activity.getString(if (ok) R.string.passkey_added else R.string.passkey_cancelled)
                reload++
            }.onFailure { e -> form.message = (e as? ApiException)?.message ?: form.activity.getString(R.string.account_failed) }
        }
    }
}
