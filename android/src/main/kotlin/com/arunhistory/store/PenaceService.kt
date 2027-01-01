package com.arunhistory.store

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder
import com.arunhistory.store.services.IPenaceCallback
import com.arunhistory.store.services.IPenaceServices
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

// 15 §6.1：外から呼べるサービス（action com.arunhistory.store.services.BIND）。
class PenaceService : Service() {
    private val workers: ExecutorService = Executors.newFixedThreadPool(2)
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private val limit = CallLimit()
    private val tokens = TokenCache()
    private val callers = HashMap<Int, Pair<Long, RegistryApp?>>()
    private val app get() = application as StoreApplication

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        workers.shutdownNow()
        timer.shutdownNow()
        super.onDestroy()
    }

    private class Reply(val code: Int, val json: String = "{}", val resolution: PendingIntent? = null)

    private fun bad(reason: String) = Reply(ServiceCodes.OTHER, ServiceErrors.json(ServiceCodes.OTHER, reason, null))

    private fun store(uri: String) =
        PendingIntent.getActivity(
            this,
            uri.hashCode(),
            Intent(this, MainActivity::class.java).setData(Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun purchaseIntent(
        slug: String,
        sku: String,
    ) = PendingIntent.getActivity(
        this,
        (slug + sku).hashCode(),
        Intent(this, MainActivity::class.java)
            .putExtra("purchase_slug", slug)
            .putExtra("purchase_sku", sku)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // registry は 24 時間ごとに取り直し、取れなければ保存分（15 §6.2）。
    private fun registry(): Registry? {
        val prefs = getSharedPreferences("penace_services", Context.MODE_PRIVATE)
        val saved = prefs.getString("registry", null)
        val age = System.currentTimeMillis() - prefs.getLong("registry_at", 0)
        if (saved != null && age < TimeUnit.HOURS.toMillis(24)) return app.api.json.decodeFromString(saved)
        return try {
            val raw = app.api.call("/v1/services/registry", authenticated = false)
            app.api.json.decodeFromString<Registry>(raw).also {
                prefs.edit().putString("registry", raw).putLong("registry_at", System.currentTimeMillis()).apply()
                runCatching {
                    val config = app.api.json.decodeFromString<DrivenConfig>(app.api.call("/v1/app/config", authenticated = false))
                    servicesEnabled(this, config.services.enabled)
                }
            }
        } catch (_: Exception) {
            saved?.let { app.api.json.decodeFromString(it) }
        }
    }

    private fun hasCert(
        pkg: String,
        sha256: ByteArray,
    ): Boolean =
        if (Build.VERSION.SDK_INT >= 28) {
            packageManager.hasSigningCertificate(pkg, sha256, PackageManager.CERT_INPUT_SHA256)
        } else {
            @Suppress("DEPRECATION")
            val signatures = packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures.orEmpty()
            signatures.size == 1 && MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()).contentEquals(sha256)
        }

    // 確かめた結果は UID ごとに 10 分覚える。registry が無ければ null（code 3）。
    private fun caller(uid: Int): Result<RegistryApp?> {
        synchronized(callers) {
            callers[uid]?.let { (at, value) -> if (System.currentTimeMillis() - at < 600_000) return Result.success(value) }
        }
        val registry = registry() ?: return Result.failure(IOException("registry"))
        val packages = packageManager.getPackagesForUid(uid)?.toList().orEmpty()
        val found =
            CallerCheck.verify(
                packages,
                registry,
                packageName,
            ) { pkg, hash -> runCatching { hasCert(pkg, hash) }.getOrDefault(false) }
        synchronized(callers) { callers[uid] = System.currentTimeMillis() to found }
        return Result.success(found)
    }

    private fun enabled(): Boolean = getSharedPreferences("penace_services", Context.MODE_PRIVATE).getBoolean("enabled", true)

    /** 呼び出しを 2 本のスレッドで行い、15 秒で終わらなければ code 3。 */
    private fun run(
        cb: IPenaceCallback?,
        needsLogin: Boolean = true,
        task: (RegistryApp) -> Reply,
    ) {
        cb ?: return
        val uid = Binder.getCallingUid()
        limit.take(uid, System.currentTimeMillis())?.let { wait ->
            send(cb, Reply(ServiceCodes.TOO_MANY, ServiceErrors.json(ServiceCodes.TOO_MANY, "", wait)))
            return
        }
        val future =
            workers.submit {
                val reply =
                    try {
                        val target = caller(uid).getOrElse { return@submit send(cb, Reply(ServiceCodes.OFFLINE)) }
                        when {
                            target == null -> Reply(ServiceCodes.NOT_PENACE_APP)
                            !enabled() -> Reply(ServiceCodes.DISABLED)
                            needsLogin && app.vault.snapshot().token == null ->
                                Reply(
                                    ServiceCodes.NOT_SIGNED_IN,
                                    resolution = store("astore://login"),
                                )
                            else -> task(target)
                        }
                    } catch (e: ApiException) {
                        val code = ServiceErrors.code(e.status, e.code)
                        Reply(
                            code,
                            ServiceErrors.json(code, e.code, null),
                            if (code == ServiceCodes.NOT_SIGNED_IN) store("astore://login") else null,
                        )
                    } catch (_: IOException) {
                        Reply(ServiceCodes.OFFLINE)
                    } catch (_: Exception) {
                        bad("internal")
                    }
                send(cb, reply)
            }
        timer.schedule({
            if (!future.isDone && future.cancel(true)) send(cb, Reply(ServiceCodes.OFFLINE))
        }, 15, TimeUnit.SECONDS)
    }

    private fun send(
        cb: IPenaceCallback,
        reply: Reply,
    ) {
        runCatching { cb.onResult(reply.code, reply.json, reply.resolution) }
    }

    private fun post(
        path: String,
        body: Map<String, String>,
        slug: String? = null,
    ) = app.api.call(path, body = app.api.json.encodeToString(body), retryTransient = false, app = slug)

    private fun get(
        path: String,
        slug: String,
        query: Map<String, String> = emptyMap(),
    ) = app.api.call(path, query = query, retryTransient = false, app = slug)

    private val binder =
        object : IPenaceServices.Stub() {
            override fun apiVersion() = ServiceCodes.API_VERSION

            override fun getAccountToken(
                scope: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val s = ServiceInput.scope(scope) ?: return@run bad("bad_scope")
                val key = "account:${target.`package`}:$s"
                val raw =
                    tokens.get(key, Instant.now(), TokenCache.ACCOUNT_MARGIN)
                        ?: post("/v1/services/token", mapOf("audience" to target.`package`, "scope" to s)).also { tokens.put(key, it) }
                Reply(ServiceCodes.OK, raw)
            }

            override fun getLicense(cb: IPenaceCallback?) =
                run(cb) { target ->
                    val key = "license:${target.`package`}"
                    try {
                        val raw =
                            tokens.get(key, Instant.now(), TokenCache.LICENSE_MARGIN)
                                ?: post("/v1/services/license", mapOf("package" to target.`package`)).also { tokens.put(key, it) }
                        Reply(ServiceCodes.OK, raw)
                    } catch (e: ApiException) {
                        if (e.code != "not_entitled") throw e
                        Reply(ServiceCodes.NOT_ENTITLED, resolution = store("astore://app/${target.slug}"))
                    }
                }

            override fun checkUpdate(cb: IPenaceCallback?) =
                run(cb, needsLogin = false) { target ->
                    val detail = app.api.detail(target.slug)
                    val build = detail.builds.firstOrNull { it.platform == "android" }

                    @Suppress("DEPRECATION")
                    val installed =
                        packageManager.getPackageInfo(target.`package`, 0).let {
                            if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong()
                        }
                    val raw =
                        UpdateCheck.json(
                            installed,
                            build?.files?.mapNotNull { it.version_code }?.maxOrNull(),
                            build?.min_supported_version_code,
                        )
                    Reply(ServiceCodes.OK, raw, if (UpdateCheck.available(raw)) store("astore://app/${target.slug}") else null)
                }

            override fun getServiceKeys(cb: IPenaceCallback?) =
                run(cb, needsLogin = false) {
                    val prefs = getSharedPreferences("penace_services", Context.MODE_PRIVATE)
                    val saved = prefs.getString("keys", null)
                    val fresh = System.currentTimeMillis() - prefs.getLong("keys_at", 0) < TimeUnit.DAYS.toMillis(1)
                    val raw =
                        if (saved != null && fresh) {
                            saved
                        } else {
                            runCatching { app.api.call("/v1/services/keys", authenticated = false) }.getOrNull()?.also {
                                prefs.edit().putString("keys", it).putLong("keys_at", System.currentTimeMillis()).apply()
                            } ?: saved
                        }
                    if (raw == null) Reply(ServiceCodes.OFFLINE) else Reply(ServiceCodes.OK, raw)
                }

            override fun unlockAchievement(
                key: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val k = ServiceInput.key(key) ?: return@run Reply(ServiceCodes.NOT_FOUND)
                Reply(ServiceCodes.OK, post("/v1/games/${target.slug}/achievements/$k/unlock", emptyMap(), target.slug))
            }

            override fun listAchievements(cb: IPenaceCallback?) =
                run(cb) { target -> Reply(ServiceCodes.OK, get("/v1/games/${target.slug}/achievements", target.slug)) }

            override fun submitScore(
                boardKey: String?,
                score: Long,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val k = ServiceInput.key(boardKey) ?: return@run Reply(ServiceCodes.NOT_FOUND)
                val body = buildJsonObject { put("score", score) }.toString()
                Reply(
                    ServiceCodes.OK,
                    app.api.call("/v1/games/${target.slug}/leaderboards/$k/scores", body = body, retryTransient = false, app = target.slug),
                )
            }

            override fun getLeaderboard(
                boardKey: String?,
                scope: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val k = ServiceInput.key(boardKey) ?: return@run Reply(ServiceCodes.NOT_FOUND)
                val s = ServiceInput.boardScope(scope) ?: return@run bad("bad_scope")
                Reply(ServiceCodes.OK, get("/v1/games/${target.slug}/leaderboards/$k", target.slug, mapOf("scope" to s)))
            }

            override fun reportCrash(
                json: String?,
                cb: IPenaceCallback?,
            ) = run(cb, needsLogin = false) { target ->
                val report = ServiceInput.crash(json) ?: return@run bad("bad_report")
                val body = JsonObject(report + ("slug" to kotlinx.serialization.json.JsonPrimitive(target.slug))).toString()
                app.api.call(
                    "/v1/crash-reports",
                    body = body,
                    authenticated = app.vault.snapshot().token != null,
                    allowAnySuccess = true,
                    retryTransient = false,
                    app = target.slug,
                )
                Reply(ServiceCodes.OK)
            }

            override fun getProducts(
                skusCsv: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val skus = ServiceInput.skus(skusCsv) ?: return@run bad("bad_skus")
                val query = if (skus.isEmpty()) emptyMap() else mapOf("skus" to skus.joinToString(","))
                Reply(ServiceCodes.OK, get("/v1/services/products", target.slug, query))
            }

            override fun getOwned(cb: IPenaceCallback?) =
                run(
                    cb,
                ) { target -> Reply(ServiceCodes.OK, get("/v1/services/owned", target.slug)) }

            override fun getBalance(
                currency: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val c = ServiceInput.currency(currency) ?: return@run Reply(ServiceCodes.NOT_FOUND)
                Reply(ServiceCodes.OK, get("/v1/services/wallet", target.slug, mapOf("currency" to c)))
            }

            override fun spend(
                currency: String?,
                amount: Long,
                requestId: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val c = ServiceInput.currency(currency) ?: return@run Reply(ServiceCodes.NOT_FOUND)
                val id = ServiceInput.requestId(requestId) ?: return@run bad("bad_request_id")
                val value = ServiceInput.amount(amount) ?: return@run Reply(ServiceCodes.OUT_OF_RANGE)
                val body =
                    buildJsonObject {
                        put("currency", c)
                        put("amount", value)
                        put("request_id", id)
                    }.toString()
                try {
                    Reply(
                        ServiceCodes.OK,
                        app.api.call("/v1/services/wallet/spend", body = body, retryTransient = false, app = target.slug),
                    )
                } catch (e: ApiException) {
                    if (e.code != "insufficient") throw e
                    bad("insufficient")
                }
            }

            // ストアアプリの購入画面（24 §4.2）を開く PendingIntent を返す。結果はゲームが getOwned・getBalance で見る。
            override fun purchase(
                sku: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val s = ServiceInput.skus(sku)?.singleOrNull() ?: return@run Reply(ServiceCodes.NOT_FOUND)
                Reply(ServiceCodes.OK, buildJsonObject { put("sku", s) }.toString(), purchaseIntent(target.slug, s))
            }

            override fun getPlans(cb: IPenaceCallback?) =
                run(cb) { target -> Reply(ServiceCodes.OK, get("/v1/services/plans", target.slug)) }

            override fun getSubscriptions(cb: IPenaceCallback?) =
                run(cb) { target -> Reply(ServiceCodes.OK, get("/v1/services/subscriptions", target.slug)) }

            // 申し込みの画面（29 §6）。製品ページを開き、そのプランを開いておく。結果はアプリが getSubscriptions で見る。
            override fun subscribe(
                sku: String?,
                cb: IPenaceCallback?,
            ) = run(cb) { target ->
                val s = ServiceInput.skus(sku)?.singleOrNull() ?: return@run Reply(ServiceCodes.NOT_FOUND)
                Reply(ServiceCodes.OK, buildJsonObject { put("sku", s) }.toString(), purchaseIntent(target.slug, s))
            }
        }
}

/** client_config の services.enabled（15 §6.8）。false ならすべての呼び出しに code 5。 */
fun servicesEnabled(
    context: Context,
    value: Boolean,
) {
    context.getSharedPreferences("penace_services", Context.MODE_PRIVATE).edit().putBoolean("enabled", value).apply()
}
