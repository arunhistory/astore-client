package com.arunhistory.store.admin

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.WindowManager
import android.webkit.CookieManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.Executors

// 15 §4：管理アプリの「署名」（ネイティブ。WebView の上に重ね、戻るで WebView に戻る）。
class SignoffActivity : Activity() {
    private val policy = AdminPolicy(BuildConfig.ADMIN_HOST, BuildConfig.STORE_HOST)
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var api: DeviceApi
    private lateinit var keys: SignoffKeys
    private lateinit var body: LinearLayout
    private var registered: JSONObject? = null
    private var latestSeq = 0L

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val pad = (16 * resources.displayMetrics.density).toInt()
        body.setPadding(pad, pad, pad, pad)
        setContentView(ScrollView(this).apply { addView(body) })
        api = DeviceApi(applicationContext, policy, DeviceKeys(applicationContext))
        keys = SignoffKeys(applicationContext)
        refresh()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun session(): Pair<String, String>? {
        val raw = CookieManager.getInstance().getCookie(policy.origin) ?: return null
        val map = raw.split(';').map { it.trim() }.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        val sid = map["__Host-astore_admin_sid"] ?: return null
        val csrf = map["__Host-astore_admin_csrf"] ?: return null
        return "__Host-astore_admin_sid=$sid; __Host-astore_admin_csrf=$csrf" to csrf
    }

    /** 管理 API を呼ぶ。401・403 は案内して WebView に戻る。 */
    private fun call(
        method: String,
        path: String,
        input: JSONObject?,
        done: (Int, JSONObject) -> Unit,
    ) {
        val pair = session()
        if (pair == null) return leave(getString(R.string.signoff_login_first))
        worker.execute {
            val result = runCatching { api.admin(method, path, input, pair.first, pair.second) }
            handler.post {
                if (isDestroyed) return@post
                val (status, json) = result.getOrElse { return@post toast(getString(R.string.signoff_network)) }
                when {
                    status == 401 -> leave(getString(R.string.signoff_login_first))
                    // 大事な操作は「直前の二段階認証」が要る。WebView に戻さず、この画面で6桁を聞いてやり直す。
                    status == 403 && json.optJSONObject("error")?.optString("code") == "totp_required" ->
                        askTotp { call(method, path, input, done) }
                    else -> done(status, json)
                }
            }
        }
    }

