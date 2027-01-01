package com.arunhistory.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** アプリのアイコン。画像が無いときはアプリの頭文字の色付きタイル。 */
@Composable
internal fun AppIcon(
    name: String,
    slug: String,
    url: String?,
    size: Dp = 56.dp,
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
    val shape = RoundedCornerShape(size * 0.24f)
    Box(
        Modifier.size(size).clip(shape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1),
            color = if (index == 0) Color(0xFF15172B) else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.4f).sp,
        )
        url?.let(::imageUrl)?.let {
            AsyncImage(model = it, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

internal fun priceText(item: AppSummary): String =
    when {
        item.is_free -> "無料"
        item.price_from_jpy != null -> "¥" + String.format(java.util.Locale.JAPAN, "%,d", item.price_from_jpy)
        else -> "有料"
    }

/** 一覧の 1 行（さがす・特集）：アイコン・名前・ジャンル・値段。 */
@Composable
private fun AppRow(
    activity: MainActivity,
    item: AppSummary,
) {
    val genre = activity.state.genres.firstOrNull { it.id == item.genre }?.name
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { activity.detail(item.slug) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(item.name, item.slug, item.icon_url, 56.dp)
        Column(Modifier.padding(start = 14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.summary.isNotBlank()) {
                Text(
                    item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                listOfNotNull(genre, priceText(item)).joinToString(" ・ "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun HomeScreen(activity: MainActivity) {
    val state = activity.state
    state.drivenConfig.announcement?.let { announcement ->
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { activity.openAnnouncement(announcement.url) },
        ) {
            Text(announcement.text, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
    val home = state.drivenHome
    if (home == null) {
        EmptyNote(stringResource(R.string.ui_home_offline))
        Button(onClick = activity::refreshDriven) { Text(stringResource(R.string.ui_retry)) }
        return
    }
    // ジャンルのチップ（Google Play の「ランキング」「コミック」の列と同じ役目）。押すとさがすへ。
    if (state.genres.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.genres.forEach { genre ->
                AssistChip(
                    onClick = {
                        state.query = ""
                        state.genre = genre.id
                        state.screen = Screen.SEARCH
                        activity.search()
                    },
                    label = { Text(genre.name) },
                    shape = RoundedCornerShape(20.dp),
                )
            }
        }
    }
    DrivenPolicy.sections(home).forEach { section ->
        if (section.kind == "age_popular") {
            val items = if (state.me == null) emptyList() else state.agePopular[section.id].orEmpty()
            if (items.size >= 3) {
                SectionHeader(section.title)
                AppStrip(activity, items)
            }
            return@forEach
        }
        when (section.kind) {
            "banner" ->
                DrivenPolicy.apps(section).firstOrNull()?.let { item ->
                    val image =
                        section.items.firstOrNull()?.get("image_url")?.toString()?.trim('"')
                            ?: item.icon_url
                    Card(
                        Modifier.fillMaxWidth().clickable { activity.detail(item.slug) },
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        AsyncImage(
                            image?.let(::imageUrl),
                            item.name,
                            Modifier.fillMaxWidth().height(180.dp),
                            contentScale = ContentScale.Crop,
                        )
                        Column(Modifier.padding(16.dp)) {
                            if (section.title.isNotEmpty()) Text(section.title, style = MaterialTheme.typography.titleMedium)
                            section.caption?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            "notice" -> {
                val notices =
                    section.items.mapNotNull { item ->
                        val title = item["title"]?.toString()?.trim('"').orEmpty()
                        val id = item["id"]?.toString()?.trim('"').orEmpty()
                        if (id.matches(Regex("[a-zA-Z0-9-]+"))) id to title else null
                    }
                if (notices.isNotEmpty()) {
                    GroupCard(section.title.ifEmpty { null }) {
                        notices.forEachIndexed { i, (id, title) ->
                            if (i > 0) GroupDivider()
                            NavRow(Icons.Default.Notifications, title) { activity.openWeb("/notices/$id") }
                        }
                    }
                }
            }
            else -> {
                val apps = DrivenPolicy.apps(section)
                if (apps.isEmpty()) return@forEach
                val more = section.more?.takeIf { it.valid() }
                if (section.title.isNotEmpty() || more != null) {
                    SectionHeader(section.title, more?.let { { activity.sectionSearch(it) } })
                }
                AppStrip(activity, apps)
            }
        }
    }
}

/** 横に流れるアプリの列（Google Play と同じ：大きめのアイコン・名前・値段）。 */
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
            Column(
                Modifier.width(96.dp).clip(RoundedCornerShape(16.dp)).clickable { activity.detail(item.slug) }
                    .padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppIcon(item.name, item.slug, item.icon_url, 96.dp)
                Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    priceText(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun SearchScreen(activity: MainActivity) {
    val state = activity.state
    if (state.featuredOnly) Text(stringResource(R.string.ui_featured), style = MaterialTheme.typography.titleMedium)
    val idle = state.query.isBlank() && state.genre.isEmpty() && !state.featuredOnly && !state.free
    if (idle && state.genres.isNotEmpty()) {
        // 何も入れていないとき：ジャンルのタイル（2 列）。
        SectionHeader(stringResource(R.string.ui_search_genres))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.genres.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { genre ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier =
                                Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(16.dp)).clickable {
                                    state.genre = genre.id
                                    activity.search()
                                },
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(genre.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        SectionHeader(stringResource(R.string.ui_search_all))
    } else if (!state.featuredOnly) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                state.genre == "",
                {
                    state.genre = ""
                    activity.search()
                },
                { Text(stringResource(R.string.ui_lib_filter_all)) },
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
                { Text(stringResource(R.string.ui_filter_free)) },
            )
            FilterChip(state.sort == "popular", {
                state.sort = if (state.sort == "popular") "new" else "popular"
                activity.search()
            }, { Text(stringResource(R.string.ui_filter_popular)) })
        }
        if (state.query.isNotBlank()) SectionHeader(stringResource(R.string.ui_search_results, state.query.trim()))
    }
    if (state.results.isEmpty() && !state.busy) EmptyNote(stringResource(R.string.ui_search_empty))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        state.results.forEach { AppRow(activity, it) }
    }
    if (state.cursor != null) {
        OutlinedButton(onClick = { activity.search(true) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ui_more_results))
        }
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.name, app.slug, app.icon_url, 72.dp)
        Column(Modifier.padding(start = 16.dp)) {
            Text(app.name, style = MaterialTheme.typography.titleLarge)
            Text(
                activity.state.genres.firstOrNull { it.id == app.genre }?.name ?: app.genre,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val age = if (app.age_rating == "all") "全年齢" else "${app.age_rating}歳以上"
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            (file?.let { displaySize(it.size_bytes) } ?: "—") to "サイズ",
            age to "対象年齢",
            (build?.version_name ?: "—") to "バージョン",
        ).forEachIndexed { i, (value, label) ->
            if (i > 0) VerticalDivider(Modifier.padding(vertical = 6.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (app.status == "coming_soon") {
            PreregistrationActions(activity, app)
        } else {
            val job = DownloadsPolicy.pick(rememberDownloads(activity), entry)
            if (job == null || job.idle) AcquireAction(activity, entry)
            if (job != null) DownloadLine(activity, job)
            InstallNoticeLine(activity, app.android_package)
            WishlistButton(activity, app)
        }
    }
    if (app.status != "coming_soon") PlanSection(activity, entry)
    val shots = app.media.filter { it.kind == "screenshot" && it.platform != "windows" }
    if (shots.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shots.forEach {
                AsyncImage(
                    imageUrl(it.url),
                    "スクリーンショット",
                    Modifier.width(150.dp).height(267.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
    SectionHeader("このアプリについて")
    SafeMarkdown(app.description_md, activity::openPath)
    SectionHeader("データセーフティ")
    DataSafetyInfo(app.data_safety)
    if (app.status == "published") ReviewsSection(activity, app, build?.version_name)
    val changes = app.changelog.filter { it.platform == "android" }
    if (changes.isNotEmpty()) {
        SectionHeader("新機能")
        changes.forEach {
            Text(it.version_name + "  " + displayDate(it.released_at), style = MaterialTheme.typography.titleSmall)
            SafeMarkdown(it.body, activity::openPath)
        }
    }
    SectionHeader("OS 別の情報")
    var expanded by remember(app.slug) { mutableStateOf(false) }
    Text("Android ${build?.min_os.orEmpty()}")
    build?.updated_at?.let { Text(displayDate(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "閉じる" else "権限・SHA-256を表示")
    }
    if (expanded) {
        Text(build?.permissions.orEmpty().joinToString("\n"))
        file?.let { Text("SHA-256: ${it.sha256}", style = MaterialTheme.typography.bodySmall) }
    }
    GroupCard {
        NavRow(Icons.Default.Info, "ヘルプ") {
            activity.openWeb(app.help_url?.takeIf { it.startsWith("/help/") } ?: "/help")
        }
        GroupDivider()
        NavRow(Icons.Default.Warning, "不具合報告") { activity.openWeb("/contact") }
        GroupDivider()
        NavRow(Icons.Default.Star, "ライセンス規約") { activity.openLegal("license") }
    }
}

private fun imageUrl(value: String): String? {
    return runCatching {
        val origin = java.net.URI(STORE_ORIGIN)
        val url = origin.resolve(value)
        url.toString().takeIf { url.scheme == "https" && url.userInfo == null }
    }.getOrNull()
}

internal fun displaySize(bytes: Long): String =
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
