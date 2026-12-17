package com.arunhistory.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
private fun AppIcon(
    name: String,
    slug: String,
    url: String?,
) {
    val colors =
        listOf(
            0xFFF5B700,
            0xFFFF7A59,
            0xFF39B37A,
            0xFF006CFB,
            0xFF7A5CFF,
            0xFFE0457B,
        )
    val index = slug.sumOf { it.code } % colors.size
    val color = Color(colors[index])
    Box(
        Modifier.size(56.dp).background(color, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1), color = if (index == 0) Color(0xFF15172B) else Color.White)
        url?.let(::imageUrl)?.let {
            AsyncImage(model = it, contentDescription = name, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun AppRow(
    activity: MainActivity,
    item: AppSummary,
) {
    Card(Modifier.fillMaxWidth().clickable { activity.detail(item.slug) }) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(item.name, item.slug, item.icon_url)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Text(item.summary, maxLines = 2)
                Text(if (item.is_free) "無料" else "有料")
            }
        }
    }
}

@Composable
fun HomeScreen(activity: MainActivity) {
    val state = activity.state
    state.drivenConfig.announcement?.let { announcement ->
        Card(Modifier.fillMaxWidth().clickable { activity.openAnnouncement(announcement.url) }) {
            Text(announcement.text, Modifier.padding(12.dp))
        }
    }
    val home = state.drivenHome
    if (home == null) {
        Text("通信できません")
        Button(onClick = activity::refreshDriven) { Text("再試行") }
        return
    }
    DrivenPolicy.sections(home).forEach { section ->
        if (section.kind == "age_popular") {
            val items = if (state.me == null) emptyList() else state.agePopular[section.id].orEmpty()
            if (items.size >= 3) {
                Text(section.title, style = MaterialTheme.typography.titleMedium)
                AppStrip(activity, items)
            }
            return@forEach
        }
        if (section.title.isNotEmpty()) Text(section.title, style = MaterialTheme.typography.titleMedium)
        when (section.kind) {
            "banner" ->
                DrivenPolicy.apps(section).firstOrNull()?.let { item ->
                    val image =
                        section.items.firstOrNull()?.get("image_url")?.toString()?.trim('"')
                            ?: item.icon_url
                    Card(Modifier.fillMaxWidth().clickable { activity.detail(item.slug) }) {
                        AsyncImage(image?.let(::imageUrl), item.name, Modifier.fillMaxWidth().height(180.dp))
                        Text(section.caption.orEmpty(), Modifier.padding(12.dp))
                    }
                }
            "notice" ->
                section.items.forEach { item ->
                    val title = item["title"]?.toString()?.trim('"').orEmpty()
                    val id = item["id"]?.toString()?.trim('"').orEmpty()
                    if (id.matches(Regex("[a-zA-Z0-9-]+"))) {
                        TextButton(onClick = { activity.openWeb("/notices/$id") }) { Text(title) }
                    }
                }
            else -> {
                AppStrip(activity, DrivenPolicy.apps(section))
                section.more?.takeIf { it.valid() }?.let { more ->
                    TextButton(onClick = { activity.sectionSearch(more) }) {
                        Text("すべて見る")
                    }
                }
            }
        }
    }
}

@Composable
private fun AppStrip(
    activity: MainActivity,
    apps: List<AppSummary>,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        apps.forEach { item ->
            Card(Modifier.width(144.dp).clickable { activity.detail(item.slug) }) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppIcon(item.name, item.slug, item.icon_url)
                    Text(item.name, maxLines = 2)
                    Text(if (item.is_free) "無料" else "有料")
                }
            }
        }
    }
}

