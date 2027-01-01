package com.arunhistory.penace.godot

import com.arunhistory.penace.sdk.Connection
import com.arunhistory.penace.sdk.PenaceResult
import com.arunhistory.penace.sdk.PenaceServices
import com.arunhistory.penace.sdk.PenaceSupport
import com.arunhistory.penace.sdk.Scope
import com.arunhistory.penace.sdk.SpendResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.godotengine.godot.Godot
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.SignalInfo
import org.godotengine.godot.plugin.UsedByGodot

/** GDScript の PenaceServicesClient から呼ばれる。結果はシグナル penace_result(id, code, json, has_resolution)。 */
class PenaceServicesPlugin(godot: Godot) : GodotPlugin(godot) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()
    private var connection: Connection? = null
    private val resolutions = HashMap<String, android.app.PendingIntent>()

    override fun getPluginName() = "PenaceServices"

    override fun getPluginSignals() =
        setOf(SignalInfo("penace_result", String::class.java, Integer::class.java, String::class.java, java.lang.Boolean::class.java))

    private suspend fun connect(): PenaceResult<Connection> =
        lock.withLock {
            connection?.let { return@withLock PenaceResult.Ok(it) }
            val activity = activity ?: return@withLock PenaceResult.StoreMissing
            PenaceServices.connect(activity).also { if (it is PenaceResult.Ok) connection = it.value }
        }

    private fun emit(
        id: String,
        result: PenaceResult<Any?>,
        ok: (Any?) -> String,
    ) {
        val (code, json, resolution) =
            when (result) {
                is PenaceResult.Ok -> Triple(0, ok(result.value), null)
                is PenaceResult.NotSignedIn -> Triple(1, "{}", result.resolution)
                PenaceResult.NotPenaceApp -> Triple(2, "{}", null)
                PenaceResult.Offline -> Triple(3, "{}", null)
                PenaceResult.StoreMissing -> Triple(100, "{}", null)
                is PenaceResult.NotEntitled -> Triple(4, "{}", result.resolution)
                PenaceResult.Disabled -> Triple(5, "{}", null)
                is PenaceResult.RateLimited -> Triple(6, buildJsonObject { put("retry_after_sec", result.retryAfterSec) }.toString(), null)
                PenaceResult.NotFound -> Triple(10, "{}", null)
                PenaceResult.OutOfRange -> Triple(11, "{}", null)
                PenaceResult.StoreTooOld -> Triple(101, "{}", null)
                PenaceResult.Unsupported -> Triple(102, "{}", null)
                is PenaceResult.Failed -> Triple(7, buildJsonObject { put("reason", result.reason) }.toString(), null)
            }
        resolution?.let { resolutions[id] = it }
        emitSignal("penace_result", id, code, json, resolution != null)
    }

    private fun items(
        list: Any?,
        one: (Any?) -> JsonObject,
    ) = buildJsonObject { put("items", kotlinx.serialization.json.JsonArray((list as List<*>).map(one))) }.toString()

    private fun raw(value: Any?) = (value as? JsonObject)?.toString() ?: "{}"

    @UsedByGodot
    fun request(
        id: String,
        path: String,
        body: String,
    ) {
        scope.launch {
            val input = runCatching { Json.decodeFromString<JsonObject>(body.ifEmpty { "{}" }) }.getOrDefault(JsonObject(emptyMap()))
            val text = { key: String -> input[key]?.jsonPrimitive?.content.orEmpty() }
            val conn =
                when (val c = connect()) {
                    is PenaceResult.Ok -> c.value
                    else -> return@launch emit(id, c) { "{}" }
                }
            val bare = path.substringBefore('?')
            val query = path.substringAfter('?', "").split('&').associate { it.substringBefore('=') to android.net.Uri.decode(it.substringAfter('=', "")) }
            when {
                bare == "/services/v1/license" ->
                    emit(id, conn.license()) {
                        val l = it as com.arunhistory.penace.sdk.License
                        buildJsonObject {
                            put("lic", l.lic)
                            put("expires_at", l.expiresAt.epochSecond)
                            put("from_cache", l.fromCache)
                            put("sub", l.sub)
                        }.toString()
                    }
                bare == "/services/v1/account-token" ->
                    emit(id, conn.accountToken(if (text("scope") == "profile") Scope.PROFILE else Scope.ID)) {
                        val t = it as com.arunhistory.penace.sdk.AccountToken
                        buildJsonObject {
                            put("token", t.jws)
                            put("sub", t.sub)
                            put("expires_at", t.expiresAt.epochSecond)
                        }.toString()
                    }
                bare == "/services/v1/check-update" ->
                    emit(id, conn.checkUpdate()) {
                        val u = it as com.arunhistory.penace.sdk.UpdateInfo
                        buildJsonObject {
                            put("installed_version_code", u.installedVersionCode)
                            put("latest_version_code", u.latestVersionCode)
                            put("update_available", u.updateAvailable)
                            put("update_required", u.updateRequired)
                        }.toString()
                    }
                bare == "/services/v1/achievements" -> emit(id, conn.achievements(), ::raw)
                bare.endsWith("/unlock") -> emit(id, conn.unlockAchievement(bare.split('/')[4]), ::raw)
                bare.endsWith("/scores") ->
                    emit(id, conn.submitScore(bare.split('/')[4], input["score"]?.jsonPrimitive?.long ?: 0), ::raw)
                bare.startsWith("/services/v1/leaderboards/") ->
                    emit(id, conn.leaderboard(bare.split('/')[4], query["scope"] == "around_me"), ::raw)
                bare == "/services/v1/iap/products" ->
                    emit(id, conn.products(query["skus"].orEmpty().split(',').filter(String::isNotEmpty))) { list ->
                        Json.encodeToString(
                            kotlinx.serialization.json.JsonObject.serializer(),
                            buildJsonObject {
                                put(
                                    "items",
                                    kotlinx.serialization.json.JsonArray(
                                        (list as List<*>).map { p ->
                                            val x = p as com.arunhistory.penace.sdk.Product
                                            buildJsonObject {
                                                put("sku", x.sku)
                                                put("kind", x.kind)
                                                put("name", x.name)
                                                put("description", x.description)
                                                put("price_jpy", x.priceJpy)
                                                put("owned", x.owned)
                                            }
                                        },
                                    ),
                                )
                            },
                        )
                    }
                bare == "/services/v1/iap/owned" ->
                    emit(id, conn.owned()) { list ->
                        buildJsonObject {
                            put(
                                "items",
                                kotlinx.serialization.json.JsonArray(
                                    (list as List<*>).map { r ->
                                        val x = r as com.arunhistory.penace.sdk.Receipt
                                        buildJsonObject {
                                            put("sku", x.sku)
                                            put("receipt", x.jws)
                                        }
                                    },
                                ),
                            )
                        }.toString()
                    }
                bare == "/services/v1/iap/wallet" ->
                    emit(id, conn.balance(query["currency"].orEmpty())) { buildJsonObject { put("balance", it as Long) }.toString() }
                bare == "/services/v1/iap/spend" ->
                    emit(id, conn.spend(text("currency"), input["amount"]?.jsonPrimitive?.long ?: 0, text("request_id"))) {
                        when (val s = it as SpendResult) {
                            SpendResult.Insufficient -> """{"status":"insufficient"}"""
                            is SpendResult.Spent ->
                                buildJsonObject {
                                    put("status", "spent")
                                    put("balance", s.balance)
                                    put("receipt", s.jws)
                                }.toString()
                        }
                    }
                bare == "/services/v1/iap/purchase" -> {
                    val activity = activity ?: return@launch emit(id, PenaceResult.StoreMissing) { "{}" }
                    emit(id, conn.purchase(activity, text("sku"))) {
                        val p = it as com.arunhistory.penace.sdk.PurchaseResult
                        buildJsonObject {
                            put("status", p.status.name.lowercase())
                            p.receipt?.let { r -> put("receipt", r.jws) }
                        }.toString()
                    }
                }
                bare == "/services/v1/subscriptions/plans" ->
                    emit(id, conn.plans()) { list ->
                        items(list) { p ->
                            val x = p as com.arunhistory.penace.sdk.Plan
                            buildJsonObject {
                                put("sku", x.sku)
                                put("name", x.name)
                                put("description", x.description)
                                put("price_jpy", x.priceJpy)
                                put("period", x.period)
                                put("trial_days", x.trialDays)
                                put("features", kotlinx.serialization.json.JsonArray(x.features.map { f -> kotlinx.serialization.json.JsonPrimitive(f) }))
                                put("owned", x.owned)
                            }
                        }
                    }
                bare == "/services/v1/subscriptions" ->
                    emit(id, conn.subscriptions()) { list ->
                        items(list) { s ->
                            val x = s as com.arunhistory.penace.sdk.Subscribed
                            buildJsonObject {
                                put("feature", x.feature)
                                put("sku", x.sku)
                                put("expires_at", x.expiresAt.epochSecond)
                                put("from_cache", x.fromCache)
                            }
                        }
                    }
                bare == "/services/v1/subscriptions/subscribe" -> {
                    val activity = activity ?: return@launch emit(id, PenaceResult.StoreMissing) { "{}" }
                    emit(id, conn.subscribe(activity, text("sku"))) {
                        buildJsonObject { put("status", (it as com.arunhistory.penace.sdk.PurchaseStatus).name.lowercase()) }.toString()
                    }
                }
                else -> emit(id, PenaceResult.Failed("unknown_call")) { "{}" }
            }
        }
    }

    @UsedByGodot
    fun reportCrash(json: String) {
        scope.launch {
            val conn = (connect() as? PenaceResult.Ok)?.value ?: return@launch
            // 送る中身は GDScript が作る（godot.log の ERROR 行）。
            com.arunhistory.penace.sdk.PenaceCrash.sendRaw(conn, json)
        }
    }

    @UsedByGodot
    fun openResolution(id: String) {
        val intent = resolutions.remove(id) ?: return
        val activity = activity ?: return
        runCatching { activity.startIntentSender(intent.intentSender, null, 0, 0, 0) }
    }

    @UsedByGodot
    fun openInquiry(
        slug: String,
        version: String,
    ) {
        val activity = activity ?: return
        runCatching { PenaceSupport.openInquiry(activity, slug, version) }
    }
}
