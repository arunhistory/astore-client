package com.arunhistory.penace.sdk

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import com.arunhistory.store.services.IPenaceCallback
import com.arunhistory.store.services.IPenaceServices
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant

// 15 §8.1・20 §9・24 §6.2：PenACE のサービス（ストアアプリ経由）。

sealed interface PenaceResult<out T> {
    data class Ok<T>(val value: T) : PenaceResult<T>

    data class NotSignedIn(val resolution: PendingIntent?) : PenaceResult<Nothing>

    data class NotEntitled(val resolution: PendingIntent?) : PenaceResult<Nothing>

    data object StoreMissing : PenaceResult<Nothing>

    data object StoreTooOld : PenaceResult<Nothing>

    data object NotPenaceApp : PenaceResult<Nothing>

    data object Offline : PenaceResult<Nothing>

    data object Disabled : PenaceResult<Nothing>

    data class RateLimited(val retryAfterSec: Int) : PenaceResult<Nothing>

    data class Failed(val reason: String) : PenaceResult<Nothing>

    data object NotFound : PenaceResult<Nothing>

    data object OutOfRange : PenaceResult<Nothing>

    data object Unsupported : PenaceResult<Nothing>
}

enum class Scope(val wire: String) { ID("id"), PROFILE("profile") }

data class AccountToken(val jws: String, val expiresAt: Instant, val sub: String)

data class License(val lic: String, val expiresAt: Instant, val sub: String, val fromCache: Boolean)

data class UpdateInfo(val installedVersionCode: Long, val latestVersionCode: Long?, val updateAvailable: Boolean, val updateRequired: Boolean)

data class Product(val sku: String, val kind: String, val name: String, val description: String, val priceJpy: Long, val owned: Boolean)

data class Receipt(val sku: String, val jws: String)

enum class PurchaseStatus { PAID, PENDING, CANCELED, FAILED }

data class PurchaseResult(val status: PurchaseStatus, val receipt: Receipt? = null)

sealed interface SpendResult {
    data class Spent(val balance: Long, val jws: String) : SpendResult

    data object Insufficient : SpendResult
}

/** ストアの code → 結果（15 §8.1 の 8 種＋20 §9.2 の 10・11）。 */
internal object Codes {
    fun <T> map(
        code: Int,
        json: String,
        resolution: PendingIntent?,
        ok: (JsonObject) -> T,
    ): PenaceResult<T> {
        val body = runCatching { Json.decodeFromString<JsonObject>(json) }.getOrDefault(JsonObject(emptyMap()))
        return when (code) {
            0 -> runCatching { PenaceResult.Ok(ok(body)) }.getOrElse { PenaceResult.Failed("bad_response") }
            1 -> PenaceResult.NotSignedIn(resolution)
            2 -> PenaceResult.NotPenaceApp
            3 -> PenaceResult.Offline
            4 -> PenaceResult.NotEntitled(resolution)
            5 -> PenaceResult.Disabled
            6 -> PenaceResult.RateLimited(body["retry_after_sec"]?.jsonPrimitive?.int ?: 60)
            10 -> PenaceResult.NotFound
            11 -> PenaceResult.OutOfRange
            else -> PenaceResult.Failed(body["reason"]?.jsonPrimitive?.content ?: "failed")
        }
    }
}

/** 端末に覚える物（鍵・ライセンス）の置き場。試験では偽物にする。 */
interface PenaceStorage {
    fun get(key: String): String?

    fun put(
        key: String,
        value: String,
    )
}

internal class PrefsStorage(context: Context) : PenaceStorage {
    private val prefs = context.getSharedPreferences("penace_sdk", Context.MODE_PRIVATE)

    override fun get(key: String) = prefs.getString(key, null)

    override fun put(
        key: String,
        value: String,
    ) = prefs.edit().putString(key, value).apply()
}

/** ストアへの 1 回の呼び出し（callback を待つ）。 */
internal typealias StoreCall = suspend (IPenaceCallback) -> Unit

internal data class Answer(val code: Int, val json: String, val resolution: PendingIntent?)

