package com.arunhistory.penace.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipFile

class InstallException(val code: String) : Exception(code)

/** zip の一番上の penace-app.json（20 §3.3）。 */
@Serializable
data class AppManifest(
    val schema: Int,
    val slug: String,
    val version_code: Long,
    val exe: String,
    val args: List<String> = emptyList(),
    val min_windows_build: Long = 19044,
    val needs: List<String> = emptyList(),
) {
    fun check(
        slug: String,
        versionCode: Long,
    ) {
        if (schema != 1) throw InstallException("bad_manifest")
        if (this.slug != slug || version_code != versionCode) throw InstallException("mismatch_manifest")
        if (!ZipSafety.safeName(exe) || !exe.lowercase().endsWith(".exe")) throw InstallException("bad_manifest")
        if (needs.isNotEmpty() || args.size > 32 ||
            args.any {
                it.length > 256 || it.any(Char::isISOControl)
            }
        ) {
            throw InstallException("bad_manifest")
        }
    }
}

@Serializable
data class CurrentVersion(val version_code: Long)

/** 入れたソフトの記録（state の代わりに slug ごとの JSON。20 §3.5 の state.db の一部）。 */
@Serializable
data class InstalledApp(
    val slug: String,
    val name: String,
    val version_code: Long,
    val version_name: String = "",
    val exe: String,
    val args: List<String> = emptyList(),
    val installed_at: Long,
    val last_played: Long = 0,
    val play_seconds: Long = 0,
)

object ZipSafety {
    const val LIMIT = 4L * 1024 * 1024 * 1024
    const val MAX_ENTRIES = 100_000

    /** 絶対パス・..・:・制御文字・\ は拒否（20 §3.4 の 4）。 */
    fun safeName(name: String): Boolean {
        if (name.isEmpty() || name.length > 400) return false
        if (name.startsWith("/") || name.startsWith("\\") || ':' in name || '\\' in name) return false
        if (name.any { it.isISOControl() }) return false
        val parts = name.trimEnd('/').split('/')
        return parts.none { it.isEmpty() || it == "." || it == ".." || it.endsWith(".") || it.endsWith(" ") }
    }

    /** 展開して penace-app.json を返す。合計 4 GiB まで（書いた量で数える）。 */
    fun extract(
        zip: File,
        dest: File,
        limit: Long = LIMIT,
    ): AppManifest {
        dest.deleteRecursively()
        dest.mkdirs()
        val root = dest.canonicalFile
        var total = 0L
        var manifest: AppManifest? = null
        ZipFile(zip).use { z ->
            val entries = z.entries().toList()
            if (entries.size > MAX_ENTRIES) throw InstallException("too_many_files")
            val names = HashSet<String>()
            for (e in entries) {
                if (!safeName(e.name)) throw InstallException("bad_path")
                if (!names.add(e.name.lowercase().trimEnd('/'))) throw InstallException("bad_path")
                val out = File(root, e.name)
                if (!out.canonicalPath.startsWith(root.path + File.separator)) throw InstallException("bad_path")
                if (e.isDirectory) {
                    out.mkdirs()
                    continue
                }
                out.parentFile.mkdirs()
                z.getInputStream(e).use { input ->
                    FileOutputStream(out).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > limit) throw InstallException("too_large")
                            output.write(buf, 0, n)
                        }
                    }
                }
                if (e.name == "penace-app.json") {
                    manifest = runCatching { Json.decodeFromString<AppManifest>(out.readText()) }.getOrNull() ?: throw InstallException("bad_manifest")
                }
            }
        }
        return manifest ?: throw InstallException("no_manifest")
    }
}

/** 置き場所：<root>\apps\<slug>\<version_code>\（20 §3.4）。 */
class AppsLayout(val root: File) {
    val apps get() = File(root, "apps")
    val downloads get() = File(apps, ".download")

    fun app(slug: String): File {
        require(slug.matches(Regex("[a-z0-9-]{1,64}")))
        return File(apps, slug)
    }

    fun version(
        slug: String,
        code: Long,
    ) = File(app(slug), code.toString())

    fun part(fileId: String): File {
        require(fileId.matches(Regex("[0-9a-f-]{36}")))
        return File(downloads, "$fileId.part")
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun current(slug: String): Long? =
        File(app(slug), "current.json").takeIf {
            it.isFile
        }?.let { runCatching { json.decodeFromString<CurrentVersion>(it.readText()).version_code }.getOrNull() }

    fun installed(slug: String): InstalledApp? =
        File(app(slug), "installed.json").takeIf {
            it.isFile
        }?.let { runCatching { json.decodeFromString<InstalledApp>(it.readText()) }.getOrNull() }
            ?.takeIf { it.version_code == current(slug) && version(slug, it.version_code).isDirectory }

    fun all(): List<InstalledApp> =
        apps.listFiles()?.filter {
            it.isDirectory && !it.name.startsWith(".")
        }?.mapNotNull { runCatching { installed(it.name) }.getOrNull() }.orEmpty()

    fun save(app: InstalledApp) {
        AtomicFile.write(File(app(app.slug), "installed.json"), json.encodeToString(app).toByteArray())
    }

    fun setCurrent(
        slug: String,
        code: Long,
    ) = AtomicFile.write(File(app(slug), "current.json"), json.encodeToString(CurrentVersion(code)).toByteArray())

    /** 今の版と、その前の版を 1 つだけ残す（20 §3.4 の 7）。 */
    fun prune(slug: String) {
        val now = current(slug) ?: return
        val versions =
            app(slug).listFiles()?.mapNotNull {
                    f ->
                f.name.toLongOrNull()?.takeIf { f.isDirectory }
            }.orEmpty().sortedDescending()
        val keep = setOf(now) + versions.filter { it < now }.take(1)
        versions.filter { it !in keep }.forEach { version(slug, it).deleteRecursively() }
        app(slug).listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.deleteRecursively() }
    }
}

