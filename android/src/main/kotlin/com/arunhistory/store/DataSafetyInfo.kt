package com.arunhistory.store

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

@Composable
fun DataSafetyInfo(safety: JsonObject?) {
    if (safety == null) {
        Text("準備中")
        return
    }
    val labels =
        mapOf(
            "none" to "なし",
            "account_token" to "アカウントトークン",
            "crash_reports" to "クラッシュレポート",
            "game_services" to "ゲームサービス",
            "other" to "その他",
        )
    val collects =
        (safety["collects"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull?.let(labels::get)
        }.orEmpty()
    Text("収集する情報：${collects.joinToString("、")}")
    (safety["collects_other"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { Text(it) }
    Text("通信：${if ((safety["network"] as? JsonPrimitive)?.booleanOrNull == true) "あり" else "なし"}")
    Text("広告：${if ((safety["ads"] as? JsonPrimitive)?.booleanOrNull == true) "あり" else "なし"}")
}
