package com.arunhistory.penace.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// ---- L01 ホーム ----

@Composable
fun HomeScreen(store: Store) {
    LaunchedEffect(Unit) { if (store.home.isEmpty()) store.refreshHome() }
    if (store.home.isEmpty()) {
        Note(t("launcher.home.empty"))
        return
    }
    store.home.forEach { section ->
        when (section.kind) {
            "notice" -> {
                SectionTitle(section.title)
                section.items.forEach { item ->
                    val title = item["title"]?.toString()?.trim('"').orEmpty()
                    Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
            else -> {
                val apps = DrivenPolicy.apps(section).filter { "windows" in it.platforms }.take(section.limit)
                if (apps.isNotEmpty()) AppStrip(store, section.title, section.caption, apps)
            }
        }
    }
    if (store.agePopular.isNotEmpty()) AppStrip(store, t("launcher.home.age_popular"), null, store.agePopular)
}

@Composable
fun AppStrip(
    store: Store,
    title: String,
    caption: String?,
    apps: List<AppSummary>,
) {
    SectionTitle(title)
    if (!caption.isNullOrBlank()) Note(caption)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        apps.forEach { app -> AppTile(store, app) }
    }
}

@Composable
fun AppTile(
    store: Store,
    app: AppSummary,
) {
    Column(Modifier.width(132.dp).clip(RoundedCornerShape(12.dp)).clickable { store.go(Screen.DETAIL, app.slug) }.padding(4.dp)) {
        AppIcon(store, app.icon_url, app.name, 124.dp)
        Spacer(Modifier.height(6.dp))
        Text(app.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            priceText(app.is_free, app.price_from_jpy),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AppRow(
    store: Store,
    app: AppSummary,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { store.go(Screen.DETAIL, app.slug) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(store, app.icon_url, app.name, 56.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Note(listOf(app.genre, priceText(app.is_free, app.price_from_jpy)).filter { it.isNotBlank() }.joinToString(" · "))
        }
    }
}

// ---- L02 探す（Windows 版がある製品だけ） ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(store: Store) {
    var q by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf<String?>(null) }
    var genres by remember { mutableStateOf<List<Genre>>(emptyList()) }
    var results by remember { mutableStateOf<List<AppSummary>?>(null) }

    fun run() = store.search(q, genre) { results = it }
    LaunchedEffect(Unit) {
        store.genres { genres = it }
        run()
    }
    OutlinedTextField(
        q,
        { q = it.take(100) },
        Modifier.fillMaxWidth().onKeyEvent {
            if (it.type == KeyEventType.KeyUp && it.key == Key.Enter) {
                run()
                true
            } else {
                false
            }
        },
        placeholder = { Text(DrivenPolicy.text(store.config, "search.placeholder")) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
    )
    FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(genre == null, {
            genre = null
            run()
        }, { Text(t("launcher.search.all")) })
        genres.forEach { g ->
            FilterChip(genre == g.id, {
                genre = g.id
                run()
            }, { Text(g.name) })
        }
    }
    val list = results ?: return
    if (list.isEmpty()) Note(t("launcher.search.none"))
    list.forEach { AppRow(store, it) }
}

// ---- L03 製品の詳細 ----

@Composable
fun DetailScreen(store: Store) {
    val d = store.detail ?: return
    val build = store.windowsBuild(d)
    var ageAsk by remember(d.slug) { mutableStateOf(false) }
    var removeAsk by remember(d.slug) { mutableStateOf<InstalledApp?>(null) }
    var sendAsk by remember(d.slug) { mutableStateOf(false) }
    var wished by remember(d.slug) { mutableStateOf<Boolean?>(null) }
    val features = remember { FeatureApi(store.api) }
    LaunchedEffect(d.slug, store.me) {
        if (store.me != null) store.task({ features.wished(d.slug) }, quiet = true) { wished = it }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(store, d.icon_url, d.name, 96.dp)
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Note(
                listOf(
                    d.genre,
                    ageText(d.age_rating),
                    priceText(d.is_free, d.price_from_jpy),
                ).filter { it.isNotBlank() }.joinToString(" · "),
            )
            if (d.summary.isNotBlank()) {
                Text(
                    d.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    val row = store.library.firstOrNull { it.item.app.slug == d.slug }
    val installed = runCatching { store.layout.installed(d.slug) }.getOrNull()
    val owned = row != null && row.item.products.isNotEmpty()
    val p = store.progress[d.slug]
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            p?.active == true -> Unit
            d.status == "coming_soon" -> PreregisterButton(store, d, features)
            build == null -> Note(t("launcher.detail.no_windows"))
            store.me == null && installed == null ->
                Button(
                    onClick = { store.go(Screen.ACCOUNT) },
                ) { Text(t("launcher.detail.login_to_get")) }
            installed != null -> {
                val latest = build.files.firstOrNull { it.arch == "x64" }?.version_code
                if (latest != null && latest > installed.version_code) {
                    Button(onClick = { store.install(d.slug, d.name, build) }, enabled = !store.busy) { Text(t("launcher.action.update")) }
                    OutlinedButton(onClick = { store.launch(d.slug, ask = false) }) { Text(t("launcher.action.play")) }
                } else {
                    Button(onClick = { store.launch(d.slug) }) { Text(t("launcher.action.play")) }
                }
                OutlinedButton(onClick = { removeAsk = installed }) { Text(t("launcher.action.uninstall")) }
            }
            owned ->
                Button(
                    onClick = { store.install(d.slug, d.name, build) },
                    enabled = !store.busy,
                ) { Text(t("launcher.action.install")) }
            d.is_free ->
                Button(onClick = {
                    if (d.age_rating == "all") store.acquire(d, false) { store.install(d.slug, d.name, build) } else ageAsk = true
                }, enabled = !store.busy) {
                    Text(t("launcher.action.get"))
                }
            else ->
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                ) { Text(t("launcher.detail.purchase_soon", priceText(false, d.price_from_jpy))) }
        }
        if (store.me != null && wished != null && d.status == "published") {
            TextButton(onClick = {
                val next = wished != true
                store.task({ features.wish(d.slug, next) }) { wished = next }
            }) { Text(t(if (wished == true) "launcher.detail.wished" else "launcher.detail.wish")) }
        }
        if (store.me != null && "android" in d.platforms && d.status == "published") {
            TextButton(onClick = { sendAsk = true }) { Text(t("launcher.remote.send")) }
        }
    }
    p?.let {
        Spacer(Modifier.height(8.dp))
        ProgressLine(store, it)
    }
    if (store.smartAppControl && build != null) {
        Spacer(Modifier.height(8.dp))
        Note(t("launcher.sac.note"))
    }
    Screenshots(store, d)
    if (d.description_md.isNotBlank()) {
        SectionTitle(t("launcher.detail.about"))
        Text(d.description_md.replace(Regex("[*#]+ ?"), ""), style = MaterialTheme.typography.bodyMedium)
    }
    DataSafety(d)
    build?.let { b ->
        SectionTitle(t("launcher.detail.info"))
        Note(
            t("launcher.detail.version", b.version_name.orEmpty()) + "  ·  " + t("launcher.detail.size", displaySize(b.files.firstOrNull()?.size_bytes ?: 0)),
        )
    }
    d.changelog.firstOrNull { it.platform == "windows" }?.let { c ->
        SectionTitle(t("launcher.detail.whats_new"))
        Note(c.version_name + "  ·  " + dateText(c.released_at))
        Text(c.body, style = MaterialTheme.typography.bodyMedium)
    }
    ReviewsSection(store, d, features, owned)
    if (ageAsk) {
        var ok by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { ageAsk = false },
            title = { Text(t("launcher.age.title")) },
            text = {
                Column {
                    Text(t("launcher.age.body", ageText(d.age_rating)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(ok, { ok = it })
                        Text(t("launcher.age.ack"))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    ageAsk = false
                    store.acquire(d, true) { build?.let { store.install(d.slug, d.name, it) } }
                }, enabled = ok) { Text(t("launcher.action.get")) }
            },
            dismissButton = { TextButton(onClick = { ageAsk = false }) { Text(t("launcher.action.cancel")) } },
        )
    }
    removeAsk?.let { app ->
        AlertDialog(
            onDismissRequest = { removeAsk = null },
            title = { Text(t("launcher.uninstall.title", app.name)) },
            text = { Text(t("launcher.uninstall.body")) },
            confirmButton = {
                TextButton(onClick = {
                    removeAsk = null
                    store.uninstall(app)
                }) { Text(t("launcher.action.uninstall")) }
            },
            dismissButton = { TextButton(onClick = { removeAsk = null }) { Text(t("launcher.action.cancel")) } },
        )
    }
    if (sendAsk) SendToAndroid(store, d, features) { sendAsk = false }
}

fun ageText(rating: String): String =
    when (rating) {
        "12" -> t("launcher.age.12")
        "15" -> t("launcher.age.15")
        "18" -> t("launcher.age.18")
        else -> t("launcher.age.all")
    }

@Composable
private fun Screenshots(
    store: Store,
    d: AppDetail,
) {
    val shots =
        d.media.filter {
            it.kind == "screenshot" && (it.platform == null || it.platform == "windows")
        }.ifEmpty { d.media.filter { it.kind == "screenshot" } }
    if (shots.isEmpty()) return
    SectionTitle(t("launcher.detail.screenshots"))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        shots.take(10).forEach { m ->
            var image by remember(m.url) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(m.url) { store.saveIcon(m.url) { image = it?.let(::decode) } }
            image?.let { Image(it, null, Modifier.height(280.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) }
        }
    }
}

@Composable
private fun DataSafety(d: AppDetail) {
    val ds = d.data_safety ?: return
    val collects = (ds["collects"] as? kotlinx.serialization.json.JsonArray)?.map { it.toString().trim('"') }.orEmpty()
    val network = ds["network"]?.toString() == "true"
    val ads = ds["ads"]?.toString() == "true"
    SectionTitle(t("launcher.detail.data"))
    Note(
        listOf(
            if (collects.isEmpty() || collects == listOf("none")) {
                t(
                    "launcher.data.none",
                )
            } else {
                t(
                    "launcher.data.collects",
                    collects.joinToString("、") {
                        dataKind(it)
                    },
                )
            },
            t(if (network) "launcher.data.network" else "launcher.data.offline"),
            t(if (ads) "launcher.data.ads" else "launcher.data.no_ads"),
        ).joinToString("  ·  "),
    )
}

private fun dataKind(key: String): String =
    when (key) {
        "account_token" -> t("launcher.data.kind.account")
        "crash_reports" -> t("launcher.data.kind.crash")
        "game_services" -> t("launcher.data.kind.game")
        else -> t("launcher.data.kind.other")
    }

@Composable
private fun PreregisterButton(
    store: Store,
    d: AppDetail,
    features: FeatureApi,
) {
    var on by remember(d.slug) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(d.slug, store.me) {
        if (store.me != null) store.task({ features.preregistrations().any { it.app.slug == d.slug } }, quiet = true) { on = it }
    }
    if (store.me == null) {
        Button(onClick = { store.go(Screen.ACCOUNT) }) { Text(t("launcher.prereg.login")) }
        return
    }
    val value = on ?: return
    if (value) {
        OutlinedButton(onClick = {
            store.task({ features.preregister(d.slug, false, false) }) { on = false }
        }) { Text(t("launcher.prereg.cancel")) }
    } else {
        Button(onClick = {
            store.task({ features.preregister(d.slug, true, d.age_rating != "all") }) { on = true }
        }) { Text(t("launcher.prereg.register")) }
    }
    d.release_date_text?.let { Note(it) }
}

@Composable
private fun SendToAndroid(
    store: Store,
    d: AppDetail,
    features: FeatureApi,
    close: () -> Unit,
) {
    var devices by remember { mutableStateOf<List<AccountDevice>?>(null) }
    LaunchedEffect(Unit) {
        store.task({ features.devices().filter { it.platform == "android" && it.remote_install_enabled } }) { devices = it }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(t("launcher.remote.title", d.name)) },
        text = {
            Column {
                val list = devices
                when {
                    list == null -> Note(t("launcher.loading"))
                    list.isEmpty() -> Text(t("launcher.remote.none"))
                    else ->
                        list.forEach { dev ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    close()
                                    store.task({ features.sendToAndroid(d.slug, dev.id) }) { store.message = t("launcher.remote.sent") }
                                }.padding(vertical = 10.dp),
                            ) {
                                Lines(dev.model ?: dev.label, listOfNotNull(dev.os_version?.let { "Android $it" }).joinToString())
                            }
                        }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(t("launcher.action.close")) } },
    )
}

