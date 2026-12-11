package com.arunhistory.store

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

// HTMLやJavaScriptを実行せず、許可されたテキスト要素だけをComposeへ描画する。
@Composable
fun SafeMarkdown(
    value: String,
    openWeb: (String) -> Unit,
) {
    val emphasis = Regex("\\*\\*([^*]+)\\*\\*|\\*([^*]+)\\*")
    val link = Regex("\\[([^]\\n]+)]\\((/[^)\\s]+)\\)")
    value.lines().forEach { raw ->
        if (raw.isBlank()) return@forEach
        val heading = raw.startsWith("#")
        val line =
            raw.trimStart('#', ' ').let {
                if (it.startsWith("- ")) "• " + it.drop(2) else it
            }
        val links = link.findAll(line).toList()
        val plain = link.replace(line) { it.groupValues[1] }
        val text =
            buildAnnotatedString {
                var offset = 0
                emphasis.findAll(plain).forEach { match ->
                    append(plain.substring(offset, match.range.first))
                    val strong = match.groupValues[1].isNotEmpty()
                    withStyle(SpanStyle(fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium)) {
                        append(match.groupValues[1].ifEmpty { match.groupValues[2] })
                    }
                    offset = match.range.last + 1
                }
                append(plain.substring(offset))
            }
        Text(
            text,
            style =
                if (heading) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodyMedium
                },
        )
        links.forEach {
            val path = it.groupValues[2]
            if (!path.startsWith("//") && !path.contains('\\')) {
                TextButton(onClick = { openWeb(path) }) { Text(it.groupValues[1]) }
            }
        }
    }
}
