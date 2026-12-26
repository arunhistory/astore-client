package com.arunhistory.penace.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arunhistory.penace.shared.Words

fun t(
    key: String,
    vararg args: Any,
): String = if (args.isEmpty()) Words.text(key) else Words.text(key, *args)

private val Royal = Color(0xFF1E4FD8)
private val Gold = Color(0xFFE2B33C)

private val Light: ColorScheme =
    lightColorScheme(
        primary = Royal,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE4FF),
        onPrimaryContainer = Color(0xFF0B1F5C),
        secondary = Gold,
        secondaryContainer = Color(0xFFDCE4FF),
        onSecondaryContainer = Color(0xFF0B1F5C),
        surface = Color(0xFFFBFBFE),
        surfaceVariant = Color(0xFFEEF0F6),
        background = Color(0xFFFBFBFE),
    )

private val Dark: ColorScheme =
    darkColorScheme(
        primary = Color(0xFFAFC2FF),
        onPrimary = Color(0xFF0B1F5C),
        primaryContainer = Color(0xFF2A3F7E),
        onPrimaryContainer = Color(0xFFDCE4FF),
        secondary = Gold,
        secondaryContainer = Color(0xFF2A3F7E),
        onSecondaryContainer = Color(0xFFDCE4FF),
        surface = Color(0xFF14161C),
        surfaceVariant = Color(0xFF1F222B),
        background = Color(0xFF14161C),
    )

@Composable
fun LauncherTheme(
    theme: String,
    content: @Composable () -> Unit,
) {
    val dark =
        when (theme) {
            "dark" -> true
            "light" -> false
            else -> isSystemInDarkTheme()
        }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}

/** アイコン（/media から取る）。無ければ頭文字。 */
@Composable
fun AppIcon(
    store: Store,
    url: String?,
    name: String,
    size: Dp,
) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(store.icons[url]?.let(::decode)) }
    LaunchedEffect(url) {
        if (bitmap == null && url != null) store.saveIcon(url) { bytes -> bitmap = bytes?.let(::decode) }
    }
    val shape = RoundedCornerShape(size * 0.22f)
    val image = bitmap
    if (image != null) {
        Image(image, null, Modifier.size(size).clip(shape))
    } else {
        Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text(name.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
        }
    }
}

fun decode(bytes: ByteArray): ImageBitmap? =
    runCatching {
        org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

/** マイページと同じ「まとまり」の箱（Google アカウント風）。 */
@Composable
fun Group(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) SectionTitle(title)
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
fun GroupDivider() =
    HorizontalDivider(
        Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )

@Composable
fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Lines(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!body.isNullOrBlank()) Note(body)
    }
}

/** 大きさの表示（KB・MB・GB）。 */
fun displaySize(bytes: Long): String =
    when {
        bytes >= 1L shl 30 -> String.format(java.util.Locale.ROOT, "%.1fGB", bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> String.format(java.util.Locale.ROOT, "%.1fMB", bytes / (1L shl 20).toDouble())
        else -> "${(bytes / 1024).coerceAtLeast(1)}KB"
    }

/** 入れている途中の様子（ライブラリの行・詳細のボタンの下）。 */
@Composable
fun ProgressLine(
    store: Store,
    p: InstallProgress,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (p.stage == InstallProgress.Stage.DOWNLOADING && p.size > 0) {
            LinearProgressIndicator(progress = { p.bytes.toFloat() / p.size }, modifier = Modifier.fillMaxWidth())
        } else if (p.active) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val text =
                when (p.stage) {
                    InstallProgress.Stage.WAITING -> t("launcher.progress.waiting")
                    InstallProgress.Stage.DOWNLOADING -> t("launcher.progress.downloading", displaySize(p.bytes), displaySize(p.size))
                    InstallProgress.Stage.VERIFYING -> t("launcher.progress.verifying")
                    InstallProgress.Stage.INSTALLING -> t("launcher.progress.installing")
                    InstallProgress.Stage.DONE -> t("launcher.progress.done")
                    InstallProgress.Stage.PAUSED -> t("launcher.progress.paused")
                    InstallProgress.Stage.CANCELLED -> t("launcher.install.cancelled")
                    InstallProgress.Stage.FAILED -> p.error ?: t("launcher.install.error.download")
                }
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = if (p.stage == InstallProgress.Stage.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (p.active) {
                TextButton(onClick = { store.cancelInstall(p.slug) }) { Text(t("launcher.action.cancel")) }
            } else {
                TextButton(onClick = { store.dismissProgress(p.slug) }) { Text(t("launcher.action.close")) }
            }
        }
    }
}

/** 価格の表示（無料・円）。 */
fun priceText(
    free: Boolean,
    price: Long?,
): String =
    when {
        free -> t("launcher.price.free")
        price != null -> t("launcher.price.yen", String.format(java.util.Locale.JAPAN, "%,d", price))
        else -> t("launcher.price.paid")
    }

/** サーバーの時刻（ISO）を「2026年12月26日」に。 */
fun dateText(iso: String): String =
    runCatching {
        java.time.format.DateTimeFormatter.ofPattern(t("launcher.date.pattern"))
            .withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.parse(iso))
    }.getOrDefault(iso.take(10))