@Composable
private fun ReviewsSection(
    store: Store,
    d: AppDetail,
    features: FeatureApi,
    owned: Boolean,
) {
    var page by remember(d.slug) { mutableStateOf<ReviewPage?>(null) }
    var sort by remember(d.slug) { mutableStateOf("helpful") }
    var writing by remember(d.slug) { mutableStateOf(false) }
    var reporting by remember(d.slug) { mutableStateOf<Review?>(null) }

    fun load() = store.task({ features.reviews(d.slug, sort, null) }, quiet = true) { page = it }
    LaunchedEffect(d.slug, sort, store.me) { load() }
    SectionTitle(t("launcher.review.title"))
    val p = page ?: return
    val avg = ReviewPolicy.average(p.summary)
    Note(if (avg != null) t("launcher.review.average", avg, p.summary.count) else t("launcher.review.count", p.summary.count))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReviewPolicy.sorts.forEach { s -> FilterChip(sort == s, { sort = s }, { Text(t("launcher.review.sort.$s")) }) }
    }
    val mine = p.items.firstOrNull { it.mine }
    if (store.me != null && owned) {
        TextButton(onClick = { writing = !writing }) { Text(t(if (mine == null) "launcher.review.write" else "launcher.review.edit")) }
    }
    if (writing) {
        ReviewForm(store, d, features, mine) {
            writing = false
            load()
        }
    }
    p.items.forEach { r ->
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text("★".repeat(r.rating) + "☆".repeat(5 - r.rating) + "  " + r.author_name, style = MaterialTheme.typography.bodyMedium)
            Note(
                dateText(r.created_at) + (r.version_name?.let { "  ·  $it" } ?: "") + if (r.edited) "  ·  " + t("launcher.review.edited") else "",
            )
            if (r.body.isNotBlank()) Text(r.body, style = MaterialTheme.typography.bodyMedium)
            r.reply?.let { Note(t("launcher.review.reply", it.body)) }
            if (store.me != null && !r.mine) {
                Row {
                    TextButton(onClick = { store.task({ features.helpful(r.id, !r.voted) }) { load() } }) {
                        Text(t(if (r.voted) "launcher.review.helpful_on" else "launcher.review.helpful", r.helpful_count))
                    }
                    TextButton(onClick = { reporting = r }) { Text(t("launcher.review.report")) }
                }
            }
        }
    }
    reporting?.let { r ->
        var reason by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { reporting = null },
            title = { Text(t("launcher.review.report_title")) },
            text = {
                Column {
                    ReviewPolicy.reportReasons.forEach { k ->
                        Row(Modifier.clickable { reason = k }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(reason == k, { reason = k })
                            Text(t("launcher.review.reason.$k"))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = reason ?: return@TextButton
                    reporting = null
                    store.task({ features.report(r.id, chosen) }) { store.message = t("launcher.review.reported") }
                }, enabled = reason != null) { Text(t("launcher.review.report")) }
            },
            dismissButton = { TextButton(onClick = { reporting = null }) { Text(t("launcher.action.cancel")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewForm(
    store: Store,
    d: AppDetail,
    features: FeatureApi,
    mine: Review?,
    done: () -> Unit,
) {
    var rating by remember { mutableStateOf(mine?.rating ?: 0) }
    var body by remember { mutableStateOf(mine?.body.orEmpty()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..5).forEach {
                    n ->
                TextButton(onClick = { rating = n }) { Text(if (n <= rating) "★" else "☆", style = MaterialTheme.typography.headlineSmall) }
            }
        }
        OutlinedTextField(body, {
            body = it.take(ReviewPolicy.MAX_BODY)
        }, Modifier.fillMaxWidth().height(120.dp), label = { Text(t("launcher.review.body")) })
        Note(t("launcher.review.limit", body.length, ReviewPolicy.MAX_BODY))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                store.task({ features.saveReview(d.slug, rating, body.trim(), store.windowsBuild(d)?.version_name) }) { done() }
            }, enabled = ReviewPolicy.canSubmit(rating, body)) { Text(t("launcher.review.post")) }
            if (mine != null) {
                OutlinedButton(onClick = {
                    store.task({ features.removeReview(d.slug) }) { done() }
                }) { Text(t("launcher.review.delete")) }
            }
        }
    }
}