/** ライセンスと鍵の扱い（15 §8.1）。ストアへの呼び出しは差し替えられる。 */
internal class LicenseKeeper(
    private val storage: PenaceStorage,
    private val pkg: String,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    private val fetchKeys: suspend () -> Answer,
    private val fetchLicense: suspend () -> Answer,
) {
    suspend fun keys(): Map<String, String>? {
        val saved = storage.get("keys")
        val at = storage.get("keys_at")?.toLongOrNull() ?: 0
        if (saved != null && now() - at < 86_400) return PenaceTokens.keys(saved)
        val answer = fetchKeys()
        if (answer.code == 0) {
            storage.put("keys", answer.json)
            storage.put("keys_at", now().toString())
            return PenaceTokens.keys(answer.json)
        }
        return saved?.let(PenaceTokens::keys)
    }

    private fun fromToken(
        jws: String,
        keys: Map<String, String>,
        cached: Boolean,
    ): License {
        val checked = PenaceTokens.verify(jws, keys, "license", pkg, now())
        return License(checked.text("lic"), Instant.ofEpochSecond(checked.number("exp")), checked.text("sub"), cached)
    }

    suspend fun license(): PenaceResult<License> {
        val keys = keys() ?: return PenaceResult.Offline
        val answer = fetchLicense()
        if (answer.code == 3) {
            val saved = storage.get("license") ?: return PenaceResult.Offline
            return try {
                PenaceResult.Ok(fromToken(saved, keys, true))
            } catch (_: PenaceTokens.Rejected) {
                PenaceResult.Offline
            }
        }
        return Codes.map(answer.code, answer.json, answer.resolution) { it }.let { result ->
            if (result !is PenaceResult.Ok) return@let result as PenaceResult<License>
            val jws = result.value["token"]?.jsonPrimitive?.content ?: return PenaceResult.Failed("bad_token")
            try {
                val license = fromToken(jws, keys, false)
                storage.put("license", jws)
                PenaceResult.Ok(license)
            } catch (e: PenaceTokens.Rejected) {
                PenaceResult.Failed(e.reason)
            }
        }
    }
}

object PenaceServices {
    const val STORE_PACKAGE = "com.arunhistory.store"
    const val BIND_ACTION = "com.arunhistory.store.services.BIND"

    /** ストアに繋ぐ。無い → StoreMissing、apiVersion < 1 → StoreTooOld。5 秒で繋がらなければ StoreMissing。 */
    suspend fun connect(context: Context): PenaceResult<Connection> {
        if (Build.VERSION.SDK_INT < 26) return PenaceResult.Unsupported
        val ready = CompletableDeferred<IBinder?>()
        val conn =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName?,
                    service: IBinder?,
                ) {
                    ready.complete(service)
                }

                override fun onServiceDisconnected(name: ComponentName?) = Unit

                override fun onNullBinding(name: ComponentName?) {
                    ready.complete(null)
                }
            }
        val intent = Intent(BIND_ACTION).setPackage(STORE_PACKAGE)
        val bound = runCatching { context.bindService(intent, conn, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        if (!bound) return PenaceResult.StoreMissing
        val binder = withTimeoutOrNull(5_000) { ready.await() }
        if (binder == null) {
            runCatching { context.unbindService(conn) }
            return PenaceResult.StoreMissing
        }
        val service = IPenaceServices.Stub.asInterface(binder)
        val version = runCatching { service.apiVersion() }.getOrDefault(0)
        return versionCheck(version, 1) {
            PenaceResult.Ok(Connection(context.applicationContext, service, version) { runCatching { context.unbindService(conn) } })
        }.also { if (it !is PenaceResult.Ok) runCatching { context.unbindService(conn) } }
    }

    internal fun <T> versionCheck(
        version: Int,
        needed: Int,
        ok: () -> PenaceResult<T>,
    ): PenaceResult<T> = if (version < needed) PenaceResult.StoreTooOld else ok()
}

