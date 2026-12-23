package com.arunhistory.store

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FactorField(
    value: String,
    title: Int,
    set: (String) -> Unit,
) {
    val max = if (title == R.string.auth_factor_code) 8 else 6
    OutlinedTextField(
        value,
        { set(it.filter { c -> c in '0'..'9' }.take(max)) },
        label = { Text(stringResource(title)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CopySecret(
    form: AccountEditor,
    label: Int,
    text: String,
) {
    val activity = form.activity
    val title = stringResource(label)
    Button(onClick = {
        val clip = ClipData.newPlainText(title, text)
        clip.description.extras =
            PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        val result =
            runCatching {
                val manager = activity.getSystemService(ClipboardManager::class.java)
                requireNotNull(manager).setPrimaryClip(clip)
            }
        val status = if (result.isSuccess) R.string.account_copied else R.string.account_failed
        form.message = activity.getString(status)
    }) { Text(title) }
}

@Composable
private fun EnrollmentQr(
    form: AccountEditor,
    data: Enrollment,
) {
    // 鍵を外へ送らない。生成した画像は画面を離れたら破棄する。
    val bitmap =
        remember(data) {
            runCatching {
                val qr = QRCodeWriter().encode(data.otpauth_uri, BarcodeFormat.QR_CODE, 512, 512)
                val pixels =
                    IntArray(qr.width * qr.height) { i ->
                        if (qr[i % qr.width, i / qr.width]) {
                            android.graphics.Color.BLACK
                        } else {
                            android.graphics.Color.WHITE
                        }
                    }
                Bitmap.createBitmap(pixels, qr.width, qr.height, Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }.getOrNull()
        }
    Text(stringResource(R.string.account_enroll))
    if (bitmap != null) {
        Image(
            bitmap,
            contentDescription = stringResource(R.string.account_otp_qr),
            modifier = Modifier.fillMaxWidth(),
            filterQuality = FilterQuality.None,
        )
    }
    CopySecret(form, R.string.account_copy_key, data.secret_b32)
}

@Composable
internal fun FactorForm(
    form: AccountEditor,
    me: Me,
) {
    var setup by remember { mutableStateOf<Enrollment?>(null) }
    var digits by remember { mutableStateOf("") }
    val enable = form.page == AccountPage.ENABLE
    val disable = form.page == AccountPage.DISABLE
    if (enable) {
        LaunchedEffect(Unit) { form.execute({ this.setup() }) { setup = it } }
        EnrollmentQr(form, setup ?: return)
    } else {
        Text(stringResource(R.string.account_totp_next))
        val warning = if (disable) R.string.account_2fa_warning else R.string.account_replace
        Text(stringResource(warning))
    }
    val title = if (disable) R.string.auth_factor_code else R.string.account_totp
    FactorField(digits, title) { digits = it }
    val valid = if (disable) AuthPolicy.factor(digits) else AuthPolicy.code(digits)
    AccountSubmit(form, valid, form.page.title) {
        val value = digits
        digits = ""
        if (disable) {
            form.execute({ this.disable(value) }) {
                InboxJobs.periodic(form.activity, false)
                form.updated(me.copy(two_factor = false, recovery_remaining = 0))
            }
        } else {
            form.execute({ issue(value, renew = !enable) }) { codes ->
                form.activity.state.me = me.copy(two_factor = true, recovery_remaining = codes.size)
                form.codes = codes
                form.page = AccountPage.CODES
            }
        }
    }
}

@Composable
internal fun BackupCodes(form: AccountEditor) {
    val activity = form.activity
    val content = form.codes.joinToString("\n")
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null && !saving) {
                saving = true
                scope.launch {
                    val success =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val output = activity.contentResolver.openOutputStream(uri, "wt")
                                requireNotNull(output).use { it.write(content.toByteArray()) }
                            }.isSuccess
                        }
                    val status = if (success) R.string.account_done else R.string.account_failed
                    form.message = activity.getString(status)
                    saving = false
                }
            }
        }
    Text(stringResource(R.string.account_codes))
    Text(content)
    CopySecret(form, R.string.account_copy_codes, content)
    AccountSubmit(form, !saving) {
        runCatching { save.launch("PenACE-backup.txt") }.onFailure {
            form.message = activity.getString(R.string.account_failed)
        }
    }
    AccountSubmit(form, !saving, R.string.account_ok) { form.go(AccountPage.MENU) }
}