/** 進み具合（ライブラリ・詳細にその場で出す）。 */
data class InstallProgress(
    val slug: String,
    val stage: Stage,
    val bytes: Long = 0,
    val size: Long = 0,
    val error: String? = null,
) {
    enum class Stage { WAITING, DOWNLOADING, VERIFYING, INSTALLING, DONE, PAUSED, FAILED, CANCELLED }

    val active get() = stage in setOf(Stage.WAITING, Stage.DOWNLOADING, Stage.VERIFYING, Stage.INSTALLING)
}

/**
 * 入れる・更新する（20 §3.4 の 1〜7）。ダウンロードは続きから再開できる。
 * 署名・sha256・大きさ・版が合わなければ入れない（ファイルは消す）。
 */
class Installer(
    private val api: StoreApi,
    private val trust: ReleaseTrust,
    private val kit: PlatformKit,
    private val layout: () -> AppsLayout,
    private val windowsBuild: () -> Long?,
) {
    @Volatile private var cancelled = setOf<String>()

    fun cancel(slug: String) {
        cancelled = cancelled + slug
    }

    private fun checkCancel(slug: String) {
        if (slug in cancelled) throw InstallException("cancelled")
    }

    fun install(
        slug: String,
        name: String,
        build: Build,
        progress: (InstallProgress) -> Unit,
    ): InstalledApp {
        cancelled = cancelled - slug
        val file = build.files.singleOrNull { it.arch == "x64" } ?: throw InstallException("no_file")
        val code = file.version_code ?: throw InstallException("mismatch_version_code")
        val l = layout()
        l.downloads.mkdirs()
        val part = l.part(file.release_file_id)
        progress(InstallProgress(slug, InstallProgress.Stage.WAITING))
        val ticket = api.post<DownloadRequest, Ticket>("/v1/downloads", DownloadRequest(file.release_file_id))
        if (ticket.sha256 != file.sha256 || ticket.size_bytes != file.size_bytes) throw InstallException("mismatch_file")
        download(slug, ticket, part, progress)
        checkCancel(slug)
        progress(InstallProgress(slug, InstallProgress.Stage.VERIFYING, part.length(), file.size_bytes))
        val facts = FileFacts(part.length(), sha256(part))
        trust.verify(file, slug, facts)?.let {
            part.delete()
            throw InstallException(it)
        }
        progress(InstallProgress(slug, InstallProgress.Stage.INSTALLING, facts.size, facts.size))
        val tmp = File(l.app(slug), "$code.tmp")
        val manifest =
            try {
                ZipSafety.extract(part, tmp).also { it.check(slug, code) }
            } catch (e: Exception) {
                tmp.deleteRecursively()
                part.delete()
                throw e
            }
        val need = manifest.min_windows_build
        windowsBuild()?.let { if (it < need) throw InstallException("old_windows") }
        if (!File(tmp, manifest.exe).isFile) {
            tmp.deleteRecursively()
            throw InstallException("bad_manifest")
        }
        val target = l.version(slug, code)
        target.deleteRecursively()
        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        val before = l.installed(slug)
        val app =
            InstalledApp(
                slug = slug,
                name = name,
                version_code = code,
                version_name = build.version_name.orEmpty(),
                exe = manifest.exe,
                args = manifest.args,
                installed_at = System.currentTimeMillis(),
                last_played = before?.last_played ?: 0,
                play_seconds = before?.play_seconds ?: 0,
            )
        l.save(app)
        l.setCurrent(slug, code)
        runCatching { kit.shortcuts.create(slug, name) }
        l.prune(slug)
        part.delete()
        ticket.ticket_id?.let {
                id ->
            runCatching { api.call("/v1/downloads/complete", body = api.json.encodeToString(mapOf("ticket_id" to id))) }
        }
        progress(InstallProgress(slug, InstallProgress.Stage.DONE, facts.size, facts.size))
        return app
    }

    private fun download(
        slug: String,
        ticket: Ticket,
        part: File,
        progress: (InstallProgress) -> Unit,
    ) {
        if (part.length() > ticket.size_bytes) part.delete()
        var from = part.length()
        if (from == ticket.size_bytes) return
        val res = api.download(ticket.url, from)
        when (res.statusCode()) {
            206 -> Unit
            200 -> {
                from = 0
                part.delete()
            }
            else -> {
                res.body().close()
                throw InstallException("download_failed")
            }
        }
        res.body().use { input ->
            FileOutputStream(part, from > 0).use { out ->
                val buf = ByteArray(256 * 1024)
                var done = from
                var last = 0L
                while (true) {
                    checkCancel(slug)
                    val n = input.read(buf)
                    if (n < 0) break
                    done += n
                    if (done > ticket.size_bytes) throw InstallException("mismatch_file")
                    out.write(buf, 0, n)
                    val t = System.currentTimeMillis()
                    if (t - last > 200) {
                        last = t
                        progress(InstallProgress(slug, InstallProgress.Stage.DOWNLOADING, done, ticket.size_bytes))
                    }
                }
            }
        }
        if (part.length() != ticket.size_bytes) throw InstallException("download_incomplete")
    }

    /** ソフトが動いていないことを確かめてから呼ぶ。セーブデータは消さない（各ソフトの保存先は別）。 */
    fun uninstall(app: InstalledApp) {
        val l = layout()
        runCatching { kit.shortcuts.remove(app.name) }
        l.app(app.slug).deleteRecursively()
    }

    companion object {
        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
