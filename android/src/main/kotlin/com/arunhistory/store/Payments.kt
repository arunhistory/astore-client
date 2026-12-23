package com.arunhistory.store

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Environment
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import com.arunhistory.penace.shared.PurchasePolicy
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import java.io.File
import java.net.URI
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.coroutines.resume

// 24 §3.2〜§5・§10：ストアアプリの課金の画面の決まり（画面から分けて試験する）。

enum class PaymentRoute { INSIDE, EXTERNAL, CLOSE, BLOCK }

object PaymentRules {
    /** 支払いのシートの中の行き先（24 §4.2）。戻り先で閉じ、https は中、paypay は外、それ以外は止める。 */
    fun route(url: String): PaymentRoute {
        if (PurchasePolicy.isReturnUrl(url)) return PaymentRoute.CLOSE
        val uri = runCatching { URI(url) }.getOrNull() ?: return PaymentRoute.BLOCK
        return when (uri.scheme) {
            "https" -> if (uri.rawUserInfo == null) PaymentRoute.INSIDE else PaymentRoute.BLOCK
            "paypay" -> PaymentRoute.EXTERNAL
            "intent" -> if (url.contains("scheme=paypay;")) PaymentRoute.EXTERNAL else PaymentRoute.BLOCK
            else -> PaymentRoute.BLOCK
        }
    }

    /** 注文の状態ごとの画面（24 §3.4・§4.2）。 */
    fun screen(status: String): Int =
        when (status) {
            "paid" -> R.string.order_paid
            "awaiting_payment" -> R.string.order_how_to_pay
            "pending" -> R.string.order_checking
            "expired", "failed", "canceled" -> R.string.order_not_paid
            "refunded" -> R.string.order_refunded
            else -> R.string.order_see_history
        }

    /** 最後の確認画面（24 §3.2A）に出す項目。順番もこのとおり。 */
    fun finalItems(kind: String): List<Int> =
        listOf(
            if (kind == "consumable") {
                R.string.final_kind_consumable
            } else if (kind == "iap") {
                R.string.final_kind_iap
            } else {
                R.string.final_kind_app
            },
            R.string.final_platforms,
            R.string.final_price,
            R.string.final_no_shipping,
            R.string.final_methods,
            R.string.final_timing,
            R.string.final_delivery,
            R.string.final_refund,
            R.string.final_terms,
        )

    val CONFIRM_BUTTON get() = R.string.purchase_confirm

    /** 生年月日の確認の画面（24 §7）。チェックしないと押せない。 */
    fun canAttest(
        checked: Boolean,
        birth: String?,
    ) = checked && birth?.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) == true

    fun receiptAvailable(status: String) = status == "paid"
}

/** 指紋・顔での確認の結果と、そのあと（24 §3.2）。 */
enum class KeyOutcome { SIGNED, CANCELLED, INVALID, UNAVAILABLE }

data class KeyNext(val showPassword: Boolean, val guide: Int?, val forgetKey: Boolean)

object DeviceKeyPolicy {
    fun after(outcome: KeyOutcome): KeyNext =
        when (outcome) {
            KeyOutcome.SIGNED -> KeyNext(false, null, false)
            KeyOutcome.CANCELLED, KeyOutcome.UNAVAILABLE -> KeyNext(true, null, false)
            KeyOutcome.INVALID -> KeyNext(true, R.string.key_invalid_guide, true)
        }
}

@Serializable
data class SavedCard(val id: String, val last4: String, val brand: String, val expire: String)

@Serializable
data class SavedCards(val items: List<SavedCard> = emptyList())

@Serializable
data class CardLink(val link_url: String)

/** 払い方の選び方：保存したカードと「ほかの支払い方法」（24 §5.2）。 */
sealed interface PayChoice {
    data class Saved(val card: SavedCard) : PayChoice

    data object Other : PayChoice
}

object CardRules {
    fun choices(cards: List<SavedCard>): List<PayChoice> = cards.take(5).map { PayChoice.Saved(it) } + PayChoice.Other