@Composable
fun SearchScreen(activity: MainActivity) {
    val state = activity.state
    if (state.featuredOnly) Text("特集", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        state.query,
        { state.query = it },
        label = { Text(state.text("search.placeholder")) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { activity.search() }) { Text("検索") }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(
            state.genre == "",
            {
                state.genre = ""
                activity.search()
            },
            { Text("すべて") },
        )
        state.genres.forEach {
            FilterChip(
                state.genre == it.id,
                {
                    state.genre = it.id
                    activity.search()
                },
                { Text(it.name) },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            state.free,
            {
                state.free = !state.free
                activity.search()
            },
            { Text("無料") },
        )
        FilterChip(state.sort == "popular", {
            state.sort = if (state.sort == "popular") "new" else "popular"
            activity.search()
        }, { Text("人気順") })
    }
    Text("${state.results.size} 件表示")
    state.results.forEach { AppRow(activity, it) }
    if (state.cursor != null) {
        OutlinedButton(onClick = { activity.search(true) }) { Text("もっと見る") }
    }
}

fun stateText(state: AppState): String =
    when (state) {
        AppState.ACQUIRE -> "入手"
        AppState.INSTALL -> "インストール"
        AppState.UPDATE -> "更新"
        AppState.OPEN -> "開く"
        AppState.HALTED -> "現在配信を停止しています"
        AppState.OTHER_SOURCE -> "別の提供元からインストールされています。アンインストールしてから入れ直してください"
    }

@Composable
fun DetailScreen(
    activity: MainActivity,
    entry: LibraryEntry,
) {
    val app = entry.detail
    val build = entry.build
    val file = build?.files?.firstOrNull()
    Row {
        TextButton(onClick = { activity.state.screen = Screen.HOME }) { Text("戻る") }
        TextButton(onClick = { activity.share(app.slug) }) { Text("共有") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.name, app.slug, app.icon_url)
        Column(Modifier.padding(start = 12.dp)) {
            Text(app.name, style = MaterialTheme.typography.titleLarge)
            Text("ある〜ん")
            Text(activity.state.genres.firstOrNull { it.id == app.genre }?.name ?: app.genre)
        }
    }
    val age = if (app.age_rating == "all") "全年齢" else "${app.age_rating}歳以上"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Text(file?.let { displaySize(it.size_bytes) } ?: "—")
        Text(age)
        Text(build?.version_name ?: "—")
    }
    Text("Android")
    if (app.status == "coming_soon") {
        PreregistrationActions(activity, app)
    } else Button(
        onClick = { activity.primary(entry) },
        enabled = entry.state !in listOf(AppState.HALTED, AppState.OTHER_SOURCE),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stateText(entry.state)) }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        app.media.filter { it.kind == "screenshot" && it.platform != "windows" }.forEach {
            AsyncImage(imageUrl(it.url), "スクリーンショット", Modifier.width(150.dp).height(267.dp))
        }
    }
    Text("このアプリについて", style = MaterialTheme.typography.titleMedium)
    SafeMarkdown(app.description_md, activity::openPath)
    Text("データセーフティ", style = MaterialTheme.typography.titleMedium)
    if (app.data_safety == null) Text("準備中")
    Text("新機能", style = MaterialTheme.typography.titleMedium)
    app.changelog.filter { it.platform == "android" }.forEach {
        Text(it.version_name)
        Text(displayDate(it.released_at))
        SafeMarkdown(it.body, activity::openPath)
    }
    Text("OS 別の情報", style = MaterialTheme.typography.titleMedium)
    var expanded by remember(app.slug) { mutableStateOf(false) }
    Text("Android ${build?.min_os.orEmpty()}")
    build?.updated_at?.let { Text(displayDate(it)) }
    TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "閉じる" else "権限・SHA-256を表示")
    }
    if (expanded) {
        Text(build?.permissions.orEmpty().joinToString("\n"))
        file?.let { Text("SHA-256: ${it.sha256}") }
    }
    TextButton(onClick = { activity.openWeb(app.help_url?.takeIf { it.startsWith("/help/") } ?: "/help") }) { Text("ヘルプ") }
    TextButton(onClick = { activity.openWeb("/contact") }) { Text("不具合報告") }
    TextButton(onClick = { activity.openLegal("license") }) { Text("ライセンス規約") }
}

private fun imageUrl(value: String): String? {
    return runCatching {
        val origin = java.net.URI(STORE_ORIGIN)
        val url = origin.resolve(value)
        url.toString().takeIf { url.scheme == "https" && url.userInfo == null }
    }.getOrNull()
}

private fun displaySize(bytes: Long): String =
    when {
        bytes >= 1_000_000_000 -> String.format(java.util.Locale.JAPAN, "%.1f GB", bytes / 1e9)
        bytes < 1_000_000 -> String.format(java.util.Locale.JAPAN, "%.1f MB", bytes / 1e6)
        else -> String.format(java.util.Locale.JAPAN, "%.0f MB", bytes / 1e6)
    }

private fun displayDate(value: String): String =
    runCatching {
        java.time.Instant.parse(value).atZone(java.time.ZoneId.of("Asia/Tokyo"))
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日"))
    }.getOrDefault("—")
