package com.arunhistory.store.admin

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.openssl.PEMParser
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder
import org.bouncycastle.pkcs.PKCS10CertificationRequest
import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import java.time.Instant
import java.util.Date

class AdminPolicyTest {
    private val policy = AdminPolicy("admin.example.ts.net", "153.115.12.103")
    private val expiry = Instant.parse("2027-12-11T00:00:00Z")

    @Test
    fun wp11_01_csr() {
        val pair =
            KeyPairGenerator.getInstance("EC").run {
                initialize(ECGenParameterSpec("secp256r1"))
                generateKeyPair()
            }
        val pem = Csr.create(pair.public, pair.private)
        val csr = PEMParser(pem.reader()).use { it.readObject() as PKCS10CertificationRequest }
        assertEquals("CN=A Store Admin Device", csr.subject.toString())
        assertArrayEquals(pair.public.encoded, csr.subjectPublicKeyInfo.encoded)
        assertEquals("1.2.840.10045.4.3.2", csr.signatureAlgorithm.algorithm.id)
        assertTrue(csr.isSignatureValid(JcaContentVerifierProviderBuilder().build(pair.public)))
    }

    @Test
    fun wp11_02_validCode() {
        assertTrue(DevicePolicy.validCode("01234567"))
    }

    @Test
    fun wp11_03_invalidCode() {
        listOf("1234567", "123456789", "1234abcd", "１２３４５６７８", "12345678 ").forEach {
            assertFalse(DevicePolicy.validCode(it))
        }
    }

    @Test
    fun wp11_04_otherHost() {
        assertEquals(Navigation.ADMIN, policy.navigation(policy.home, null, true))
        listOf(
            "https://evil.ts.net:8443/admin/",
            "https://admin.example.ts.net.evil.test:8443/admin/",
            "https://evil.test@admin.example.ts.net:8443/admin/",
            "https://admin.example.ts.net:8443/admin/%2e%2e/private",
            "https://admin.example.ts.net:8443/private",
        ).forEach {
            assertEquals(Navigation.BLOCK, policy.navigation(it, policy.home, true))
        }
        val current = policy.origin + "/admin/github"
        val manifest = "https://153.115.12.103/v1/github/manifest-start?state=" + "a".repeat(43)
        assertEquals(Navigation.CUSTOM_TAB, policy.navigation(manifest, current, true))
        assertEquals(Navigation.BLOCK, policy.navigation(manifest, current, false))
        assertEquals(Navigation.BLOCK, policy.navigation(manifest, policy.home, true))
        val install = "https://github.com/apps/fixture/installations/new"
        assertEquals(Navigation.CUSTOM_TAB, policy.navigation(install, current, true))
        assertEquals(Navigation.BLOCK, policy.navigation("$install?extra=1", current, true))
    }

    @Test
    fun wp11_05_plainHttp() {
        assertEquals(
            Navigation.BLOCK,
            policy.navigation("http://admin.example.ts.net:8443/admin/", null, true),
        )
    }

    @Test
    fun wp11_06_wrongPort() {
        listOf("https://admin.example.ts.net/admin/", "https://admin.example.ts.net:8444/admin/")
            .forEach { assertEquals(Navigation.BLOCK, policy.navigation(it, null, true)) }
    }

    @Test
    fun wp11_07_wrongCertificateName() {
        val generator =
            KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"))
            }
        val ca = generator.generateKeyPair()
        val leaf = generator.generateKeyPair()
        val issuer = X500Name("CN=Fixture CA")
        val subject = X500Name("CN=Fixture Leaf")
        val from = Date.from(expiry.minus(Duration.ofDays(1)))
        val until = Date.from(expiry.plus(Duration.ofDays(1)))
        val converter = JcaX509CertificateConverter()
        val signer = JcaContentSignerBuilder("SHA256withECDSA").build(ca.private)
        val issuerCert =
            converter.getCertificate(
                JcaX509v3CertificateBuilder(
                    issuer,
                    BigInteger.ONE,
                    from,
                    until,
                    issuer,
                    ca.public,
                ).addExtension(Extension.basicConstraints, true, BasicConstraints(0)).build(signer),
            )
        val leafCert =
            converter.getCertificate(
                JcaX509v3CertificateBuilder(
                    issuer,
                    BigInteger.TWO,
                    from,
                    until,
                    subject,
                    leaf.public,
                ).addExtension(
                    Extension.subjectAlternativeName,
                    false,
                    GeneralNames(GeneralName(GeneralName.dNSName, "evil.ts.net")),
                ).build(JcaContentSignerBuilder("SHA256withECDSA").build(ca.private)),
            )
        leafCert.verify(ca.public)
        val chain = listOf(leafCert, issuerCert)
        assertFalse(ServerIdentity.verify("admin.example.ts.net", chain))
        assertTrue(ServerIdentity.verify("evil.ts.net", chain))
        assertFalse(ServerIdentity.verify("evil.ts.net.example", chain))
        assertFalse(ServerIdentity.verify("evil.ts.net", emptyList()))
    }

    @Test
    fun wp11_08_renew30Days() {
        assertTrue(DevicePolicy.needsRenewal(expiry.minus(Duration.ofDays(30)), expiry))
        assertFalse(DevicePolicy.needsRenewal(expiry, expiry))
    }

    @Test
    fun wp11_09_noRenew31Days() {
        assertFalse(DevicePolicy.needsRenewal(expiry.minus(Duration.ofDays(31)), expiry))
    }

    @Test
    fun wp11_10_backgroundFiveMinutes() {
        assertTrue(DevicePolicy.needsUnlock(1000, 301000))
    }

    @Test
    fun wp11_11_backgroundFourMinutes() {
        assertFalse(DevicePolicy.needsUnlock(1000, 241000))
    }

    @Test
    fun wp11_12_tailnetDisconnected() {
        val addresses = listOf(InetAddress.getByName("100.64.0.1"))
        assertFalse(DevicePolicy.tailnetAvailable(false, addresses, true))
        assertFalse(DevicePolicy.tailnetAvailable(true, addresses, false))
        assertFalse(DevicePolicy.tailnetAvailable(true, listOf(InetAddress.getByName("192.0.2.1")), true))
        assertTrue(DevicePolicy.tailnetAvailable(true, addresses, true))
    }
}