    /** 二段階認証を入れ直す（POST /admin/v1/totp/confirm）。通ったら retry を呼ぶ。 */
    private fun askTotp(
        wrong: Boolean = false,
        retry: () -> Unit,
    ) {
        val field =
            EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                hint = getString(R.string.signoff_totp_hint)
                filters = arrayOf(InputFilter.LengthFilter(8))
            }
        AlertDialog.Builder(this)
            .setTitle(R.string.signoff_totp_title)
            .setMessage(if (wrong) R.string.signoff_totp_wrong else R.string.signoff_totp_message)
            .setView(field)
            .setNegativeButton(R.string.signoff_back) { _, _ -> leave(getString(R.string.signoff_totp)) }
            .setPositiveButton(R.string.signoff_totp_ok) { _, _ ->
                val code = field.text.toString().trim()
                val pair = session() ?: return@setPositiveButton leave(getString(R.string.signoff_login_first))
                worker.execute {
                    val result = runCatching { api.admin("POST", "/admin/v1/totp/confirm", JSONObject().put("code", code), pair.first, pair.second) }
                    handler.post {
                        if (isDestroyed) return@post
                        val (status, json) = result.getOrElse { return@post toast(getString(R.string.signoff_network)) }
                        when {
                            status == 200 || status == 204 -> retry()
                            // 401 でも「コードが違う」（invalid_totp）はログインし直しではない。もう一度聞く。
                            status == 401 && errorCode(json) == "unauthenticated" -> leave(getString(R.string.signoff_login_first))
                            else -> askTotp(true, retry)
                        }
                    }
                }
            }
            .setCancelable(false)
            .show()
    }

    private fun leave(message: String) {
        toast(message)
        finish()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun errorCode(json: JSONObject) = json.optJSONObject("error")?.optString("code").orEmpty()

    private fun clear() = body.removeAllViews()

    private fun text(value: String, size: Float = 15f) =
        body.addView(TextView(this).apply {
            text = value
            textSize = size
            setTextIsSelectable(true)
        })

    private fun button(label: String, enabled: Boolean = true, action: () -> Unit) =
        body.addView(Button(this).apply {
            text = label
            isEnabled = enabled
            setOnClickListener { action() }
        })

    private fun refresh() {
        clear()
        text(getString(R.string.signoff_title), 22f)
        text(getString(R.string.signoff_loading))
        call("GET", "/admin/v1/signoff-keys", null) { status, json ->
            if (status != 200) return@call toast(getString(R.string.signoff_failed, status))
            latestSeq = json.optLong("latest_seq")
            val list = json.optJSONArray("keys") ?: JSONArray()
            val mine = if (keys.exists()) keys.keyId() else null
            registered = (0 until list.length()).map { list.getJSONObject(it) }.firstOrNull { it.optString("key_id") == mine }
            home(list)
        }
    }

    private fun home(all: JSONArray) {
        clear()
        text(getString(R.string.signoff_title), 22f)
        text(getString(R.string.signoff_key_section), 18f)
        val mine = registered
        when {
            !keys.exists() -> {
                text(getString(R.string.signoff_no_key))
                button(getString(R.string.signoff_create)) { askLabel() }
            }
            mine == null -> {
                text(getString(R.string.signoff_not_registered, SignoffStatement.spaced(keys.keyId())))
                button(getString(R.string.signoff_register_again)) { register(android.os.Build.MODEL.take(40), keys.chain()) }
            }
            else -> {
                text(getString(R.string.signoff_key_id, SignoffStatement.spaced(mine.optString("key_id"))))
                text(getString(R.string.signoff_label, mine.optString("label")))
                text(if (keys.strongBox()) "StrongBox" else "TEE")
                text(getString(R.string.signoff_created, mine.optString("created_at").take(10)))
                text(getString(if (mine.optBoolean("in_latest_keyset")) R.string.signoff_in_keyset else R.string.signoff_not_in_keyset))
                button(getString(R.string.signoff_copy)) {
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("key_id", mine.optString("key_id")))
                    toast(getString(R.string.signoff_copied))
                }
                button(getString(R.string.signoff_recreate)) { confirmRecreate() }
            }
        }
        if (mine != null) {
            text(getString(R.string.signoff_pending_section), 18f)
            button(getString(R.string.signoff_open_pending)) { pending() }
            text(getString(R.string.signoff_keyset_section), 18f)
            button(getString(R.string.signoff_open_keyset)) { keyset(all) }
        }
    }

    private fun askLabel() {
        val input =
            EditText(this).apply {
                setText(android.os.Build.MODEL.take(40))
                filters = arrayOf(InputFilter.LengthFilter(40))
                isSingleLine = true
            }
        AlertDialog.Builder(this)
            .setTitle(R.string.signoff_label_title)
            .setView(input)
            .setPositiveButton(R.string.signoff_create) { _, _ ->
                val label = input.text.toString().trim()
                if (label.isEmpty()) toast(getString(R.string.signoff_label_empty)) else createKey(label)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmRecreate() {
        AlertDialog.Builder(this)
            .setMessage(R.string.signoff_recreate_1)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                AlertDialog.Builder(this)
                    .setMessage(R.string.signoff_recreate_2)
                    .setPositiveButton(R.string.signoff_recreate) { _, _ -> askLabel() }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // challenge を取る → 鍵を作る（attestation つき）→ 登録。
    private fun createKey(label: String) {
        call("POST", "/admin/v1/signoff-keys/challenge", JSONObject(), ) { status, json ->
            if (status != 200) return@call toast(getString(R.string.signoff_failed, status))
            val challenge = Base64.getUrlDecoder().decode(json.getString("challenge"))
            worker.execute {
                val made = runCatching { keys.create(challenge) }
                handler.post {
                    if (made.isFailure) return@post toast(getString(R.string.signoff_key_failed))
                    register(label, keys.chain(), json.getString("challenge"))
                }
            }
        }
    }

    private fun register(
        label: String,
        chain: List<ByteArray>,
        challenge: String? = null,
    ) {
        val send = { value: String ->
            val input =
                JSONObject()
                    .put("spki", SignoffStatement.b64(keys.spki()))
                    .put("label", label)
                    .put("challenge", value)
                    .put("attestation", JSONArray(chain.map { SignoffStatement.b64(it) }))
            call("POST", "/admin/v1/signoff-keys", input) { status, json ->
                when (status) {
                    201 -> {
                        toast(getString(R.string.signoff_registered, SignoffStatement.spaced(json.optString("key_id"))))
                        refresh()
                    }
                    409 -> refresh()
                    else -> toast(getString(R.string.signoff_failed_code, errorCode(json)))
                }
            }
        }
        if (challenge != null) {
            send(challenge)
        } else {
            call("POST", "/admin/v1/signoff-keys/challenge", JSONObject()) { status, json ->
                if (status == 200) send(json.getString("challenge")) else toast(getString(R.string.signoff_failed, status))
            }
        }
    }

    private fun pending() {
        clear()
        text(getString(R.string.signoff_pending_section), 20f)
        call("GET", "/admin/v1/signoffs/pending", null) { status, json ->
            if (status != 200) return@call toast(getString(R.string.signoff_failed, status))
            val items = json.optJSONArray("items") ?: JSONArray()
            if (items.length() == 0) text(getString(R.string.signoff_none))
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                button("${item.optString("app_name")}  ${item.optString("platform")}  ${item.optString("version_name")}（${item.optString("state")}）") {
                    detail(item)
                }
            }
            button(getString(R.string.signoff_back)) { refresh() }
        }
    }

    private fun detail(item: JSONObject) {
        val release = item.getString("release_id")
        val keyId = keys.keyId()
        call("GET", "/admin/v1/signoffs/statement?release_id=$release&key_id=$keyId", null) { status, json ->
            clear()
            text("${item.optString("app_name")} ${item.optString("version_name")}", 20f)
            if (status != 200) {
                text(getString(R.string.signoff_cannot, errorCode(json)))
                button(getString(R.string.signoff_back)) { pending() }
                return@call
            }
            val raw = json.getString("statement")
            val parsed =
                try {
                    SignoffStatement.parse(raw)
                } catch (e: StatementError) {
                    text(getString(R.string.signoff_cannot, e.code))
                    button(getString(R.string.signoff_back)) { pending() }
                    return@call
                }
            if (parsed.keyId != keyId) {
                text(getString(R.string.signoff_cannot, "key_mismatch"))
                return@call
            }
            text(getString(R.string.signoff_row_app, parsed.app))
            text(getString(R.string.signoff_row_os, parsed.platform))
            text(getString(R.string.signoff_row_package, parsed.pkg ?: "-"))
            text(getString(R.string.signoff_row_version, parsed.versionName, parsed.versionCode))
            parsed.files.forEach { f ->
                text(
                    getString(
                        R.string.signoff_row_file,
                        f.arch,
                        SignoffStatement.megabytes(f.size),
                        f.sha256.take(16),
                        f.signer?.take(16) ?: "-",
                    ),
                )
            }
            button(getString(R.string.signoff_sign)) {
                keys.sign(
                    this,
                    getString(R.string.signoff_prompt_title),
                    getString(R.string.signoff_prompt_desc, item.optString("app_name"), parsed.versionName),
                    raw.toByteArray(Charsets.UTF_8),
                ) { signature ->
                    if (signature == null) return@sign
                    val input = JSONObject().put("release_id", release).put("statement", raw).put("signature", SignoffStatement.b64(signature))
                    call("POST", "/admin/v1/signoffs", input) { s, j ->
                        when {
                            s == 201 -> {
                                toast(getString(R.string.signoff_signed))
                                pending()
                            }
                            s == 409 && errorCode(j) == "stale_statement" -> detail(item)
                            else -> toast(getString(R.string.signoff_failed_code, errorCode(j)))
                        }
                    }
                }
            }
            button(getString(R.string.signoff_back)) { pending() }
        }
    }

    private fun keyset(all: JSONArray) {
        clear()
        text(getString(R.string.signoff_keyset_section), 20f)
        val mine = keys.keyId()
        val rows = (0 until all.length()).map { all.getJSONObject(it) }
        val current = rows.filter { it.optBoolean("in_latest_keyset") }.map { it.optString("key_id") }.toSet()
        val chosen = current.toMutableSet()
        val send = Button(this).apply { text = getString(R.string.signoff_keyset_send) }
        val update = { send.isEnabled = SignoffStatement.canUpdateKeyset(chosen, mine, current) }
        rows.forEach { row ->
            val id = row.optString("key_id")
            body.addView(CheckBox(this).apply {
                text = "${SignoffStatement.spaced(id)}  ${row.optString("label")}"
                isChecked = id in current
                isEnabled = id != mine
                setOnCheckedChangeListener { _, on ->
                    if (on) chosen.add(id) else chosen.remove(id)
                    update()
                }
            })
        }
        update()
        send.setOnClickListener {
            val spki = rows.associate { it.optString("key_id") to it.optString("spki") }
            val chosenKeys = chosen.associateWith { spki[it].orEmpty() }
            if (chosenKeys.values.any { it.isEmpty() }) {
                toast(getString(R.string.signoff_failed_code, "no_spki"))
            } else {
                val statement = SignoffStatement.keyset(latestSeq + 1, chosenKeys, System.currentTimeMillis() / 1000, mine)
                text(statement)
                keys.sign(this, getString(R.string.signoff_prompt_title), getString(R.string.signoff_keyset_section), statement.toByteArray(Charsets.UTF_8)) { signature ->
                    if (signature == null) return@sign
                    val input = JSONObject().put("statement", statement).put("signature", SignoffStatement.b64(signature))
                    call("POST", "/admin/v1/signoff-keysets", input) { s, j ->
                        if (s == 201) {
                            toast(getString(R.string.signoff_keyset_done, j.optLong("seq")))
                            refresh()
                        } else {
                            toast(getString(R.string.signoff_failed_code, errorCode(j)))
                        }
                    }
                }
            }
        }
        body.addView(send)
        button(getString(R.string.signoff_back)) { refresh() }
    }
}
