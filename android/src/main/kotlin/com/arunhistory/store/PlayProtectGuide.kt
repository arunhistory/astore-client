package com.arunhistory.store

import android.content.pm.PackageInstaller

object PlayProtectGuide {
    const val PENDING = "play-protect-guide-pending"
    const val SEEN = "play-protect-guide-seen"
    const val MESSAGE = "Google Play プロテクトの確認が出ることがあります。『アプリをスキャン』または『インストール』を選ぶと入れられます"
    const val BLOCKED = "Google Play プロテクトがインストールを止めました。時間をおいて再試行するか、運営者にお知らせください"

    fun hasSeen(choice: String?): Boolean = choice == "acknowledged" || choice == "suppressed"

    fun shouldShow(
        pending: Boolean,
        choice: String?,
    ): Boolean = pending && !hasSeen(choice)

    fun afterAcknowledgement(suppress: Boolean): String = if (suppress) "suppressed" else "acknowledged"

    fun installResult(status: Int): String =
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> "インストール完了"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> BLOCKED
            else -> "インストールに失敗しました（$status）"
        }
}
