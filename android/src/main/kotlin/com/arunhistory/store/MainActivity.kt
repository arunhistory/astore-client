package com.arunhistory.store

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val app get() = application as StoreApplication
    val state = StoreUiState()
    val authFlow by lazy { NativeAuthFlow(this, app.nativeAuth, app.legal) }
    private var pendingInstall: (() -> Unit)? = null
    private var accountGeneration = 0
    private var ageGeneration = 0
    private var activeTasks = 0
    private var searchGeneration = 0
    private var lastDriven = -60_000L
    private var askedUpdateNotification = false
    private var drivenReady = false
    private var drivenFetching = false
    private val guideListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PlayProtectGuide.PENDING || key == PlayProtectGuide.SEEN) {
                refreshPlayProtectGuide()
            }
        }
    private var legalPrefetched = false
    private val legalFlow by lazy { LegalFlow(this, app.legal, app.api) }
    private val consentJobs by lazy { ConsentJobsObserver(this, ::requestConsent, ::requestProfile, ::requestEmail) }

    private val installs by lazy { InstallObserver(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 上の時計・電池の帯を透明にし、明るい画面・暗い画面に合わせて文字の色を変える。
        enableEdgeToEdge()
        setContent { StoreTheme { StoreScreen(this) } }
        task({ app.driven.cachedHome() to app.driven.cachedConfig() }) {
            state.drivenHome = it.first
            state.drivenConfig = it.second ?: DrivenConfig()
            drivenReady = true
            refresh()
        }
        handle(intent)
        consentJobs.observe()
        installs.observe()
        lifecycleScope.launch {
            app.vault.invalidations.collect { count ->
                if (count > 0 && withContext(Dispatchers.IO) { app.vault.token() == null }) {
                    requireLogin()
                }
            }
        }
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
        InboxJobs.now(this)
        StoreApplication.inForeground = true
        DownloadJobs.prefs(this).registerOnSharedPreferenceChangeListener(guideListener)
        refreshPlayProtectGuide()
        task({
            app.vault.deviceKey()
            app.nativeAuth.refreshIfDue()
        }) {
            if (packageManager.canRequestPackageInstalls()) {
                pendingInstall?.invoke()
                pendingInstall = null
            }
            refreshAccount()
        }
        if (drivenReady && android.os.SystemClock.elapsedRealtime() - lastDriven >= 60_000L) {
            refreshDriven()
        }
        SelfUpdates.schedule(this)
    }

    override fun onPause() {
        DownloadJobs.prefs(this).unregisterOnSharedPreferenceChangeListener(guideListener)
        super.onPause()
    }

    private fun refreshPlayProtectGuide() {
        val prefs = DownloadJobs.prefs(this)
        state.playProtectGuide =
            PlayProtectGuide.shouldShow(
                prefs.getLong(PlayProtectGuide.PENDING, 0L) != 0L,
                prefs.getString(PlayProtectGuide.SEEN, null),
            )
    }

    fun acknowledgePlayProtectGuide(suppress: Boolean) {
        val prefs = DownloadJobs.prefs(this)
        val saved =
            prefs.edit()
                .putString(PlayProtectGuide.SEEN, PlayProtectGuide.afterAcknowledgement(suppress))
                .remove(PlayProtectGuide.PENDING)
                .commit()
        if (saved) {
            state.playProtectGuide = false
            getSystemService(android.app.NotificationManager::class.java).cancel(203)
        } else {
            state.error = "確認を保存できませんでした。もう一度お試しください。"
        }
    }

    fun <T> task(
        action: () -> T,
        failed: ((ApiException) -> Boolean)? = null,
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
                if (failed?.invoke(e) == true) return@launch
                state.error = e.message ?: "通信に失敗しました"
                if (e.code == "consent_required") requestConsent()
                if (ProfileRequired.matches(e.code)) requestProfile()
                if (e.code == "email_unverified") requestEmail()
                if (e.status == 401 && e.code != "token_rotated" &&
                    withContext(Dispatchers.IO) { app.vault.token() == null }
                ) {
                    requireLogin()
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
                servicesEnabled(this@MainActivity, config.services.enabled)
                refreshAgePopular()
            } finally {
                drivenFetching = false
            }
        }
    }

    private fun clearAgePopular() {
        ageGeneration++
        state.agePopular = emptyMap()
    }

    private fun refreshAgePopular() {
        val owner =
            state.me?.id ?: run {
                clearAgePopular()
                return
            }
        val sections = state.drivenHome?.sections.orEmpty().filter { it.kind == "age_popular" }
        if (sections.isEmpty()) {
            clearAgePopular()
            return
        }
        val generation = ++ageGeneration
        lifecycleScope.launch {
            val shelves =
                withContext(Dispatchers.IO) {
                    val byLimit =
                        sections.map { it.limit }.distinct().associateWith { limit ->
                            runCatching { app.api.agePopular(limit) }.getOrDefault(emptyList())
                        }
                    sections.associate { it.id to byLimit[it.limit].orEmpty() }
                }
            if (generation == ageGeneration && state.me?.id == owner) {
                state.agePopular = shelves
            }
        }
    }

    private fun requestProfile() {
        if (state.me == null) return
        state.error = ProfileRequired.MESSAGE
        authFlow.openProfile()
    }

    private fun requestEmail() {
        if (state.me != null) authFlow.openEmail()
    }

    fun signedIn(
        me: Me,
        signup: Boolean = false,
    ) {
        accountGeneration++
        clearAgePopular()
        legalFlow.clearConsent()
        state.me = me
        state.library = emptyList()
        runCatching { PushService.apply(this, PushPolicy.mode(inboxAlways()), true) }
        when (AuthPolicy.signedInScreen(me, signup)) {
            Screen.CODE -> authFlow.openEmail(sent = true)
            Screen.PROFILE -> authFlow.openProfile()
            else -> state.screen = Screen.HOME
        }
        refreshAccount()
    }

    fun requireLogin() {
        accountGeneration++
        clearAgePopular()
        legalFlow.clearConsent()
        state.me = null
        state.library = emptyList()
        state.detail = null
        pendingInstall = null
        authFlow.clear()
        state.screen = Screen.LOGIN
        state.error = "ログインし直してください"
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
        if (state.screen == Screen.CONSENT && state.consentBusy) return
        val generation = ++accountGeneration
        task({
            val me =
                if (app.vault.token() == null) {
                    null
                } else {
                    try {
                        app.api.get<Me>("/v1/me")
                    } catch (e: ApiException) {
                        if (e.status != 401 || e.code == "token_rotated") throw e
                        null
                    }
                }
            val library = if (me == null) emptyList() else loadLibrary(this, app.api)
            val own = Packages.installed(this, packageName)
            val latest = runCatching { app.api.get<StoreBuild>("/v1/store-app") }.getOrNull()
            AccountData(
                me,
                library,
                latest?.takeIf { SelfUpdatePolicy.offered(own, it, app.releaseTrust.pending) },
                app.vault.setting("auto_update", true),
                app.vault.setting("notifications", true),
            )
        }) {
            if (generation != accountGeneration) return@task
            if (state.me?.id != it.me?.id) {
                legalFlow.clearConsent()
                clearAgePopular()
            }
            state.me = it.me
            refreshAgePopular()
            legalFlow.accountChanged()
            state.library = it.library
            // 通信を待つ間に終わったインストールを取りこぼさない。
            installs.recheck()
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
            consentJobs.check()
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
            val owned = InstallSync.owned(detail)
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
            if (state.installNotice?.packageName != it.detail.android_package) state.installNotice = null
            state.detail = it
            state.screen = Screen.DETAIL
            installs.recheck()
        }
    }

    fun loadPreregistration(
        slug: String,
        done: (String?) -> Unit,
    ) {
        val owner = state.me?.id ?: return
        task({ app.api.preregistrations().items.firstOrNull { it.app.slug == slug }?.android_action }) {
            if (state.me?.id == owner) done(it)
        }
    }

    fun savePreregistration(
        slug: String,
        choice: PreregistrationChoice?,
        done: () -> Unit,
    ) {
        if (state.me == null) {
            requireLogin()
            return
        }
        val owner = state.me?.id ?: return
        task({ app.api.preregistration(slug, choice) }) {
            if (state.me?.id == owner) done()
        }
    }

    fun loadPreregistrations(done: (List<PreregistrationItem>) -> Unit) {
        val owner = state.me?.id ?: return
        task({ app.api.preregistrations().items }) {
            if (state.me?.id == owner) done(it)
        }
    }

    fun primary(
        entry: LibraryEntry,
        ageAck: Boolean = false,
        adultAttest: Boolean = false,
    ) {
        when (entry.state) {
            AppState.ACQUIRE -> {
                if (state.me == null) {
                    state.screen = Screen.LOGIN
                    return
                }
                if (!SupportPolicy.allowed(state.me?.status, StoreAction.ACQUIRE)) {
                    state.error = getString(R.string.suspended_lead)
                    return
                }
                val product =
                    entry.detail.products.firstOrNull {
                        it.kind == "free" && "android" in it.platforms
                    } ?: return
                task({ app.api.acquire(product.id, ageAck, adultAttest) }) {
                    detail(entry.detail.slug)
                    refreshAccount()
                }
            }
            AppState.INSTALL, AppState.UPDATE ->
                permissionThen {
                    state.installNotice = null
                    task({ enqueueUpdate(this, entry) }) {}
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
            task({ updates.forEach { enqueueUpdate(this, it) } }) {}
        }

    fun updateSelf() {
        permissionThen {
            task({ SelfUpdates.start(app) }) { reason -> if (reason != null) state.error = reason }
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

    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra("downloads", false) == true) {
            state.screen = Screen.LIBRARY
        }
        // 24 §6.2：PenACE サービスの purchase からの購入画面（ストアアプリ自身の PendingIntent だけが付ける）。
        val buySlug = intent?.getStringExtra("purchase_slug")
        val buySku = intent?.getStringExtra("purchase_sku")
        if (buySlug != null && buySku != null && buySlug.matches(Regex("[a-z0-9-]+")) && buySku.matches(Regex("[a-z0-9_.-]{1,64}"))) {
            intent.removeExtra("purchase_slug")
            intent.removeExtra("purchase_sku")
            state.purchaseSku = buySku
            if (state.me == null) state.screen = Screen.LOGIN else detail(buySlug)
            return
        }
        val uri = intent?.data ?: return
        intent.data = null
        // 20 §12：SDK の PenaceSupport.openInquiry から（astore://support/<slug>?version=<版>）。
        if (uri.scheme == "astore" && uri.host == "support" && uri.pathSegments.size == 1 && uri.fragment == null) {
            val slug = uri.pathSegments.single()
            val version = uri.getQueryParameter("version").orEmpty()
            if (slug.matches(Regex("[a-z0-9-]{1,64}")) && version.length in 1..40 && uri.queryParameterNames == setOf("version")) {
                state.inquiry = slug to version
                if (state.me == null) state.screen = Screen.LOGIN
            }
            return
        }
        if (uri.scheme == "astore" && uri.host == "login" && uri.path.isNullOrEmpty() && uri.query == null && uri.fragment == null) {
            if (state.me == null) state.screen = Screen.LOGIN
            return
        }
        if (uri.scheme == "astore" && uri.host == "app" && uri.pathSegments.size == 1 &&
            uri.query == null && uri.fragment == null
        ) {
            val slug = uri.pathSegments.single()
            if (slug.matches(Regex("[a-z0-9-]+"))) detail(slug)
        }
    }

    fun logout() {
        runCatching { PushService.apply(this, InboxMode.EVERY_3_HOURS, false) }
        accountGeneration++
        state.me = null
        clearAgePopular()
        legalFlow.clearConsent()
        state.detail = null
        pendingInstall = null
        task({ runCatching { app.nativeAuth.logout() }.getOrNull() }) {
            state.me = null
            state.library = emptyList()
            state.screen = Screen.HOME
        }
    }

    fun wifiOnly(): Boolean = app.vault.setting("wifi_only", true)

    fun inboxAlways(): Boolean = app.vault.setting("inbox_always", false)

    // 20 §6.4：「常に」を選んだら前面サービスを始め、電池の最適化を外す画面へ案内する。
    fun setInboxAlways(value: Boolean) {
        task({ app.vault.set("inbox_always", value) }) {
            PushService.apply(this, PushPolicy.mode(value), state.me != null)
            if (value) {
                runCatching {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                }
            }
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

    fun back() {
        if (authFlow.busy) return
        when (state.screen) {
            in NativeAuthFlow.screens -> authFlow.back()
            Screen.LEGAL, Screen.CONSENT -> legalFlow.back()
            Screen.ACCOUNT ->
                if (state.accountEditor?.back() != true) {
                    state.inquiry = null
                    state.screen = Screen.SETTINGS
                }
            else -> state.screen = StoreNav.parent(state.screen, state.tab)
        }
    }

    /** アカウントのページを開く（ポップアップにしない）。ログインしていなければログインへ。 */
    internal fun openAccount(page: AccountPage = AccountPage.MENU) {
        if (state.me == null) {
            state.screen = Screen.LOGIN
            return
        }
        val editor = state.accountEditor
        if (editor != null && state.screen == Screen.ACCOUNT) editor.go(page) else state.accountPage = page
        state.screen = Screen.ACCOUNT
    }

    fun openConsent() = legalFlow.openConsent()

    fun retryConsent() = legalFlow.retryConsent()

    fun checkConsent(
        kind: String,
        checked: Boolean,
    ) = legalFlow.check(kind, checked)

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
            val me =
                withContext(Dispatchers.IO) {
                    runCatching { app.api.get<Me>("/v1/me") }.getOrNull()
                }
            if (generation != accountGeneration || state.me?.id != id || me?.id != id) {
                return@launch
            }
            state.me = me
            openConsent()
        }
    }

    fun openAnnouncement(value: String) {
        val base = java.net.URI(STORE_ORIGIN)
        val uri = runCatching { base.resolve(value) }.getOrNull() ?: return
        if (uri.scheme == base.scheme && uri.host == base.host &&
            uri.port == base.port && uri.userInfo == null
        ) {
            val path = uri.rawPath.ifEmpty { "/" }
            if (!path.startsWith("//") && !path.contains('\\')) {
                openPath(
                    path + (uri.rawQuery?.let { "?$it" } ?: "") +
                        (uri.rawFragment?.let { "#$it" } ?: ""),
                )
            }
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
