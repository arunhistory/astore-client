package com.arunhistory.store

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

object Packages {
    private val flags: Int
        get() =
            if (Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }

    @Suppress("DEPRECATION")
    private fun metadata(info: PackageInfo): ApkMetadata? {
        val signatures =
            if (Build.VERSION.SDK_INT >= 28) {
                info.signingInfo?.apkContentsSigners
            } else {
                info.signatures
            }
        val signature = signatures?.singleOrNull() ?: return null
        val version = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return ApkMetadata(info.packageName, version, sha256(signature.toByteArray()))
    }

    fun installed(
        context: Context,
        name: String?,
    ): Installed? {
        if (name == null) return null
        return try {
            val info = context.packageManager.getPackageInfo(name, flags)
            val data = metadata(info)
            // 署名を確認できない既存アプリを未インストール扱いにしない。
            if (data == null) Installed(0, "") else Installed(data.version, data.signer)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun inspect(
        context: Context,
        file: File,
    ): ApkFacts {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        return ApkFacts(file.length(), hex(digest.digest()), info?.let(::metadata))
    }

    private fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
