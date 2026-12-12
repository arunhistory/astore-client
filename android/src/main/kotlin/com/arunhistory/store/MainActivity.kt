package com.arunhistory.store

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val app get() = application as StoreApplication
    val state = StoreUiState()
    private var pendingInstall: (() -> Unit)? = null
    private var accountGeneration = 0
    private var activeTasks = 0
    private var searchGeneration = 0
    private var lastDriven = -60_000L
    private var askedUpdateNotification = false
    private var drivenReady = false
    private var drivenFetching = false
    private var legalPrefetched = false
    private val legalFlow by lazy { LegalFlow(this, app.legal, app.api) }
    private val handledConsentJobs = mutableSetOf<java.util.UUID>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StoreTheme { StoreScreen(this) } }
        task({ app.driven.cachedHome() to app.driven.cachedConfig() }) {
            state.drivenHome = it.first
            state.drivenConfig = it.second ?: DrivenConfig()
            drivenReady = true
            refresh()
        }
        handle(intent)
        observeConsentJobs()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(60_000)
                    if (drivenReady) refreshDriven()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        StoreApplication.inForeground = true
        if (packageManager.canRequestPackageInstalls()) {
            pendingInstall?.invoke()
            pendingInstall = null
        }
        refreshAccount()
        if (drivenReady && android.os.SystemClock.elapsedRealtime() - lastDriven >= 60_000L) {
            refreshDriven()
        }
        SelfUpdates.schedule(this)
    }

    override fun onPause() {
        super.onPause()
    }

    fun <T> task(
        action: () -> T,
        done: (T) -> Unit = {},
    ) {
        lifecycleScope.launch {
            activeTasks++
            state.busy = true
            state.error = ""
            try {
                val result = withContext(Dispatchers.IO) { action() }
                done(result)
            } catch (e: ApiException) {
                state.error = e.message ?: "通信に失敗しました"
                if (e.code == "consent_required") requestConsent()
                if (e.status == 401) {
                    state.me = null
                    state.library = emptyList()
                    legalFlow.clearConsent()
                }
            } catch (e: Exception) {
                state.error = "処理に失敗しました。通信と設定を確認してください。"
            } finally {
                activeTasks--
                state.busy = activeTasks > 0
            }
        }
    }

    fun refreshDriven() {
        if (drivenFetching) return
        drivenFetching = true
        lastDriven = android.os.SystemClock.elapsedRealtime()
        lifecycleScope.launch {
            try {
                val (home, config) =
                    withContext(Dispatchers.IO) {
                        app.driven.home() to app.driven.config()
                    }
                state.drivenHome = DrivenPolicy.home(home, state.drivenHome)
                state.drivenConfig = config
            } finally {
                drivenFetching = false
            }
        }
    }

    fun refresh() {
        refreshDriven()
        task({ app.api.get<Config>("/v1/config") }) {
            state.config = it
            if (!legalPrefetched) {
                legalPrefetched = true
                lifecycleScope.launch(Dispatchers.IO) { app.legal.prefetchAll() }
            }
            task({ app.api.get<Items<Genre>>("/v1/genres").items }) { genres ->
                state.genres = genres
            }
        }
    }

    fun sectionSearch(more: HomeMore) {
        if (!more.valid()) return
        state.query = ""
        state.genre = more.genre.orEmpty()
        state.sort = more.sort.orEmpty()
        state.free = false
        state.featuredOnly = more.list == "featured"
        state.results = emptyList()
        state.cursor = null
        state.screen = Screen.SEARCH
        search(resetFeatured = false)
    }

    fun refreshAccount() {
        val generation = ++accountGeneration
        task({
            val me =
                if (app.vault.token() == null) {
                    null
                } else {
                    try {
                        app.api.get<Me>("/v1/me")
                    } catch (e: ApiException) {
                        if (e.status != 401) throw e
                        null
                    }
                }
            val library = if (me == null) emptyList() else loadLibrary(this, app.api)
            val own = Packages.installed(this, packageName)
            val latest = runCatching { app.api.get<StoreBuild>("/v1/store-app") }.getOrNull()
            AccountData(
                me,
                library,
                latest?.takeIf { own != null && StorePolicy.selfUpdate(own, it) },
                app.vault.setting("auto_update", true),
                app.vault.setting("notifications", true),
            )
        }) {
            if (generation != accountGeneration) return@task
            if (state.me?.id != it.me?.id) legalFlow.clearConsent()
            state.me = it.me
            legalFlow.accountChanged()
            state.library = it.library
            state.selfUpdate = it.self
            if (it.self != null && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED &&
                !askedUpdateNotification
            ) {
                askedUpdateNotification = true
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
            }
            state.auto = it.auto
            state.notifications = it.notifications
            checkConsentJobs()
        }
    }

    fun search(
        more: Boolean = false,
        resetFeatured: Boolean = true,
    ) {
        if (resetFeatured) state.featuredOnly = false
        val featured = state.featuredOnly
        val query = mutableMapOf<String, String>()
        if (state.query.isNotEmpty()) query["q"] = state.query
        if (state.sort.isNotEmpty()) query["sort"] = state.sort
        if (state.genre.isNotEmpty()) query["genre"] = state.genre
        if (state.free) query["price"] = "free"
        if (more) state.cursor?.let { query["cursor"] = it }
        val generation = ++searchGeneration
        task({
            if (featured) app.api.homeMore(HomeMore("featured")) else app.api.apps(query)
        }) {
            if (generation != searchGeneration) return@task
            state.results = if (more) state.results + it.items else it.items
            state.cursor = it.next_cursor
        }
    }

    fun detail(slug: String) {
        task({
            val detail = app.api.detail(slug)
            val build = detail.builds.firstOrNull { it.platform == "android" }
            val owned = detail.products.any { it.owned && "android" in it.platforms }
            LibraryEntry(
                detail,
                build,
                StorePolicy.state(
                    owned,
                    build,
                    Packages.installed(this, detail.android_package),
                ),
            )
        }) {
            state.detail = it
            state.screen = Screen.DETAIL
        }
    }

    fun primary(entry: LibraryEntry) {
        when (entry.state) {
            AppState.ACQUIRE -> {
                if (state.me == null) {
                    state.screen = Screen.LOGIN
                    return
                }
                val product =
                    entry.detail.products.firstOrNull {
                        it.kind == "free" && "android" in it.platforms
                    } ?: return
                task({ app.api.acquire(product.id) }) {
                    detail(entry.detail.slug)
                    refreshAccount()
                }
            }
            AppState.INSTALL, AppState.UPDATE ->
                permissionThen {
                    task({ enqueueUpdate(this, entry) }) { state.screen = Screen.DOWNLOADS }
                }
            AppState.OPEN -> {
                val pkg = entry.detail.android_package ?: return
                packageManager.getLaunchIntentForPackage(pkg)?.let(::startActivity)
            }
            else -> Unit
        }
    }

    fun updateAll() =
        permissionThen {
            val updates = state.library.filter { it.state == AppState.UPDATE }
            task({ updates.forEach { enqueueUpdate(this, it) } }) {
                state.screen = Screen.DOWNLOADS
            }
        }

    fun updateSelf() {
        permissionThen {
            SelfUpdates.schedule(this)
        }
    }

    private fun permissionThen(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 && state.notifications &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
        if (packageManager.canRequestPackageInstalls()) {
            action()
        } else {
            pendingInstall = action
            state.screen = Screen.PERMISSION
        }
    }

    fun installSettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
    }

    fun share(slug: String) {
        require(slug.matches(Regex("[a-z0-9-]+")))
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "$STORE_ORIGIN/apps/$slug")
            }
        startActivity(Intent.createChooser(intent, "共有"))
    }

    fun login() {
        task({ app.vault.begin() }) {
            val path = "/app-login?state=${it.state}&challenge=${it.challenge}"
            openWeb(path)
        }
    }

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra("downloads", false) == true) {
            state.screen = Screen.DOWNLOADS
        }
        val uri = intent?.data ?: return
        intent.data = null
        if (uri.scheme != "astore") return
        if (uri.host == "app" && uri.pathSegments.size == 1 &&
            uri.query == null && uri.fragment == null
        ) {
            val slug = uri.pathSegments.single()
            if (slug.matches(Regex("[a-z0-9-]+"))) detail(slug)
            return
        }
        if (uri.host != "login") return
        task({
            val (callback, attempt) = app.vault.consume(uri.toString())
            if (callback is Callback.Code && attempt != null) {
                val device =
                    Device(
                        app.vault.installId(),
                        Build.MODEL,
                        Build.MODEL,
                        Build.VERSION.RELEASE,
                    )
                val token = app.api.exchange(TokenRequest(callback.code, attempt.verifier, device))
                app.vault.saveToken(token.token)
                token.me
            } else {
                null
            }
        }) {
            if (it != null) {
                state.me = it
                state.screen = Screen.HOME
                refreshAccount()
            }
        }
    }

    fun logout() {
        accountGeneration++
        state.me = null
        legalFlow.clearConsent()
        state.detail = null
        pendingInstall = null
        task({ runCatching { app.api.logout() }.getOrNull() }) {
            state.me = null
            state.library = emptyList()
            state.screen = Screen.HOME
        }
    }

    fun setting(
        key: String,
        value: Boolean,
    ) {
        task({ app.vault.set(key, value) }) {
            if (key == "auto_update") state.auto = value
            if (key == "notifications") {
                state.notifications = value
                if (value && Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
                }
            }
        }
    }

    fun openLegal(kind: String) = legalFlow.openLegal(kind)

    fun openPath(path: String) = LegalRouter.open(path, ::openLegal, ::openWeb)

    fun retryLegal() = legalFlow.retryLegal()

    fun back() = legalFlow.back()

    fun openConsent() = legalFlow.openConsent()

    fun checkConsent(kind: String, checked: Boolean) = legalFlow.check(kind, checked)

    fun submitConsent() {
        if (!state.consent.canSubmit || state.consentBusy) return
        accountGeneration++
        legalFlow.submit()
    }

    private fun requestConsent() {
        val id = state.me?.id ?: return
        if (state.me?.consent_required?.any { it in LegalKinds.names } == true) {
            openConsent()
            return
        }
        val generation = ++accountGeneration
        lifecycleScope.launch {
            val me = withContext(Dispatchers.IO) {
                runCatching { app.api.get<Me>("/v1/me") }.getOrNull()
            }
            if (generation != accountGeneration || state.me?.id != id || me?.id != id) {
                return@launch
            }
            state.me = me
            openConsent()
        }
    }

    private fun observeConsentJobs() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WorkManager.getInstance(this@MainActivity)
                    .getWorkInfosForUniqueWorkFlow(DownloadJobs.CHAIN).collect { jobs ->
                        handleConsentJobs(jobs)
                    }
            }
        }
    }

    private fun checkConsentJobs() {
        if (state.me == null) return
        lifecycleScope.launch {
            val jobs = withContext(Dispatchers.IO) {
                WorkManager.getInstance(this@MainActivity)
                    .getWorkInfosForUniqueWork(DownloadJobs.CHAIN).get()
            }
            handleConsentJobs(jobs)
        }
    }

    private suspend fun handleConsentJobs(jobs: List<androidx.work.WorkInfo>) {
        val owner = state.me?.id ?: return
        val blocked = withContext(Dispatchers.IO) {
            val fingerprint = DownloadJobs.sessionFingerprint(this@MainActivity)
            jobs.filter {
                it.state.isFinished &&
                    it.outputData.getBoolean("consent_required", false) &&
                    DownloadJobs.belongsToSession(this@MainActivity, it.id, fingerprint)
            }
        }
        if (state.me?.id == owner && blocked.any { it.id !in handledConsentJobs }) {
            handledConsentJobs.addAll(blocked.map { it.id })
            requestConsent()
        }
    }

    fun openAnnouncement(value: String) {
        val base = java.net.URI(STORE_ORIGIN)
        val uri = runCatching { base.resolve(value) }.getOrNull() ?: return
        if (uri.scheme == base.scheme && uri.host == base.host &&
            uri.port == base.port && uri.userInfo == null
        ) {
            openPath(uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "") +
                (uri.rawFragment?.let { "#$it" } ?: ""))
        }
    }

    fun openWeb(path: String) {
        require(path.startsWith("/") && !path.startsWith("//") && !path.contains('\\'))
        CustomTabsIntent.Builder().build().launchUrl(this, Uri.parse(STORE_ORIGIN + path))
    }
}

