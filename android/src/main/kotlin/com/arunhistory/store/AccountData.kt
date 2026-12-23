package com.arunhistory.store

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant

// 22 §8 データの書き出し・§9 退会（削除の予約）。どちらも本人の確認（reauth）のあと。

@Serializable
data class DataExport(
    val id: String,
    val status: String,
    val size_bytes: Long? = null,
    val created_at: String,
    val ready_at: String? = null,
    val expires_at: String? = null,
)

@Serializable
data class ExportList(val items: List<DataExport> = emptyList())

@Serializable
data class DeletionResult(val purge_at: String? = null)

enum class ExportState { MAKING, READY, EXPIRED, FAILED }

object AccountDataPolicy {
    fun state(
        item: DataExport,
        now: Instant,
    ): ExportState =
        when (item.status) {
            "pending" -> ExportState.MAKING
            "ready" ->
                if (item.expires_at?.let { Instant.parse(it).isAfter(now) } == true) {
                    ExportState.READY
                } else {
                    ExportState.EXPIRED
                }
            "expired" -> ExportState.EXPIRED
            else -> ExportState.FAILED
        }

    fun label(state: ExportState) =
        when (state) {
            ExportState.MAKING -> R.string.export_making
            ExportState.READY -> R.string.export_ready
            ExportState.EXPIRED -> R.string.export_expired
            ExportState.FAILED -> R.string.export_failed
        }

    // 作成中のものがあれば新しく頼めない。
    fun canRequest(
        items: List<DataExport>,
        now: Instant,
    ) = items.none { state(it, now) == ExportState.MAKING }

    // 退会は 2 回確かめる：1 回目で内容を読み、2 回目で最後の確認。
    fun deleteStep(
        firstChecked: Boolean,
        secondChecked: Boolean,
    ) = when {
        !firstChecked -> 1
        !secondChecked -> 2
        else -> 3
    }
}

@Composable
internal fun ExportForm(form: AccountEditor) {
    var items by remember { mutableStateOf<List<DataExport>?>(null) }
    LaunchedEffect(Unit) { form.execute({ exports() }) { items = it } }
    val list = items ?: return
    val now = Instant.now()
    Text(stringResource(R.string.export_lead))
    list.forEach { item ->
        val state = AccountDataPolicy.state(item, now)
        Text(stringResource(AccountDataPolicy.label(state)) + "  " + item.created_at.take(10))
        if (state == ExportState.READY) {
            AccountSubmit(form, true, R.string.export_open) {
                form.execute({ saveExport(form.activity, item.id, exportFile(item.id)) }) { where ->
                    form.message = form.activity.getString(R.string.export_saved, where)
                }
            }
        }
    }
    AccountSubmit(form, AccountDataPolicy.canRequest(list, now), R.string.export_request) {
        form.execute({
            requestExport()
            exports()
        }) { items = it }
    }
}

@Composable
internal fun DeleteForm(
    form: AccountEditor,
    me: Me,
) {
    var first by remember { mutableStateOf(false) }
    var second by remember { mutableStateOf(false) }
    if (me.status == "delete_pending") {
        Text(stringResource(R.string.delete_pending, me.purge_at.orEmpty().take(10)))
        AccountSubmit(form, true, R.string.delete_cancel) {
            form.execute({ cancelDeletion() }) { form.done(R.string.delete_cancelled) }
        }
        return
    }
    Text(stringResource(R.string.delete_lead))
    Row {
        Checkbox(first, { first = it })
        Text(stringResource(R.string.delete_check1))
    }
    if (AccountDataPolicy.deleteStep(first, second) >= 2) {
        Row {
            Checkbox(second, { second = it })
            Text(stringResource(R.string.delete_check2))
        }
    }
    AccountSubmit(form, AccountDataPolicy.deleteStep(first, second) == 3, R.string.delete_request) {
        form.execute({ scheduleDeletion() }) { form.done(R.string.delete_scheduled) }
    }
}

// 書き出しの zip を「ダウンロード」に置く（Android 10 以上は MediaStore、それより前はアプリのフォルダ）。
internal fun saveExport(
    context: Context,
    id: String,
    data: ByteArray,
): String {
    val name = "penaceoc-export-${id.take(8)}.zip"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values =
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert")
        resolver.openOutputStream(uri)?.use { it.write(data) } ?: error("open")
        return Environment.DIRECTORY_DOWNLOADS + "/" + name
    }
    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    val file = File(dir, name)
    file.writeBytes(data)
    return file.absolutePath
}
