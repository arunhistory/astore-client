package com.arunhistory.penace.launcher

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.arunhistory.penace.shared.Words
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.awt.Dimension

/** 起動の引数：--background（Windows と一緒に起動）・--launch <slug>（ショートカット）・penaceoc://…（リンク）。 */
data class LaunchArgs(val background: Boolean, val launch: String?, val link: String?) {
    companion object {
        fun parse(args: Array<String>): LaunchArgs {
            var background = false
            var launch: String? = null
            var link: String? = null
            var i = 0
            while (i < args.size) {
                when {
                    args[i] == "--background" -> background = true
                    args[i] == "--launch" && i + 1 < args.size -> launch = args[++i].takeIf { it.matches(Regex("[a-z0-9-]{1,64}")) }
                    args[i].startsWith("penaceoc://") -> link = args[i].takeIf { DeepLink.parse(it) != null }
                }
                i++
            }
            return LaunchArgs(background, launch, link)
        }
    }
}

/** ソフトからの呼び出しをランチャーのセッションでサーバーへ中継する（20 §9.4）。 */
class Backend(private val store: Store) : ServiceBackend {
    var onOpen: (String?) -> Unit = {}

    override fun signedIn() = store.vault.token() != null

    override fun enabled() = store.config?.services?.enabled != false

    override fun accountToken(
        slug: String,
        scope: String,
    ): String =
        store.api.call(
            "/v1/services/token",
            body =
                buildJsonObject {
                    put("audience", slug)
                    put("scope", scope)
                }.toString(),
            retryTransient = false,
            app = slug,
        )

    override fun license(slug: String): String? =
        try {
            store.api.call(
                "/v1/services/license",
                body = buildJsonObject { put("package", slug) }.toString(),
                retryTransient = false,
                app = slug,
            )
        } catch (e: ApiException) {
            if (e.status == 403 || e.code == "not_entitled") null else throw e
        }

    override fun checkUpdate(slug: String): String {
        val detail = store.api.get<AppDetail>("/v1/apps/$slug")
        val build = detail.builds.firstOrNull { it.platform == "windows" }
        val installed = store.layout.installed(slug)?.version_code ?: 0
        return UpdateCheck.json(installed, build?.files?.mapNotNull { it.version_code }?.maxOrNull(), build?.min_supported_version_code)
    }

    override fun keys(): String? = runCatching { store.api.call("/v1/services/keys", authenticated = false) }.getOrNull()

    override fun post(
        path: String,
        body: String,
        slug: String,
    ): String = store.api.call(path, body = body, retryTransient = false, app = slug)

    override fun get(
        path: String,
        slug: String,
        query: Map<String, String>,
    ): String = store.api.call(path, query, app = slug)

    override fun crash(
        slug: String,
        body: String,
    ) {
        // ソフトが送った中身のうち、どのソフト・どの端末かはランチャーが決める（偽れない）。
        val input = runCatching { store.api.json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject }.getOrNull() ?: return
        val fixed =
            kotlinx.serialization.json.JsonObject(
                input +
                    mapOf(
                        "slug" to kotlinx.serialization.json.JsonPrimitive(slug),
                        "platform" to kotlinx.serialization.json.JsonPrimitive("windows"),
                        "version" to kotlinx.serialization.json.JsonPrimitive(store.layout.installed(slug)?.version_code ?: 0),
                    ),
            )
        store.api.call("/v1/crash-reports", body = fixed.toString(), retryTransient = false, app = slug)
    }

    override fun launchFromOther(slug: String) {
        store.scope.launchOnUi { store.launch(slug) }
    }

    override fun open(link: String?) {
        store.scope.launchOnUi { onOpen(link) }
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchOnUi(block: () -> Unit) {
    launch { block() }
}

fun main(args: Array<String>) {
    val parsed = LaunchArgs.parse(args)
    val kit = PlatformKit.create()
    // 2 つ目のランチャーは立ち上げず、1 つ目に頼む（20 §3.6）。
    if (!kit.single.acquire()) {
        val body =
            when {
                parsed.launch != null -> """{"slug":"${parsed.launch}"}"""
                parsed.link != null -> buildJsonObject { put("link", parsed.link) }.toString()
                else -> """{"show":true}"""
            }
        LocalServices.forward(kit.launcherDir, body)
        return
    }
    val vault = Vault(kit)
    Words.language = vault.settings.language
    val api = StoreApi(vault)
    val store = Store(kit, vault, api, AuthApi(api, vault), ReleaseTrust(api, kit.launcherDir))
    val backend = Backend(store)
    val services = LocalServices(backend, store.tokens, kit.launcherDir)
    services.start()
    store.services = services
    store.start()
    if (vault.settings.openOnStart == "library") store.screen = Screen.LIBRARY

    fun follow(link: String?) {
        when (val target = link?.let(DeepLink::parse)) {
            is DeepLink.App -> store.go(Screen.DETAIL, target.slug)
            DeepLink.Library -> store.screen = Screen.LIBRARY
            null -> Unit
        }
    }
    follow(parsed.link)
    // 手元の確認用（Linux の開発だけ）：最初に開く画面。
    if (PlatformKit.dev) {
        when (val open = System.getProperty("penace.dev.open")) {
            null -> Unit
            "library" -> store.screen = Screen.LIBRARY
            "account" -> store.screen = Screen.ACCOUNT
            "settings" -> store.screen = Screen.SETTINGS
            "inbox" -> store.screen = Screen.INBOX
            "search" -> store.screen = Screen.SEARCH
            else -> if (open.startsWith("detail:")) store.go(Screen.DETAIL, open.removePrefix("detail:"))
        }
    }
    parsed.launch?.let { store.scope.launchOnUi { store.launch(it) } }

    application {
        var visible by remember { mutableStateOf(!parsed.background || parsed.link != null) }
        backend.onOpen = { link ->
            visible = true
            follow(link)
        }
        val state = rememberWindowState(size = DpSize(1180.dp, 760.dp))
        val tray = rememberTrayState()
        LaunchedEffect(Unit) {
            while (true) {
                store.pollInbox { title, body -> tray.sendNotification(Notification(title, body)) }
                delay(1_800_000)
            }
        }
        if (PlatformKit.isWindows || System.getProperty("penace.dev.tray") == "1") {
            Tray(
                state = tray,
                icon = TrayIcon,
                tooltip = "PenACE.oc",
                onAction = { visible = true },
                menu = {
                    Item(t("launcher.tray.open"), onClick = { visible = true })
                    Item(t("launcher.tray.library"), onClick = {
                        visible = true
                        store.screen = Screen.LIBRARY
                    })
                    Separator()
                    Item(t("launcher.tray.quit"), onClick = {
                        services.stop()
                        exitApplication()
                    })
                },
            )
        }
        Window(
            onCloseRequest = {
                // 画面を閉じても裏の起動は続く（通知領域の「終了」で終わる。20 §3.10）。
                if (PlatformKit.isWindows) {
                    visible = false
                } else {
                    services.stop()
                    exitApplication()
                }
            },
            visible = visible,
            title = "PenACE.oc",
            state = state,
            icon = TrayIcon,
        ) {
            window.minimumSize = Dimension(960, 600)
            Shell(store)
        }
    }
}

/** ストアのアイコン（通知領域と窓）。 */
val TrayIcon: androidx.compose.ui.graphics.painter.Painter by lazy {
    val bytes = LaunchArgs::class.java.getResourceAsStream("/penace/icon.png")!!.use { it.readBytes() }
    androidx.compose.ui.graphics.painter.BitmapPainter(decode(bytes)!!)
}
