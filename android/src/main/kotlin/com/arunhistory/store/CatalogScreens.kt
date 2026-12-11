package com.arunhistory.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
private fun AppIcon(name: String, slug: String, url: String?) {
    val colors = listOf(0xFFF5B700, 0xFFFF7A59, 0xFF39B37A, 0xFF006CFB, 0xFF7A5CFF, 0xFFE0457B)
    val color = Color(colors[slug.sumOf { it.code } % colors.size])
    Box(Modifier.size(56.dp).background(color, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center) {
        if (url == null) Text(name.take(1), color = Color.White)
        else AsyncImage(model = imageUrl(url), contentDescription = name, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun AppRow(activity: MainActivity, item: AppSummary) {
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
    val feature = state.featured.featured.firstOrNull()
    if (feature != null) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("今日の特集", color = Color.White)
                Text(feature.summary, color = Color.White, style = MaterialTheme.typography.titleLarge)
                Button(onClick = { activity.detail(feature.slug) }) { Text(feature.name) }
            }
        }
    }
    Text("ある〜んのおすすめ", style = MaterialTheme.typography.titleMedium)
    state.featured.featured.drop(1).forEach { AppRow(activity, it) }
    Text("新着", style = MaterialTheme.typography.titleMedium)
    state.featured.new_arrivals.forEach { AppRow(activity, it) }
    Text("人気ランキング", style = MaterialTheme.typography.titleMedium)
    state.popular.forEachIndexed { i, app ->
        Text("${i + 1} 位")
        AppRow(activity, app)
    }
    state.notice?.let { Card { Text(it.title, Modifier.padding(12.dp)) } }
    OutlinedButton(onClick = activity::refresh) { Text("再読み込み") }
    TextButton(onClick = { activity.openWeb("/legal/terms") }) { Text("利用規約") }
}

@Composable
fun SearchScreen(activity: MainActivity) {
    val state = activity.state
    OutlinedTextField(
        state.query, { state.query = it },
        label = { Text("アプリやゲームを検索") }, singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { activity.search() }) { Text("検索") }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        FilterChip(state.genre == "", { state.genre = ""; activity.search() }, { Text("すべて") })
        state.genres.forEach {
            FilterChip(state.genre == it.id, { state.genre = it.id; activity.search() }, { Text(it.name) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(state.free, { state.free = !state.free; activity.search() }, { Text("無料") })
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

fun stateText(state: AppState): String = when (state) {
    AppState.ACQUIRE -> "入手"
    AppState.INSTALL -> "インストール"
    AppState.UPDATE -> "更新"
    AppState.OPEN -> "開く"
    AppState.HALTED -> "現在配信を停止しています"
    AppState.OTHER_SOURCE -> "別の提供元からインストールされています。アンインストールしてから入れ直してください"
}

@Composable
fun DetailScreen(activity: MainActivity, entry: LibraryEntry) {
    val app = entry.detail
    val build = entry.build
    val file = build?.files?.firstOrNull()
    TextButton(onClick = { activity.state.screen = Screen.HOME }) { Text("戻る") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.name, app.slug, app.icon_url)
        Column(Modifier.padding(start = 12.dp)) {
            Text(app.name, style = MaterialTheme.typography.titleLarge)
            Text("ある〜ん")
        }
    }
    Text("Android ／ ${app.age_rating} ／ ${build?.version_name ?: "—"}")
    file?.let { Text("${it.size_bytes / 1_000_000.0} MB") }
    Button(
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
    Text(app.description_md)
    Text("新機能", style = MaterialTheme.typography.titleMedium)
    app.changelog.filter { it.platform == "android" }.forEach {
        Text("${it.version_name}\n${it.body}")
    }
    Text("OS 別の情報", style = MaterialTheme.typography.titleMedium)
    Text("Android ${build?.min_os.orEmpty()}\n${build?.permissions.orEmpty().joinToString("\n")}")
    file?.let { Text("SHA-256: ${it.sha256}") }
    TextButton(onClick = { activity.openWeb("/help") }) { Text("ヘルプ") }
    TextButton(onClick = { activity.openWeb("/contact") }) { Text("不具合報告") }
    TextButton(onClick = { activity.openWeb("/legal/license") }) { Text("ライセンス規約") }
}

private fun imageUrl(value: String): String? {
    return runCatching {
        val origin = java.net.URI(STORE_ORIGIN)
        val url = origin.resolve(value)
        url.toString().takeIf { url.scheme == "https" && url.userInfo == null }
    }.getOrNull()
}
