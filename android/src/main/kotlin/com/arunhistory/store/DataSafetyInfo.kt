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
        Text(Words.get(R.string.w_data_safety_info_1))
        return
    }
    val labels =
        mapOf(
            "none" to Words.get(R.string.w_data_safety_info_2),
            "account_token" to Words.get(R.string.w_data_safety_info_3),
            "crash_reports" to Words.get(R.string.w_data_safety_info_4),
            "game_services" to Words.get(R.string.w_data_safety_info_5),
            "other" to Words.get(R.string.support_cat_other),
        )
    val collects =
        (safety["collects"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull?.let(labels::get)
        }.orEmpty()
    Text(Words.get(R.string.w_data_safety_info_6, collects.joinToString("、")))
    (safety["collects_other"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { Text(it) }
    Text(
        Words.get(
            R.string.w_data_safety_info_7,
            Words.get(if ((safety["network"] as? JsonPrimitive)?.booleanOrNull == true) R.string.w_yes else R.string.w_no),
        ),
    )
    Text(
        Words.get(
            R.string.w_data_safety_info_8,
            Words.get(if ((safety["ads"] as? JsonPrimitive)?.booleanOrNull == true) R.string.w_yes else R.string.w_no),
        ),
    )
}
