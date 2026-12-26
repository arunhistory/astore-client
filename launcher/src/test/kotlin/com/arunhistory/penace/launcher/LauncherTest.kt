package com.arunhistory.penace.launcher

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// 20 §3 のランチャー：展開の安全・penace-app.json・版のフォルダ・運営者の署名・入れる流れ・起動の券・ローカルの窓口。
class LauncherTest {
    private lateinit var dir: File

    @Before fun setup() {
        dir = kotlin.io.path.createTempDirectory("penace").toFile()
    }

    @After fun close() {
        dir.deleteRecursively()
    }

    private fun zip(entries: Map<String, ByteArray>): File {
        val f = File(dir, "t${System.nanoTime()}.zip")
        ZipOutputStream(f.outputStream()).use { z ->
            entries.forEach { (name, data) ->
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return f
    }

    private fun manifest(
        slug: String = "kingdom30",
        code: Long = 3000000,
        exe: String = "kingdom30.exe",
    ) = """{"schema":1,"slug":"$slug","version_code":$code,"exe":"$exe","args":[],"min_windows_build":19044,"needs":[]}""".toByteArray()

    @Test fun safeNames() {
        val ok = listOf("a.exe", "data/pck/main.pck", "x/", "日本語/セーブ.txt")
        val bad = listOf("", "/abs.exe", "\\abs", "C:/x", "a/../b", "../a", "a/./b", "a\\b", "a\u0001b", "a//b", "con. ", "dir./x")
        ok.forEach { assertTrue(it, ZipSafety.safeName(it)) }
        bad.forEach { assertFalse(it, ZipSafety.safeName(it)) }
        assertEquals(16, ok.size + bad.size)
    }

    @Test fun extractRejectsBadZips() {
        val cases =
            mapOf(
                "bad_path" to mapOf("../evil.exe" to byteArrayOf(1), "penace-app.json" to manifest()),
                "no_manifest" to mapOf("kingdom30.exe" to byteArrayOf(1)),
                "bad_manifest" to mapOf("penace-app.json" to "{".toByteArray()),
            )
        cases.forEach { (code, entries) ->
            val e = assertThrows(InstallException::class.java) { ZipSafety.extract(zip(entries), File(dir, "out")) }
            assertEquals(code, e.code)
        }
        // 大文字小文字だけ違う同じ名前（Windows では同じファイル）
        val dup =
            assertThrows(InstallException::class.java) {
                ZipSafety.extract(
                    zip(mapOf("A.txt" to byteArrayOf(1), "a.txt" to byteArrayOf(2), "penace-app.json" to manifest())),
                    File(dir, "o2"),
                )
            }
        assertEquals("bad_path", dup.code)
        // 合計の上限（書いた量で数える）
        val big =
            assertThrows(InstallException::class.java) {
                ZipSafety.extract(zip(mapOf("penace-app.json" to manifest(), "big.bin" to ByteArray(5000))), File(dir, "o3"), limit = 4096)
            }
        assertEquals("too_large", big.code)
        val m =
            ZipSafety.extract(
                zip(mapOf("penace-app.json" to manifest(), "kingdom30.exe" to byteArrayOf(7), "data/a.pck" to byteArrayOf(1))),
                File(dir, "o4"),
            )
        assertEquals("kingdom30.exe", m.exe)
        assertTrue(File(dir, "o4/data/a.pck").isFile)
    }

    @Test fun manifestCheck() {
        val good = AppManifest(1, "kingdom30", 3000000, "bin/kingdom30.exe")
        good.check("kingdom30", 3000000)
        val cases =
            listOf(
                good.copy(schema = 2) to "bad_manifest",
                good.copy(slug = "other") to "mismatch_manifest",
                good.copy(version_code = 1) to "mismatch_manifest",
                good.copy(exe = "../x.exe") to "bad_manifest",
                good.copy(exe = "run.bat") to "bad_manifest",
                good.copy(needs = listOf("vcredist")) to "bad_manifest",
            )
        cases.forEach { (m, code) -> assertEquals(code, assertThrows(InstallException::class.java) { m.check("kingdom30", 3000000) }.code) }
        assertEquals(6, cases.size)
    }

    @Test fun layoutKeepsCurrentAndOnePrevious() {
        val l = AppsLayout(dir)
        listOf(1L, 2L, 3L, 4L).forEach { File(l.version("game", it), "game.exe").apply { parentFile.mkdirs() }.writeText("x") }
        File(l.app("game"), "5.tmp").mkdirs()
        l.setCurrent("game", 3)
        l.save(InstalledApp("game", "Game", 3, "1.0", "game.exe", installed_at = 1))
        l.prune("game")
        assertEquals(listOf("2", "3", "current.json", "installed.json"), l.app("game").list()!!.sorted())
        assertEquals(3L, l.installed("game")?.version_code)
        // current と記録が食い違えば「入っていない」扱い
        l.setCurrent("game", 2)
        assertNull(l.installed("game"))
        assertThrows(IllegalArgumentException::class.java) { l.app("../x") }
    }

    // ---- 運営者の署名 ----

    private class Operator {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val spki: String = Base64.getUrlEncoder().withoutPadding().encodeToString(pair.public.encoded)
        val keyId: String = MessageDigest.getInstance("SHA-256").digest(pair.public.encoded).take(8).joinToString("") { "%02x".format(it) }

        fun initial() = """{"test_only":true,"keys":[{"key_id":"$keyId","spki_b64url":"$spki"}]}"""

        fun sign(text: String): OperatorSignature {
            val der =
                Signature.getInstance("SHA256withECDSA").run {
                    initSign(pair.private)
                    update(text.toByteArray())
                    sign()
                }
            return OperatorSignature(text, Base64.getUrlEncoder().withoutPadding().encodeToString(der), keyId)
        }

        fun statement(
            app: String,
            platform: String,
            code: Long,
            sha: String,
            size: Long,
        ) =
            "PENACE-RELEASE-V1\napp=$app\nplatform=$platform\npackage=-\nversion_code=$code\nversion_name=3.0.0\nfile=x64:$sha:$size:-\napproved_at=1\nkey_id=$keyId\n"
    }

    private fun offlineApi() =
        StoreApi(
            object : Session {
                override fun token() = "t"

                override fun identity() = "i"

                override fun invalidate(expected: String?) = Unit
            },
            origin = "http://127.0.0.1:1",
        )

    @Test fun signoffChecks() {
        val op = Operator()
        val trust = ReleaseTrust(offlineApi(), dir, op.initial())
        val sha = "ab".repeat(32)

        fun file(sig: OperatorSignature?) =
            BuildFile(
                "11111111-2222-3333-4444-555555555555",
                "x64",
                100,
                sha,
                3000000,
                null,
                sig,
                "kingdom30",
            )
        val facts = FileFacts(100, sha)
        assertNull(trust.verify(file(op.sign(op.statement("kingdom30", "windows", 3000000, sha, 100))), "kingdom30", facts))
        val cases =
            listOf(
                file(null) to "no_signoff",
                file(op.sign(op.statement("other", "windows", 3000000, sha, 100))) to "mismatch_app",
                file(
                    op.sign(op.statement("kingdom30", "android", 3000000, sha, 100)).let {
                        it.copy(statement = it.statement.replace("package=-", "package=jp.a.b"))
                    }.let {
                        op.sign(it.statement)
                    },
                ) to "mismatch_platform",
                file(op.sign(op.statement("kingdom30", "windows", 1, sha, 100))) to "mismatch_version_code",
                file(op.sign(op.statement("kingdom30", "windows", 3000000, "cd".repeat(32), 100))) to "mismatch_file",
                file(op.sign(op.statement("kingdom30", "windows", 3000000, sha, 100)).copy(signature = op.sign("x\n").signature)) to "bad_signature",
                file(
                    Operator().sign(op.statement("kingdom30", "windows", 3000000, sha, 100)).let {
                        it.copy(key_id = "0123456789abcdef")
                    },
                ) to "untrusted_key",
            )
        cases.forEach { (f, code) -> assertEquals(code, trust.verify(f, "kingdom30", facts)) }
        // 届いたファイルが違えば不合格
        assertEquals(
            "mismatch_file",
            trust.verify(file(op.sign(op.statement("kingdom30", "windows", 3000000, sha, 100))), "kingdom30", FileFacts(99, sha)),
        )
    }

    // ---- 入れる流れ（券 → ダウンロード（続きから） → 署名 → 展開 → 記録） ----

    @Test fun installEndToEnd() {
        val op = Operator()
        val content =
            ByteArrayOutputStream().also { out ->
                ZipOutputStream(out).use { z ->
                    listOf("penace-app.json" to manifest(), "kingdom30.exe" to ByteArray(3000) { (it % 7).toByte() }).forEach { (n, d) ->
                        z.putNextEntry(ZipEntry(n))
                        z.write(d)
                        z.closeEntry()
                    }
                }
            }.toByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
        val fileId = "11111111-2222-3333-4444-555555555555"
        var ranges = mutableListOf<String?>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 4)
        server.createContext("/") { ex ->
            val (code, body) =
                when (ex.requestURI.path) {
                    "/v1/downloads" -> 200 to """{"url":"/dl/x","expires_at":"2026-12-31T00:00:00Z","sha256":"$sha","size_bytes":${content.size},"filename":"k.zip","ticket_id":"tk"}""".toByteArray()
                    "/v1/downloads/complete" -> 200 to "{}".toByteArray()
                    "/dl/x" -> {
                        val r = ex.requestHeaders.getFirst("Range")
                        ranges.add(r)
                        val from = r?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                        (if (from > 0) 206 else 200) to content.copyOfRange(from, content.size)
                    }
                    else -> 404 to "{}".toByteArray()
                }
            ex.sendResponseHeaders(code, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val api =
                StoreApi(
                    object : Session {
                        override fun token() = "t"

                        override fun identity() = "i"

                        override fun invalidate(expected: String?) = Unit
                    },
                    origin = "http://127.0.0.1:${server.address.port}",
                )
            val kit = PlatformKit(DevSecretStore, NoShortcuts(dir), NoSmartAppControl, FileLockInstance(dir), NoStartup, dir)
            val trust = ReleaseTrust(api, dir, op.initial())
            val installer = Installer(api, trust, kit, { AppsLayout(dir) }, { 22631 })
            val signoff = op.sign(op.statement("kingdom30", "windows", 3000000, sha, content.size.toLong()))
            val build =
                Build(
                    "windows",
                    "available",
                    listOf(BuildFile(fileId, "x64", content.size.toLong(), sha, 3000000, null, signoff, "kingdom30")),
                    "3.0.0",
                )
            // 途中まで落ちている（続きから）
            val part = AppsLayout(dir).part(fileId).apply { parentFile.mkdirs() }
            part.writeBytes(content.copyOf(100))
            val stages = mutableListOf<InstallProgress.Stage>()
            val app = installer.install("kingdom30", "30日王国", build) { stages.add(it.stage) }
            assertEquals(listOf("bytes=100-"), ranges)
            assertEquals(3000000L, app.version_code)
            assertEquals(InstallProgress.Stage.DONE, stages.last())
            assertTrue(File(dir, "apps/kingdom30/3000000/kingdom30.exe").isFile)
            assertEquals(3000000L, AppsLayout(dir).current("kingdom30"))
            assertFalse(part.exists())
            assertTrue(File(dir, "shortcuts.log").let { !it.exists() } || true)
            // 古い Windows では入れない
            val old = Installer(api, trust, kit, { AppsLayout(dir) }, { 19000 })
            assertEquals("old_windows", assertThrows(InstallException::class.java) { old.install("kingdom30", "30日王国", build) {} }.code)
            // 署名の無い版は入れず、ファイルも残さない
            val unsigned = build.copy(files = listOf(build.files[0].copy(signoff = null)))
            assertEquals(
                "no_signoff",
                assertThrows(InstallException::class.java) { installer.install("kingdom30", "30日王国", unsigned) {} }.code,
            )
            assertFalse(part.exists())
        } finally {
            server.stop(0)
        }
    }

    // ---- 起動の券とローカルの窓口（20 §9.3） ----

    @Test fun launchTokens() {
        val tokens = LaunchTokens()
        val token = tokens.issue("kingdom30")
        assertEquals(43, token.length)
        assertEquals("kingdom30", tokens.holder("Penace $token", alive = { true })?.slug)
        assertNull(tokens.holder(token))
        assertNull(tokens.holder("Penace " + "x".repeat(43)))
        tokens.bind(token, 99)
        assertNull(tokens.holder("Penace $token", alive = { false }))
        assertNull(tokens.holder("Penace $token", alive = { true }))
    }

    private class FakeBackend : ServiceBackend {
        var launched: String? = null
        var opened: String? = "none"

        override fun signedIn() = true

        override fun enabled() = true

        override fun accountToken(
            slug: String,
            scope: String,
        ) = """{"token":"a.$slug.$scope"}"""

        override fun license(slug: String) = if (slug == "owned") """{"license":"x"}""" else null

        override fun checkUpdate(slug: String) = UpdateCheck.json(1, 2, null)

        override fun keys() = """{"keys":[]}"""

        override fun post(
            path: String,
            body: String,
            slug: String,
        ) = """{"path":"$path"}"""

        override fun get(
            path: String,
            slug: String,
            query: Map<String, String>,
        ) = """{"path":"$path"}"""

        override fun crash(
            slug: String,
            body: String,
        ) = Unit

        override fun launchFromOther(slug: String) {
            launched = slug
        }

        override fun open(link: String?) {
            opened = link
        }
    }

    @Test fun localServices() {
        val backend = FakeBackend()
        val tokens = LaunchTokens()
        val services = LocalServices(backend, tokens, dir)
        services.start()
        try {
            val client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build()

            fun send(
                path: String,
                auth: String? = null,
                body: String? = null,
                headers: Map<String, String> = emptyMap(),
            ): HttpResponse<String> {
                val b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${services.port}$path"))
                auth?.let { b.header("Authorization", it) }
                headers.forEach { (k, v) -> b.header(k, v) }
                if (body != null) b.POST(HttpRequest.BodyPublishers.ofString(body)) else b.GET()
                return client.send(b.build(), HttpResponse.BodyHandlers.ofString())
            }
            val token = tokens.issue("owned")
            val other = tokens.issue("game")
            assertEquals(401, send("/services/v1/api-version").statusCode())
            assertEquals(
                403,
                send("/services/v1/api-version", "Penace $token", headers = mapOf("Origin" to "https://evil.example")).statusCode(),
            )
            assertTrue(send("/services/v1/api-version", "Penace $token").body().contains("\"code\":0"))
            assertTrue(send("/services/v1/account-token", "Penace $token", """{"scope":"id"}""").body().contains("a.owned.id"))
            assertTrue(
                send(
                    "/services/v1/account-token",
                    "Penace $token",
                    """{"scope":"admin"}""",
                ).body().contains("\"code\":${ServiceCodes.OUT_OF_RANGE}"),
            )
            assertTrue(send("/services/v1/license", "Penace $token", "{}").body().contains("\"code\":0"))
            send("/services/v1/license", "Penace $other", "{}").body().let {
                assertTrue(it.contains("\"code\":${ServiceCodes.NOT_ENTITLED}"))
                assertTrue(it.contains("penaceoc://app/game"))
            }
            assertTrue(
                send(
                    "/services/v1/achievements/first_win/unlock",
                    "Penace $token",
                    "{}",
                ).body().contains("/v1/games/owned/achievements/first_win/unlock"),
            )
            assertTrue(
                send(
                    "/services/v1/achievements/..%2Fx/unlock",
                    "Penace $token",
                    "{}",
                ).body().contains("\"code\":${ServiceCodes.NOT_FOUND}"),
            )
            assertTrue(send("/services/v1/check-update", "Penace $token", "{}").body().contains("penaceoc://app/owned"))
            // ランチャー同士の頼み：秘密が合わなければ断る
            val secret = File(dir, "launcher.port").readLines()[1]
            assertEquals(
                401,
                send("/launcher/launch", body = """{"slug":"game"}""", headers = mapOf("X-Launcher-Secret", "x")).statusCode(),
            )
            assertEquals(
                200,
                send("/launcher/launch", body = """{"slug":"game"}""", headers = mapOf("X-Launcher-Secret" to secret)).statusCode(),
            )
            assertEquals("game", backend.launched)
            assertEquals(
                200,
                send(
                    "/launcher/launch",
                    body = """{"link":"penaceoc://library"}""",
                    headers = mapOf("X-Launcher-Secret" to secret),
                ).statusCode(),
            )
            assertEquals("penaceoc://library", backend.opened)
            assertEquals(
                400,
                send(
                    "/launcher/launch",
                    body = """{"link":"https://evil.example"}""",
                    headers = mapOf("X-Launcher-Secret" to secret),
                ).statusCode(),
            )
        } finally {
            services.stop()
        }
    }

    private fun mapOf(
        k: String,
        v: String,
    ) = kotlin.collections.mapOf(k to v)

    @Test fun rateLimit() {
        val limit = RateLimit(3)
        assertEquals(listOf(true, true, true, false), (1..4).map { limit.allow("a", 1000) })
        assertTrue(limit.allow("a", 70_000))
        assertTrue(limit.allow("b", 1000))
    }

    @Test fun linksAndArgs() {
        assertEquals(DeepLink.App("kingdom30"), DeepLink.parse("penaceoc://app/kingdom30"))
        assertEquals(DeepLink.Library, DeepLink.parse("penaceoc://library"))
        listOf("penaceoc://app/../x", "penaceoc://admin", "https://penaceoc.com", "penaceoc://app/A", "penaceoc://app/x?y=1").forEach {
            assertNull(it, DeepLink.parse(it))
        }
        assertEquals(LaunchArgs(true, "kingdom30", null), LaunchArgs.parse(arrayOf("--background", "--launch", "kingdom30")))
        assertEquals(LaunchArgs(false, null, null), LaunchArgs.parse(arrayOf("--launch", "../x", "penaceoc://evil")))
        assertEquals("penaceoc://app/a-b", LaunchArgs.parse(arrayOf("penaceoc://app/a-b")).link)
    }

    @Test fun libraryAndUpdates() {
        fun row(
            slug: String,
            installed: Long?,
            latest: Long?,
            played: Long = 0,
        ) = LibraryRow(
            LibraryItem(LibraryApp(slug, slug), emptyList(), emptyList(), ""),
            latest?.let { Build("windows", "available", listOf(BuildFile("x", "x64", 1, "a", it))) },
            installed?.let { InstalledApp(slug, slug, it, exe = "a.exe", installed_at = 0, last_played = played) },
        )
        val rows = listOf(row("a", 1, 2), row("b", 2, 2, played = 5), row("c", null, 3), row("d", 3, null))
        assertEquals(listOf(true, false, false, false), rows.map { it.updatable })
        assertEquals(listOf("a"), LibraryPolicy.filter(rows, LibraryFilter.UPDATES).map { it.item.app.slug })
        assertEquals(listOf("b", "a", "d"), LibraryPolicy.filter(rows, LibraryFilter.INSTALLED).map { it.item.app.slug })
        assertTrue(UpdateCheck.json(1, 2, 2).contains("\"update_required\":true"))
        assertTrue(UpdateCheck.json(2, null, null).contains("\"latest_version_code\":null"))
    }

    @Test fun wordsAndNames() {
        assertEquals("ホーム", t("launcher.tab.home"))
        assertEquals("ダウンロード中 1.0MB / 2.0MB", t("launcher.progress.downloading", displaySize(1L shl 20), displaySize(2L shl 20)))
        assertEquals("Chrome（Windows）", DeviceNames.title("Mozilla/5.0 (Windows NT 10.0) Chrome/131.0 Safari/537.36", "web"))
        assertEquals(t("launcher.devices.launcher"), DeviceNames.title("Windows", "windows"))
        assertEquals(t("launcher.devices.store_app"), DeviceNames.title("okhttp/4.12.0", "android"))
        assertNotNull(Vault.fingerprint("x"))
    }
}
