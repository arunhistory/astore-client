package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
private fun DateChoice(
    label: String,
    values: List<Int>,
    value: Int?,
    change: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(onClick = { expanded = true }) { Text(value?.let { "$it$label" } ?: label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { n ->
                DropdownMenuItem(text = { Text("$n$label") }, onClick = {
                    expanded = false
                    change(n)
                })
            }
        }
    }
}

@Composable
fun ProfileFields(
    input: ProfileRequest,
    change: (ProfileRequest) -> Unit,
) {
    val parsed = runCatching { LocalDate.parse(input.birth_date) }.getOrNull()
    var year by remember { mutableStateOf(parsed?.year) }
    var month by remember { mutableStateOf(parsed?.monthValue) }
    var day by remember { mutableStateOf(parsed?.dayOfMonth) }
    val today = LocalDate.now(ZoneId.of("Asia/Tokyo"))
    val days = if (year != null && month != null) YearMonth.of(year!!, month!!).lengthOfMonth() else 31

    fun update() {
        if ((day ?: 0) > (if (year != null && month != null) YearMonth.of(year!!, month!!).lengthOfMonth() else 31)) day = null
        val birth = runCatching { LocalDate.of(year!!, month!!, day!!).toString() }.getOrDefault("")
        change(input.copy(birth_date = birth, guardian_consent = false))
    }
    Text("生年月日")
    Row {
        DateChoice("年", (today.year downTo maxOf(1900, today.year - 121)).toList(), year) {
            year = it
            update()
        }
        DateChoice("月", (1..12).toList(), month) {
            month = it
            update()
        }
        DateChoice("日", (1..days).toList(), day) {
            day = it
            update()
        }
    }
    Text("性別")
    listOf("male" to "男性", "female" to "女性", "other" to "その他", "none" to "回答しない").forEach { (key, label) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.RadioButton(selected = input.gender == key, onClick = { change(input.copy(gender = key)) })
            Text(label)
        }
    }
    if ((AuthPolicy.age(input.birth_date) ?: 18) < 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(input.guardian_consent, { change(input.copy(guardian_consent = it)) })
            Text("保護者の同意を得ています")
        }
    }
}