private data class HomeData(
    val config: Config,
    val featured: Featured,
    val popular: List<AppSummary>,
    val genres: List<Genre>,
    val notice: Notice?,
)

private data class AccountData(
    val me: Me?,
    val library: List<LibraryEntry>,
    val self: StoreBuild?,
    val auto: Boolean,
    val notifications: Boolean,
)

enum class Screen { HOME, SEARCH, DETAIL, LIBRARY, DOWNLOADS, LOGIN, SETTINGS, PERMISSION, LEGAL, CONSENT }

class StoreUiState {
    var screen by mutableStateOf(Screen.HOME)
    var config by mutableStateOf<Config?>(null)
    var drivenHome by mutableStateOf<DrivenHome?>(null)
    var drivenConfig by mutableStateOf(DrivenConfig())

    fun text(key: String): String = DrivenPolicy.text(drivenConfig, key).orEmpty()

    var featured by mutableStateOf(Featured(emptyList(), emptyList()))
    var popular by mutableStateOf<List<AppSummary>>(emptyList())
    var genres by mutableStateOf<List<Genre>>(emptyList())
    var notice by mutableStateOf<Notice?>(null)
    var results by mutableStateOf<List<AppSummary>>(emptyList())
    var cursor by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var genre by mutableStateOf("")
    var free by mutableStateOf(false)
    var sort by mutableStateOf("new")
    var featuredOnly by mutableStateOf(false)
    var detail by mutableStateOf<LibraryEntry?>(null)
    var me by mutableStateOf<Me?>(null)
    var library by mutableStateOf<List<LibraryEntry>>(emptyList())
    var selfUpdate by mutableStateOf<StoreBuild?>(null)
    var auto by mutableStateOf(true)
    var notifications by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")
    var legalKind by mutableStateOf("terms")
    var legalBack by mutableStateOf(Screen.SETTINGS)
    var legalView by mutableStateOf<LegalView?>(null)
    var legalOffline by mutableStateOf(false)
    var consentBack by mutableStateOf(Screen.HOME)
    var consent by mutableStateOf(ConsentModel())
    var consentBusy by mutableStateOf(false)
    var legalMessage by mutableStateOf("")
}
