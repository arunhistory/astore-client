package com.arunhistory.store.admin

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.http.X509TrustManagerExtensions
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.time.Instant
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

internal class ApiFailure(val status: Int) : Exception()

// ネイティブ登録・更新専用。WebViewのCookieや管理セッションを混ぜない。
internal class DeviceApi(
    context: Context,
    private val policy: AdminPolicy,
    private val keys: DeviceKeys,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val trust =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }.trustManagers.filterIsInstance<X509TrustManager>().single()

    private fun vpn(): Network? {
        val network = connectivity.activeNetwork ?: return null
        val caps = connectivity.getNetworkCapabilities(network) ?: return null
        return network.takeIf { caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
    }

    private fun verifiedNetwork(): Network {
        val network = vpn() ?: error("VPNなし")
        val addresses = network.getAllByName(policy.adminHost).toList()
        check(DevicePolicy.tailnetAvailable(true, addresses, true)) { "管理先の名前解決に失敗" }
        return network
    }

    // TLSで確認した管理ホストに、証明書なしで接続した場合の403を確認する。
    fun reachable(): Boolean =
        try {
            val connection = open(verifiedNetwork(), "/admin/", null)
            try {
                connection.connect()
                checkPeer(connection)
                connection.responseCode == 403
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            false
        }

    private fun open(
        network: Network,
        path: String,
        credentials: Credentials?,
    ): HttpsURLConnection {
        val url = policy.origin + path
        check(policy.adminResource(url))
        val connection = network.openConnection(URL(url), Proxy.NO_PROXY) as HttpsURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.useCaches = false
        connection.setRequestProperty("Cache-Control", "no-store")
        if (credentials != null) {
            connection.sslSocketFactory =
                SSLContext.getInstance("TLS").apply {
                    // Android標準のTrustManagerを使用し、Network Security Configも適用する。
                    init(arrayOf(ClientKeyManager(credentials)), arrayOf(trust), null)
                }.socketFactory
        }
        return connection
    }

    private fun checkPeer(connection: HttpsURLConnection) {
        val presented = connection.serverCertificates.map { it as X509Certificate }.toTypedArray()
        val chain =
            X509TrustManagerExtensions(trust).checkServerTrusted(
                presented,
                presented.first().publicKey.algorithm,
                policy.adminHost,
            )
        check(ServerIdentity.verify(policy.adminHost, chain)) {
            "管理先の証明書を確認できません"
        }
    }

    private fun submit(
        path: String,
        body: JSONObject,
        credentials: Credentials?,
        status: Int,
    ) {
        val connection = open(verifiedNetwork(), path, credentials)
        try {
            val payload = body.toString().toByteArray(Charsets.UTF_8)
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setFixedLengthStreamingMode(payload.size)
            connection.connect()
            checkPeer(connection)
            connection.outputStream.use { it.write(payload) }
            if (connection.responseCode != status) throw ApiFailure(connection.responseCode)
            val result =
                connection.inputStream.use { input ->
                    val bytes = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(bytes.size() + count <= 32768)
                        bytes.write(buffer, 0, count)
                    }
                    JSONObject(bytes.toString("UTF-8"))
                }
            keys.save(
                result.getString("certificate_pem"),
                Instant.parse(result.getString("not_after")),
            )
        } finally {
            connection.disconnect()
        }
    }

    // セッションAPIは管理端末が有効なら未ログインでも200を返す。
    fun authorized(): Boolean =
        try {
            val connection = open(verifiedNetwork(), "/admin/v1/session", keys.credentials())
            try {
                connection.connect()
                checkPeer(connection)
                connection.responseCode == 200
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            false
        }

    /** 管理 API（管理セッションの Cookie・CSRF・mTLS）。答えの状態と JSON を返す。 */
    fun admin(
        method: String,
        path: String,
        body: JSONObject?,
        cookie: String,
        csrf: String,
    ): Pair<Int, JSONObject> {
        require(path.startsWith("/admin/v1/"))
        val connection = open(verifiedNetwork(), path, keys.credentials())
        try {
            connection.requestMethod = method
            connection.setRequestProperty("Cookie", cookie)
            connection.setRequestProperty("Accept", "application/json")
            if (method != "GET") {
                connection.setRequestProperty("X-CSRF-Token", csrf)
                connection.setRequestProperty("Origin", policy.origin)
            }
            val payload = body?.toString()?.toByteArray(Charsets.UTF_8)
            if (payload != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setFixedLengthStreamingMode(payload.size)
            }
            connection.connect()
            checkPeer(connection)
            payload?.let { data -> connection.outputStream.use { it.write(data) } }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val text =
                stream?.use { input ->
                    val bytes = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        check(bytes.size() + count <= 1_048_576)
                        bytes.write(buffer, 0, count)
                    }
                    bytes.toString("UTF-8")
                }.orEmpty()
            return status to (runCatching { JSONObject(text) }.getOrNull() ?: JSONObject())
        } finally {
            connection.disconnect()
        }
    }

    fun enroll(
        code: String,
        label: String,
    ) {
        require(DevicePolicy.validCode(code))
        require(label.isNotBlank() && label.codePointCount(0, label.length) <= 100)
        check(keys.certificate() == null) { "登録済みです" }
        submit(
            "/admin/v1/devices/enroll",
            JSONObject().put("code", code).put("label", label).put("csr_pem", keys.csr()),
            null,
            201,
        )
    }

    fun renew() {
        val credentials = keys.credentials()
        if (!DevicePolicy.needsRenewal(Instant.now(), credentials.certificate.notAfter.toInstant())) {
            return
        }
        submit(
            "/admin/v1/devices/renew",
            JSONObject().put("csr_pem", keys.csr()),
            credentials,
            200,
        )
    }
}

private class ClientKeyManager(
    private val credentials: Credentials,
) : X509ExtendedKeyManager() {
    private val alias = "device"

    private fun supports(types: Array<out String>?): Boolean = types?.any { it == "EC" || it.startsWith("EC_") } == true

    override fun getClientAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = if (keyType != null && supports(arrayOf(keyType))) arrayOf(alias) else null

    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = alias.takeIf { supports(keyType) }

    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String? = alias.takeIf { supports(keyType) }

    override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
        if (alias == this.alias) arrayOf(credentials.certificate) else null

    override fun getPrivateKey(alias: String?): PrivateKey? = credentials.key.takeIf { alias == this.alias }

    override fun getServerAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = null

    override fun chooseServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = null
}
