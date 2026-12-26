package com.arunhistory.penace.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arunhistory.penace.shared.Words
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

@Serializable
data class PurchaseSettings(
    val enabled: Boolean = false,
    val consumable_enabled: Boolean = false,
    val methods: List<String> = emptyList(),
)

/** L01〜L08（L05 ダウンロードは持たない：進み具合はライブラリと詳細に出す。2026-12-25 の決定）。 */
enum class Screen { HOME, SEARCH, DETAIL, LIBRARY, INBOX, ACCOUNT, SETTINGS }

/** ライブラリの 1 行（入手済みで Windows 版があるもの）。 */
data class LibraryRow(val item: LibraryItem, val build: Build?, val installed: InstalledApp?) {
    val latest: Long? get() = build?.files?.firstOrNull { it.arch == "x64" }?.version_code
    val updatable: Boolean get() = latest.let { l -> installed != null && l != null && l > installed.version_code }
}

/** ソフトを起動しようとしたら新しい版があった（「更新してから起動」か「このまま起動」）。 */
data class LaunchChoice(val slug: String, val name: String)

class Store(
    val kit: PlatformKit,
    val vault: Vault,
    val api: StoreApi,
    val auth: AuthApi,
    val trust: ReleaseTrust,
) {
    private val io = Executors.newFixedThreadPool(3)
    private val ioDispatcher = io.asCoroutineDispatcher()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)

    var screen by mutableStateOf(Screen.HOME)
    var history = mutableStateListOf<Pair<Screen, String?>>()
    var detailSlug by mutableStateOf<String?>(null)
    var me by mutableStateOf<Me?>(null)
    var config by mutableStateOf<DrivenConfig?>(null)
    var home by mutableStateOf<List<HomeSection>>(emptyList())
    var agePopular by mutableStateOf<List<AppSummary>>(emptyList())
    var detail by mutableStateOf<AppDetail?>(null)
    var library by mutableStateOf<List<LibraryRow>>(emptyList())
    val progress = mutableStateMapOf<String, InstallProgress>()
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var launchChoice by mutableStateOf<LaunchChoice?>(null)
    var smartAppControl by mutableStateOf(false)
    var offline by mutableStateOf(false)
    val running = ConcurrentHashMap<String, Process>()
    val tokens = LaunchTokens()
    var services: LocalServices? = null
    val icons = ConcurrentHashMap<String, ByteArray>()

    val installer =
        Installer(api, trust, kit, { AppsLayout(appsRoot()) }, { if (PlatformKit.isWindows) WindowsInfo.build() else null })

    fun appsRoot(): File = vault.settings.appsDir?.let(::File)?.takeIf { it.isAbsolute } ?: kit.home

    val layout get() = AppsLayout(appsRoot())

    /** 背景で動かし、結果を画面の糸で受ける。失敗は message に出す。 */
    fun <T> task(
        work: () -> T,
        quiet: Boolean = false,
        done: (T) -> Unit = {},
    ) {
        scope.launch {
            if (!quiet) busy = true
            try {
                val result = withContext(ioDispatcher) { work() }
                offline = false
                done(result)
            } catch (e: ApiException) {
                if (e.status == 0) offline = true
                if (!quiet) message = e.message
                if (e.status == 401) me = null
            } catch (e: InstallException) {
                if (!quiet) message = installError(e.code)
            } catch (e: Exception) {
                if (!quiet) message = Words.text("launcher.error.unknown")
            } finally {
                if (!quiet) busy = false
            }
        }
    }

    fun installError(code: String): String =
        when (code) {
            "no_signoff", "untrusted_key", "bad_signature", "mismatch_app", "mismatch_platform", "mismatch_version_code", "mismatch_file" ->
                Words.text("launcher.install.error.signature")
            "bad_path", "too_many_files", "too_large", "bad_manifest", "no_manifest", "mismatch_manifest" ->
                Words.text(
                    "launcher.install.error.package",
                )
            "old_windows" -> Words.text("launcher.install.error.old_windows")
            "cancelled" -> Words.text("launcher.install.cancelled")
            "running" -> Words.text("launcher.install.error.running")
            else -> Words.text("launcher.install.error.download")
        }

    fun go(
        to: Screen,
        slug: String? = null,
    ) {
        history.add(screen to detailSlug)
        if (history.size > 30) history.removeAt(0)
        screen = to
        if (to == Screen.DETAIL && slug != null) openDetail(slug)
    }

    fun back() {
        val last = history.removeLastOrNull() ?: return
        screen = last.first
        if (last.first == Screen.DETAIL && last.second != null) openDetail(last.second!!)
    }

    // ---- 起動時 ----

    fun start() {
        smartAppControl = runCatching { kit.smartAppControl.enabled() }.getOrDefault(false)
        Words.language = vault.settings.language
        task({ runCatching { api.get<DrivenConfig>("/v1/app/config") }.getOrNull() }, quiet = true) { config = it }
        refreshHome()
        if (vault.token() != null) {
            task({
                runCatching { auth.refreshIfDue() }
                auth.me()
            }, quiet = true) {
                me = it
                refreshLibrary()
            }
        } else {
            refreshLibrary()
        }
        // 1 時間ごとに新しい版があるかだけを調べる（勝手には入れない。20 §3.4）。
        scope.launch {
            while (true) {
                delay(3_600_000)
                if (me != null) refreshLibrary(quiet = true)
            }
        }
    }

    fun refreshHome() =
        task({ api.get<DrivenHome>("/v1/app/home", mapOf("platform" to "windows")) }, quiet = true) {
            home = DrivenPolicy.sections(it)
            if (me != null) {
                task({
                    runCatching {
                        api.get<Items<AppSummary>>("/v1/me/age-popular", mapOf("platform" to "windows", "limit" to "10")).items
                    }.getOrDefault(emptyList())
                }, quiet = true) { list -> agePopular = list.takeIf { it.size >= 3 }.orEmpty() }
            }
        }

    fun search(
        q: String,
        genre: String?,
        done: (List<AppSummary>) -> Unit,
    ) = task({
        api.get<Page<AppSummary>>(
            "/v1/apps",
            buildMap {
                put("os", "windows")
                if (q.isNotBlank()) put("q", q.take(100))
                genre?.let { put("genre", it) }
            },
        ).items.filter { "windows" in it.platforms }
    }, done = done)

    fun genres(done: (List<Genre>) -> Unit) = task({ api.get<Items<Genre>>("/v1/genres").items }, quiet = true, done = done)

    fun openDetail(slug: String) {
        require(slug.matches(Regex("[a-z0-9-]+")))
        detailSlug = slug
        detail = null
        task({ api.get<AppDetail>("/v1/apps/$slug") }) { detail = it }
    }

    fun refreshLibrary(quiet: Boolean = false) {
        val installed = layout.all().associateBy { it.slug }
        if (me == null) {
            library = installed.values.map { LibraryRow(LibraryItem(LibraryApp(it.slug, it.name), emptyList(), emptyList(), ""), null, it) }
            return
        }
        task({ api.get<Items<LibraryItem>>("/v1/library").items }, quiet = quiet) { items ->
            val fresh = layout.all().associateBy { it.slug }
            library =
                items.mapNotNull { item ->
                    val build = item.builds.firstOrNull { it.platform == "windows" && it.status != "none" }
                    if (build == null && fresh[item.app.slug] == null) null else LibraryRow(item, build, fresh[item.app.slug])
                }
        }
    }

    fun windowsBuild(detail: AppDetail): Build? = detail.builds.firstOrNull { it.platform == "windows" && it.status == "available" }

    // ---- 入手・入れる・更新・アンインストール ----

    fun acquire(
        detail: AppDetail,
        ageAck: Boolean,
        then: () -> Unit,
    ) {
        val product = detail.products.firstOrNull { it.kind == "free" && "windows" in it.platforms } ?: return
        task({ api.post<AcquireRequest, Acquisition>("/v1/acquire", AcquireRequest(product.id, ageAck)) }) {
            refreshLibrary(quiet = true)
            then()
        }
    }

    fun install(
        slug: String,
        name: String,
        build: Build,
    ) {
        if (progress[slug]?.active == true) return
        if (running.containsKey(slug)) {
            message = installError("running")
            return
        }
        progress[slug] = InstallProgress(slug, InstallProgress.Stage.WAITING)
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    installer.install(slug, name, build) { p -> scope.launch { progress[slug] = p } }
                }
                progress.remove(slug)
                refreshLibrary(quiet = true)
            } catch (e: InstallException) {
                progress[slug] =
                    InstallProgress(
                        slug,
                        if (e.code == "cancelled") InstallProgress.Stage.CANCELLED else InstallProgress.Stage.FAILED,
                        error = installError(e.code),
                    )
            } catch (e: ApiException) {
                progress[slug] = InstallProgress(slug, InstallProgress.Stage.FAILED, error = e.message)
            } catch (e: Exception) {
                progress[slug] = InstallProgress(slug, InstallProgress.Stage.FAILED, error = installError("download_failed"))
            }
        }
    }

    fun cancelInstall(slug: String) {
        installer.cancel(slug)
        if (progress[slug]?.active != true) progress.remove(slug)
    }

    fun dismissProgress(slug: String) {
        progress.remove(slug)
    }

    fun uninstall(app: InstalledApp) {
        if (running.containsKey(app.slug)) {
            message = Words.text("launcher.uninstall.running")
            return
        }
        task({ installer.uninstall(app) }) { refreshLibrary(quiet = true) }
    }

    // ---- 起動（20 §3.6） ----

    /** 新しい版があれば先に聞く。 */
    fun launch(
        slug: String,
        ask: Boolean = true,
    ) {
        val row = library.firstOrNull { it.item.app.slug == slug }
        val installed = layout.installed(slug)
        if (installed == null) {
            go(Screen.DETAIL, slug)
            return
        }
        if (ask && row?.updatable == true) {
            launchChoice = LaunchChoice(slug, installed.name)
            return
        }
        if (running.containsKey(slug)) {
            message = Words.text("launcher.launch.already")
            return
        }
        val dir = layout.version(slug, installed.version_code)
        val exe = File(dir, installed.exe)
        if (!exe.canonicalPath.startsWith(dir.canonicalPath + File.separator) || !exe.isFile) {
            message = Words.text("launcher.launch.missing")
            return
        }
        val token = tokens.issue(slug)
        try {
            val pb = ProcessBuilder(listOf(exe.path) + installed.args).directory(dir)
            pb.environment()["PENACE_SERVICES_URL"] = "http://127.0.0.1:${services?.port ?: 0}"
            pb.environment()["PENACE_LAUNCH_TOKEN"] = token
            pb.environment()["PENACE_APP_SLUG"] = slug
            val process = pb.start()
            tokens.bind(token, process.pid())
            running[slug] = process
            val started = System.currentTimeMillis()
            process.onExit().thenRun {
                tokens.revoke(token)
                running.remove(slug)
                val seconds = (System.currentTimeMillis() - started) / 1000
                layout.installed(slug)?.let { layout.save(it.copy(last_played = started, play_seconds = it.play_seconds + seconds)) }
                scope.launch { refreshLibrary(quiet = true) }
            }
        } catch (e: Exception) {
            tokens.revoke(token)
            message = Words.text(if (smartAppControl) "launcher.launch.blocked_sac" else "launcher.launch.failed")
        }
    }

    fun updateThenLaunch(slug: String) {
        launchChoice = null
        val row = library.firstOrNull { it.item.app.slug == slug } ?: return
        val build = row.build ?: return
        install(slug, row.item.app.name, build)
        scope.launch {
            while (progress[slug]?.active == true) delay(500)
            if (progress[slug] == null) launch(slug, ask = false)
        }
    }

    /** 受信箱の新しいお知らせを通知に出す（設定がオンのとき）。最後に見た番号は inbox.last に置く。 */
    fun pollInbox(notify: (String, String) -> Unit) {
        if (!vault.settings.notifications) return
        val file = File(kit.launcherDir, "inbox.last")
        val last = runCatching { file.readText().trim().toLong() }.getOrDefault(-1)
        task({ FeatureApi(api).inbox(maxOf(last, 0)) }, quiet = true) { page ->
            // 初めての時は今ある分を通知せず、番号だけ覚える。
            if (last >= 0) page.items.filter { it.id > last }.sortedBy { it.id }.takeLast(3).forEach { notify(it.title, it.body.take(120)) }
            if (page.last_id > last) AtomicFile.write(file, page.last_id.toString().toByteArray())
        }
    }

    fun signOutLocal() {
        vault.invalidate(null)
        me = null
        library = library.filter { it.installed != null }
    }

    fun signedIn(next: Me) {
        me = next
        refreshLibrary()
        refreshHome()
    }

    fun saveIcon(
        url: String?,
        done: (ByteArray?) -> Unit,
    ) {
        if (url == null) return done(null)
        icons[url]?.let { return done(it) }
        task({ api.media(url) }, quiet = true) { bytes ->
            if (bytes != null) icons[url] = bytes
            done(bytes)
        }
    }

    fun json(value: LauncherSettings) = api.json.encodeToString(value)

    /** データの書き出しを「ダウンロード」フォルダに保存し、置いた場所を返す。 */
    fun saveExport(id: String): String {
        require(id.matches(Regex("[0-9a-f-]{36}")))
        val data = api.bytes("/v1/me/exports/$id/file")
        val dir = File(System.getProperty("user.home"), "Downloads").takeIf { it.isDirectory } ?: kit.home
        val file = File(dir, "penaceoc-data-${id.take(8)}.zip")
        AtomicFile.write(file, data)
        return file.path
    }
}

/** Windows の版（ビルド番号）。 */
object WindowsInfo {
    fun build(): Long? =
        runCatching {
            com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(
                com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE,
                "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion",
                "CurrentBuildNumber",
            ).toLong()
        }.getOrNull()
}