class Connection internal constructor(
    private val context: Context,
    private val service: IPenaceServices,
    private val version: Int,
    private val unbind: () -> Unit,
) : java.io.Closeable {
    private suspend fun call(block: (IPenaceCallback) -> Unit): Answer {
        val done = CompletableDeferred<Answer>()
        val cb =
            object : IPenaceCallback.Stub() {
                override fun onResult(
                    code: Int,
                    json: String?,
                    resolution: PendingIntent?,
                ) {
                    done.complete(Answer(code, json ?: "{}", resolution))
                }
            }
        return try {
            block(cb)
            withTimeoutOrNull(20_000) { done.await() } ?: Answer(3, "{}", null)
        } catch (_: android.os.RemoteException) {
            Answer(3, "{}", null)
        }
    }

    private fun <T> need(
        v: Int,
        ok: suspend () -> PenaceResult<T>,
    ): suspend () -> PenaceResult<T> = { if (version < v) PenaceResult.StoreTooOld else ok() }

    private val keeper =
        LicenseKeeper(
            PrefsStorage(context),
            context.packageName,
            fetchKeys = { call { service.getServiceKeys(it) } },
            fetchLicense = { call { service.getLicense(it) } },
        )

    private val subscribed =
        SubscriptionKeeper(PrefsStorage(context), context.packageName, keys = { keeper.keys() }) {
            call { service.getSubscriptions(it) }
        }

    suspend fun accountToken(scope: Scope = Scope.ID): PenaceResult<AccountToken> {
        val a = call { service.getAccountToken(scope.wire, it) }
        return Codes.map(a.code, a.json, a.resolution) { it }.let { r ->
            if (r !is PenaceResult.Ok) return r as PenaceResult<AccountToken>
            val jws = r.value["token"]?.jsonPrimitive?.content ?: return PenaceResult.Failed("bad_token")
            try {
                val checked = PenaceTokens.verify(jws, emptyMap(), "account", context.packageName, System.currentTimeMillis() / 1000, checkSignature = false)
                PenaceResult.Ok(AccountToken(jws, Instant.ofEpochSecond(checked.number("exp")), checked.text("sub")))
            } catch (e: PenaceTokens.Rejected) {
                PenaceResult.Failed(e.reason)
            }
        }
    }

    suspend fun license(): PenaceResult<License> = keeper.license()

    suspend fun checkUpdate(): PenaceResult<UpdateInfo> {
        val a = call { service.checkUpdate(it) }
        return Codes.map(a.code, a.json, a.resolution) {
            UpdateInfo(
                it.getValue("installed_version_code").jsonPrimitive.longOrNull ?: 0,
                it["latest_version_code"]?.jsonPrimitive?.longOrNull,
                it["update_available"]?.jsonPrimitive?.booleanOrNull == true,
                it["update_required"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }
    }

    suspend fun unlockAchievement(key: String): PenaceResult<JsonObject> =
        need(2) { call { service.unlockAchievement(key, it) }.let { a -> Codes.map(a.code, a.json, a.resolution) { j -> j } } }()

    suspend fun achievements(): PenaceResult<JsonObject> =
        need(2) { call { service.listAchievements(it) }.let { a -> Codes.map(a.code, a.json, a.resolution) { j -> j } } }()

    suspend fun submitScore(
        board: String,
        score: Long,
    ): PenaceResult<JsonObject> =
        need(2) { call { service.submitScore(board, score, it) }.let { a -> Codes.map(a.code, a.json, a.resolution) { j -> j } } }()

    suspend fun leaderboard(
        board: String,
        aroundMe: Boolean = false,
    ): PenaceResult<JsonObject> =
        need(2) {
            call { service.getLeaderboard(board, if (aroundMe) "around_me" else "top", it) }
                .let { a -> Codes.map(a.code, a.json, a.resolution) { j -> j } }
        }()

    internal suspend fun reportCrash(json: String): PenaceResult<Unit> =
        need(2) { call { service.reportCrash(json, it) }.let { a -> Codes.map(a.code, a.json, a.resolution) { } } }()

    suspend fun products(skus: List<String>): PenaceResult<List<Product>> =
        need(3) {
            call { service.getProducts(skus.joinToString(","), it) }.let { a -> Codes.map(a.code, a.json, a.resolution, IapParse::products) }
        }()

    suspend fun owned(): PenaceResult<List<Receipt>> =
        need(3) { call { service.getOwned(it) }.let { a -> Codes.map(a.code, a.json, a.resolution, IapParse::owned) } }()

    suspend fun balance(currency: String): PenaceResult<Long> =
        need(3) {
            call { service.getBalance(currency, it) }
                .let { a -> Codes.map(a.code, a.json, a.resolution) { j -> j.getValue("balance").jsonPrimitive.longOrNull ?: 0 } }
        }()

    /** requestId が同じなら 2 回目は同じ結果（24 §6.2）。つなぎ直しても同じ値を渡すこと。 */
    suspend fun spend(
        currency: String,
        amount: Long,
        requestId: String,
    ): PenaceResult<SpendResult> =
        need(3) {
            call { service.spend(currency, amount, requestId, it) }.let { a -> IapParse.spend(a.code, a.json, a.resolution) }
        }()

    /** ストアアプリの購入画面を出し、終わったら結果（2 秒ごとに持ち物を見て、2 分で PENDING）。 */
    suspend fun purchase(
        activity: Activity,
        sku: String,
    ): PenaceResult<PurchaseResult> =
        need(3) {
            val a = call { service.purchase(sku, it) }
            if (a.code != 0) return@need IapParse.purchaseFailure(a.code, a.json, a.resolution)
            val screen = a.resolution ?: return@need PenaceResult.Failed("no_screen")
            runCatching { activity.startIntentSender(screen.intentSender, null, 0, 0, 0) }
                .onFailure { return@need PenaceResult.Ok(PurchaseResult(PurchaseStatus.CANCELED)) }
            repeat(60) {
                delay(2_000)
                val owned = owned()
                IapParse.purchaseFound(owned, sku)?.let { return@need PenaceResult.Ok(PurchaseResult(PurchaseStatus.PAID, it)) }
            }
            PenaceResult.Ok(PurchaseResult(PurchaseStatus.PENDING))
        }()

    /** このアプリで使えるプラン（29 §6）。申し込みの前に、値段と期間を見せるときに使う。 */
    suspend fun plans(): PenaceResult<List<Plan>> =
        need(4) { call { service.getPlans(it) }.let { a -> Codes.map(a.code, a.json, a.resolution, SubscriptionParse::plans) } }()

    /**
     * 今使える機能。署名と期限を確かめたものだけを返す。通信できないときは、前に確かめた分を期限まで返す（fromCache）。
     * 起動のたびと、画面に戻ったときに呼ぶこと（最長 7 日で確かめ直しが要る）。
     */
    suspend fun subscriptions(): PenaceResult<List<Subscribed>> = need(4) { subscribed.current() }()

    /** ストアアプリの申し込みの画面を出し、終わったら結果（2 秒ごとに見て、2 分で PENDING）。 */
    suspend fun subscribe(
        activity: Activity,
        sku: String,
    ): PenaceResult<PurchaseStatus> =
        need(4) {
            val a = call { service.subscribe(sku, it) }
            if (a.code != 0) return@need Codes.map(a.code, a.json, a.resolution) { PurchaseStatus.FAILED }
            val screen = a.resolution ?: return@need PenaceResult.Failed("no_screen")
            runCatching { activity.startIntentSender(screen.intentSender, null, 0, 0, 0) }
                .onFailure { return@need PenaceResult.Ok(PurchaseStatus.CANCELED) }
            repeat(60) {
                delay(2_000)
                val now = subscriptions()
                if (now is PenaceResult.Ok && now.value.any { it.sku == sku && !it.fromCache }) return@need PenaceResult.Ok(PurchaseStatus.PAID)
            }
            PenaceResult.Ok(PurchaseStatus.PENDING)
        }()

    override fun close() = unbind()
}

internal object IapParse {
    fun products(body: JsonObject): List<Product> =
        body.getValue("items").jsonArray.map {
            val o = it.jsonObject
            Product(
                o.getValue("sku").jsonPrimitive.content,
                o.getValue("kind").jsonPrimitive.content,
                o.getValue("name").jsonPrimitive.content,
                o["description"]?.jsonPrimitive?.content.orEmpty(),
                o["price_jpy"]?.jsonPrimitive?.longOrNull ?: 0,
                o["owned"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }

    fun owned(body: JsonObject): List<Receipt> =
        body.getValue("items").jsonArray.map {
            val o = it.jsonObject
            Receipt(o.getValue("sku").jsonPrimitive.content, o.getValue("receipt").jsonPrimitive.content)
        }

    fun spend(
        code: Int,
        json: String,
        resolution: PendingIntent?,
    ): PenaceResult<SpendResult> {
        val result = Codes.map(code, json, resolution) { it }
        if (result is PenaceResult.Failed && result.reason == "insufficient") return PenaceResult.Ok(SpendResult.Insufficient)
        if (result !is PenaceResult.Ok) return result as PenaceResult<SpendResult>
        val body = result.value
        return PenaceResult.Ok(
            SpendResult.Spent(body["balance"]?.jsonPrimitive?.longOrNull ?: 0, body["receipt"]?.jsonPrimitive?.content.orEmpty()),
        )
    }

    fun purchaseFailure(
        code: Int,
        json: String,
        resolution: PendingIntent?,
    ): PenaceResult<PurchaseResult> =
        when (val r = Codes.map(code, json, resolution) { }) {
            is PenaceResult.Failed -> PenaceResult.Ok(PurchaseResult(PurchaseStatus.FAILED))
            else -> r as PenaceResult<PurchaseResult>
        }

    fun purchaseFound(
        owned: PenaceResult<List<Receipt>>,
        sku: String,
    ): Receipt? = (owned as? PenaceResult.Ok)?.value?.firstOrNull { it.sku == sku }
}
