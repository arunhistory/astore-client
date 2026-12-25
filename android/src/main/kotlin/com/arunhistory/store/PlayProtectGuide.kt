package com.arunhistory.store

import android.content.pm.PackageInstaller

object PlayProtectGuide {
    const val PENDING = "play-protect-guide-pending"
    const val SEEN = "play-protect-guide-seen"
    val MESSAGE get() = Words.get(R.string.w_play_protect_guide_1)
    val BLOCKED get() = Words.get(R.string.w_play_protect_guide_2)

    fun hasSeen(choice: String?): Boolean = choice == "acknowledged" || choice == "suppressed"

    fun shouldShow(
        pending: Boolean,
        choice: String?,
    ): Boolean = pending && !hasSeen(choice)

    fun afterAcknowledgement(suppress: Boolean): String = if (suppress) "suppressed" else "acknowledged"

    fun installResult(status: Int): String =
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> Words.get(R.string.w_play_protect_guide_3)
            PackageInstaller.STATUS_FAILURE_BLOCKED -> BLOCKED
            PackageInstaller.STATUS_FAILURE -> Words.get(R.string.ui_install_failed)
            PackageInstaller.STATUS_FAILURE_ABORTED -> Words.get(R.string.ui_install_aborted)
            PackageInstaller.STATUS_FAILURE_INVALID -> Words.get(R.string.ui_install_invalid)
            PackageInstaller.STATUS_FAILURE_CONFLICT -> Words.get(R.string.ui_install_conflict)
            PackageInstaller.STATUS_FAILURE_STORAGE -> Words.get(R.string.ui_install_storage)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> Words.get(R.string.ui_install_incompatible)
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> Words.get(R.string.ui_install_timeout)
            else -> Words.get(R.string.w_play_protect_guide_4, status)
        }
}
