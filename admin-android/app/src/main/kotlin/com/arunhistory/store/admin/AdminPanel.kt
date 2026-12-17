package com.arunhistory.store.admin

import android.app.Activity
import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// 登録・接続確認・エラーだけをネイティブで表示する。管理業務は既存Web画面。
internal class AdminPanel(private val activity: Activity) : ScrollView(activity) {
    private val body =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val margin = dp(24)
            setPadding(margin, margin, margin, margin)
        }

    init {
        isFillViewport = true
        addView(body, ViewGroup.LayoutParams(-1, -2))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun title() {
        body.removeAllViews()
        body.addView(
            TextView(activity).apply {
                text = activity.getString(R.string.app_name)
                textSize = 24f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(16))
            },
            LinearLayout.LayoutParams(-1, -2),
        )
    }

    private fun text(message: String) {
        body.addView(
            TextView(activity).apply {
                this.text = message
                textSize = 16f
                setPadding(0, 0, 0, dp(12))
            },
            LinearLayout.LayoutParams(-1, -2),
        )
    }

    private fun button(
        label: String,
        action: () -> Unit,
    ) {
        body.addView(
            Button(activity).apply {
                text = label
                setOnClickListener { action() }
            },
            LinearLayout.LayoutParams(-1, -2),
        )
    }

    fun message(
        message: String,
        retry: (() -> Unit)? = null,
    ) {
        title()
        text(message)
        if (retry != null) button("再試行", retry)
    }

    fun registration(register: (String, String) -> Unit) {
        title()
        text("管理端末を登録します。運営者から発行された8桁の登録コードを入力してください。")
        val code =
            EditText(activity).apply {
                hint = "登録コード"
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                filters = arrayOf(InputFilter.LengthFilter(8))
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_NEXT
                importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
                isSingleLine = true
            }
        val label =
            EditText(activity).apply {
                hint = "端末名"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                filters = arrayOf(InputFilter.LengthFilter(100))
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_DONE
                importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
                isSingleLine = true
            }
        body.addView(code, LinearLayout.LayoutParams(-1, -2))
        body.addView(label, LinearLayout.LayoutParams(-1, -2))
        button("端末を登録") {
            val value = code.text.toString()
            val name = label.text.toString().trim()
            if (!DevicePolicy.validCode(value)) {
                code.error = "半角数字8桁を入力してください"
            } else if (name.isBlank()) {
                label.error = "端末名を入力してください"
            } else {
                code.text.clear()
                register(value, name)
            }
        }
    }
}
