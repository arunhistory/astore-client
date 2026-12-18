package com.arunhistory.store

import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class DownloadFailure(message: String) : Exception(message)

class Downloader(
    private val api: StoreApi,
    private val space: (File) -> Long = { it.usableSpace },
    private val inspect: (File) -> ApkFacts,
) {
    fun run(
        file: BuildFile,
        packageName: String,
        self: Boolean,
        destination: File,
        stopped: () -> Boolean,
        progress: (Long) -> Unit,
    ) {
        require(file.size_bytes > 0)
        if (destination.length() == file.size_bytes && self) {
            if (DrivenPolicy.verifiedPart(
                    destination,
                    ApkVerifier.matches(file, packageName, inspect(destination)),
                )
            ) {
                return
            }
            throw DownloadFailure("ファイルの確認に失敗しました")
        }
        if (!StorePolicy.enoughSpace(space(destination.parentFile!!), file.size_bytes)) {
            throw DownloadFailure("空き容量が足りません")
        }
        var ticket = api.ticket(file.release_file_id, self)
        var renew = 0
        var retry = 0
        while (true) {
            if (stopped()) throw InterruptedException()
            if (ticket.size_bytes != file.size_bytes || !ticket.sha256.equals(file.sha256, true)) {
                destination.delete()
                throw DownloadFailure("ファイルの確認に失敗しました")
            }
            if (destination.length() > file.size_bytes) destination.delete()
            val existing = destination.length()
            if (existing == file.size_bytes) break
            val request =
                Request.Builder().url(api.downloadUrl(ticket.url)).apply {
                    StorePolicy.range(existing)?.let { header("Range", it) }
                    header("Accept-Encoding", "identity")
                }.build()
            var reticket = false
            var wait: Long? = null
            var restart = false
            api.client.newCall(request).execute().use { response ->
                when (response.code) {
                    403, 404 -> {
                        if (!StorePolicy.mayReticket(renew)) throw DownloadFailure("券が無効です")
                        reticket = true
                    }
                    503 -> {
                        if (!StorePolicy.mayRetry(retry)) throw DownloadFailure("通信に失敗しました")
                        val delay = response.header("Retry-After")?.toLongOrNull() ?: 5L
                        wait = StorePolicy.retryMillis(delay, api.random())
                    }
                    200, 206 -> {
                        val append = StorePolicy.appendResponse(existing, response.code)
                        if (response.code == 206 && (
                                !append || response.header("Content-Range") !=
                                    "bytes $existing-${file.size_bytes - 1}/${file.size_bytes}"
                            )
                        ) {
                            destination.delete()
                            if (existing == 0L) throw DownloadFailure("範囲応答が不正です")
                            restart = true
                        } else {
                            val body = response.body ?: throw IOException("空の応答")
                            var total = if (append) existing else 0L
                            FileOutputStream(destination, append).use { output ->
                                body.byteStream().use { input ->
                                    val buffer = ByteArray(65536)
                                    while (true) {
                                        if (stopped()) throw InterruptedException()
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        total += count
                                        if (total > file.size_bytes) {
                                            throw DownloadFailure("ファイルの確認に失敗しました")
                                        }
                                        output.write(buffer, 0, count)
                                        progress(total)
                                    }
                                }
                                output.fd.sync()
                            }
                            if (total != file.size_bytes) throw IOException("ダウンロードが中断されました")
                        }
                    }
                    else -> throw DownloadFailure("ダウンロードに失敗しました")
                }
            }
            if (restart) continue
            if (reticket) {
                renew++
                ticket = api.ticket(file.release_file_id, self)
                continue
            }
            if (wait != null) {
                retry++
                api.sleep(checkNotNull(wait))
                continue
            }
            break
        }
        if (!DrivenPolicy.verifiedPart(
                destination,
                ApkVerifier.matches(file, packageName, inspect(destination)),
            )
        ) {
            throw DownloadFailure("ファイルの確認に失敗しました")
        }
        if (!stopped() && api.session.token() != null) {
            ticket.ticket_id?.let { runCatching { api.completeDownload(it) } }
        }
    }
}
