package com.arunhistory.store

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import java.io.File
import java.time.Instant

@Serializable
data class LegalDoc(
    val document_id: String,
    val kind: String,
    val version: String,
    val body_md: String,
    val published_at: String,
    val requires_consent: Boolean,
)

enum class LegalSource { LATEST, SAVED, BUNDLED }

data class LegalView(val doc: LegalDoc, val source: LegalSource)

object LegalKinds {
    val names: Map<String, String> =
        linkedMapOf(
            "terms" to "利用規約",
            "privacy" to "プライバシーポリシー",
            "license" to "ライセンス規約",
            "guidelines" to "利用ガイドライン",
        )
}

interface LegalFiles {
    fun read(kind: String): String?

    fun write(
        kind: String,
        text: String,
    )

    fun delete(kind: String)
}

private class AtomicLegalFiles(private val directory: File) : LegalFiles {
    private fun file(kind: String) = AtomicFile(directory.resolve("$kind.json"))

    override fun read(kind: String): String? =
        try {
            file(kind).readFully().decodeToString()
        } catch (_: java.io.FileNotFoundException) {
            null
        }

    override fun write(
        kind: String,
        text: String,
    ) {
        directory.mkdirs()
        val file = file(kind)
        val stream = file.startWrite()
        try {
            stream.write(text.toByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    override fun delete(kind: String) = file(kind).delete()
}

class LegalStore(
    private val files: LegalFiles,
    private val api: StoreApi,
    private val assets: (String) -> String?,
) {
    constructor(
        context: Context,
        api: StoreApi,
    ) : this(AtomicLegalFiles(context.filesDir.resolve("legal")), api, assetReader(context.applicationContext))

    companion object {
        private fun assetReader(context: Context): (String) -> String? =
            { path ->
                runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }.getOrNull()
            }
    }

    private fun parse(
        kind: String,
        raw: String,
    ): LegalDoc? =
        runCatching {
            val doc = api.json.decodeFromString<LegalDoc>(raw)
            require(kind in LegalKinds.names && doc.kind == kind)
            require(doc.document_id.isNotBlank() && doc.version.isNotBlank() && doc.body_md.isNotBlank())
            require(doc.body_md.toByteArray(Charsets.UTF_8).size <= 256 * 1024)
            Instant.parse(doc.published_at)
            doc
        }.getOrNull()

    private fun saved(kind: String): LegalDoc? =
        synchronized(files) {
            val raw =
                try {
                    files.read(kind)
                } catch (_: Exception) {
                    runCatching { files.delete(kind) }
                    return@synchronized null
                } ?: return@synchronized null
            val doc = parse(kind, raw)
            if (doc == null) runCatching { files.delete(kind) }
            doc
        }

    fun local(kind: String): LegalView? {
        if (kind !in LegalKinds.names) return null
        val saved = saved(kind)
        val bundled =
            runCatching { assets("legal/$kind.json") }
                .getOrNull()?.let { parse(kind, it) }
        return when {
            saved != null && (
                bundled == null ||
                    Instant.parse(saved.published_at) >= Instant.parse(bundled.published_at)
            ) ->
                LegalView(saved, LegalSource.SAVED)
            bundled != null -> LegalView(bundled, LegalSource.BUNDLED)
            else -> null
        }
    }

    @Synchronized
    fun refresh(kind: String): LegalView? {
        if (kind !in LegalKinds.names) return null
        return runCatching {
            val raw = api.call("/v1/legal/$kind", authenticated = false)
            val doc = requireNotNull(parse(kind, raw))
            synchronized(files) {
                if (saved(kind)?.document_id != doc.document_id) files.write(kind, raw)
            }
            LegalView(doc, LegalSource.LATEST)
        }.getOrNull() ?: local(kind)
    }

    fun prefetchAll() {
        LegalKinds.names.keys.forEach { refresh(it) }
    }
}

object LegalRouter {
    fun open(
        path: String,
        legal: (String) -> Unit,
        web: (String) -> Unit,
    ) {
        val kind = path.removePrefix("/legal/")
        if (path.startsWith("/legal/") && kind in LegalKinds.names) legal(kind) else web(path)
    }
}

@Serializable
data class ConsentRequest(val document_ids: List<String>)

data class ConsentModel(
    val kinds: List<String> = emptyList(),
    val views: Map<String, LegalView?> = emptyMap(),
    val checked: Set<String> = emptySet(),
) {
    val online: Boolean
        get() = kinds.isNotEmpty() && kinds.all { views[it]?.source == LegalSource.LATEST }

    val canSubmit: Boolean
        get() = online && kinds.all { it in checked }

    fun refresh(store: LegalStore): ConsentModel = copy(views = kinds.associateWith { store.refresh(it) }, checked = emptySet())

    fun check(
        kind: String,
        value: Boolean,
    ): ConsentModel =
        if (!online || kind !in kinds) {
            this
        } else {
            copy(checked = if (value) checked + kind else checked - kind)
        }

    fun update(
        kind: String,
        view: LegalView?,
    ): ConsentModel {
        if (kind !in kinds) return this
        val same =
            view?.source == LegalSource.LATEST &&
                views[kind]?.doc?.document_id == view.doc.document_id
        return copy(
            views = views + (kind to view),
            checked = if (same) checked else checked - kind,
        )
    }

    fun submit(
        api: StoreApi,
        store: LegalStore,
    ): ConsentResult {
        require(canSubmit)
        return try {
            val me =
                api.post<ConsentRequest, Me>(
                    "/v1/me/consents",
                    ConsentRequest(kinds.map { requireNotNull(views[it]).doc.document_id }),
                )
            ConsentResult(me, this, false)
        } catch (e: ApiException) {
            when (e.status) {
                401 -> throw e
                // 古い・無い版の ID はサーバーが 400 で断る。版を取り直してチェックを外す。
                400, 409, 422 -> ConsentResult(null, refresh(store), true)
                else -> ConsentResult(null, this, false)
            }
        } catch (_: java.io.IOException) {
            ConsentResult(null, this, false)
        }
    }
}

data class ConsentResult(val me: Me?, val model: ConsentModel, val changed: Boolean)
