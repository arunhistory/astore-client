package com.arunhistory.store

// 価格が変わった場合、前回の確認・コード・鍵署名を再利用しない。
data class PurchaseConfirmationState(val price: Long, val revision: Int = 0) {
    init {
        require(price in 1..9_999_999)
    }

    fun changed(newPrice: Long): PurchaseConfirmationState =
        PurchaseConfirmationState(newPrice, revision + 1)
}