    // fincode の期限は YYMM。
    fun expireLabel(expire: String): String =
        if (expire.matches(Regex("\\d{4}"))) "${expire.substring(2)}/${expire.substring(0, 2)}" else expire

    fun label(card: SavedCard) = "${card.brand} ****${card.last4}  ${expireLabel(card.expire)}"
}

internal fun PurchaseApi.cards(): List<SavedCard> = decode<SavedCards>(get("/v1/me/cards")).items

internal fun PurchaseApi.addCard(): String = decode<CardLink>(post("/v1/me/cards", "{}")).link_url

internal fun PurchaseApi.deleteCard(id: String) {
    require(id.matches(Regex("[A-Za-z0-9_-]{1,64}")))
    delete("/v1/me/cards/$id")
}

internal fun PurchaseApi.receipt(order: String): ByteArray {
    require(order.matches(Regex("[0-9a-fA-F-]{36}")))
    return bytes("/v1/me/orders/$order/receipt")
}

/** 領収書の PDF を「ダウンロード」に置いて開く。置いた場所を返す。 */
internal fun openReceipt(
    context: Context,
    order: String,
    pdf: ByteArray,
): String {
    val name = "penaceoc-receipt-${order.take(8)}.pdf"
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        return File(dir, name).apply { writeBytes(pdf) }.absolutePath
    }
    val values =
        ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
    val target: Uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert")
    context.contentResolver.openOutputStream(target)?.use { it.write(pdf) } ?: error("open")
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(target, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }
    return Environment.DIRECTORY_DOWNLOADS + "/" + name
}

/** 購入用の鍵（Android Keystore の EC P-256、1 回ごとに指紋・顔。24 §3.2）。 */
object PurchaseKeys {
    private const val STORE = "AndroidKeyStore"

    private fun alias(device: String) = "penace_purchase_$device"

    fun supported() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun has(device: String): Boolean = KeyStore.getInstance(STORE).apply { load(null) }.containsAlias(alias(device))

    /** 鍵を作り、公開鍵（SPKI の base64url）を返す。 */
    fun create(device: String): String {
        require(supported())
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(alias(device), KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .build(),
        )
        return Base64.getUrlEncoder().withoutPadding().encodeToString(generator.generateKeyPair().public.encoded)
    }

    fun forget(device: String) {
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(alias(device))
    }

    /** 指紋・顔で署名する。結果と署名（base64url）を返す。 */
    suspend fun sign(
        context: Context,
        device: String,
        message: ByteArray,
        title: String,
        cancel: String,
    ): Pair<KeyOutcome, String?> {
        if (!supported() || !has(device)) return KeyOutcome.UNAVAILABLE to null
        val signature = Signature.getInstance("SHA256withECDSA")
        try {
            val key = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias(device), null) as java.security.PrivateKey
            signature.initSign(key)
        } catch (_: KeyPermanentlyInvalidatedException) {
            return KeyOutcome.INVALID to null
        }
        return suspendCancellableCoroutine { done ->
            val signal = CancellationSignal()
            done.invokeOnCancellation { signal.cancel() }
            val prompt =
                BiometricPrompt.Builder(context)
                    .setTitle(title)
                    .setNegativeButton(
                        cancel,
                        context.mainExecutor,
                    ) { _, _ -> if (done.isActive) done.resume(KeyOutcome.CANCELLED to null) }
                    .build()
            prompt.authenticate(
                BiometricPrompt.CryptoObject(signature),
                signal,
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val signed =
                            runCatching {
                                val s = checkNotNull(result.cryptoObject?.signature)
                                s.update(message)
                                Base64.getUrlEncoder().withoutPadding().encodeToString(s.sign())
                            }.getOrNull()
                        if (done.isActive) done.resume(if (signed != null) KeyOutcome.SIGNED to signed else KeyOutcome.CANCELLED to null)
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence,
                    ) {
                        if (done.isActive) done.resume(KeyOutcome.CANCELLED to null)
                    }
                },
            )
        }
    }
}
