package com.arunhistory.penace.sdk

import java.math.BigInteger
import java.security.MessageDigest

/**
 * Ed25519 の署名の確認だけをする小さな実装（RFC 8032 §5.1.7）。
 * Android 13 未満の端末のため（15 §8.1。外部の暗号ライブラリは使わない）。秘密の値は扱わないので速さだけを見ている。
 */
internal object Ed25519 {
    private val p = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val l = BigInteger.ONE.shiftLeft(252).add(BigInteger("27742317777372353535851937790883648493"))
    private val d = BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(p)).mod(p)
    private val i = BigInteger.TWO.modPow(p.subtract(BigInteger.ONE).shiftRight(2), p)

    private data class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

    private val g: Point by lazy {
        val y = BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(p)).mod(p)
        val x = recoverX(y, 0) ?: error("base")
        Point(x, y, BigInteger.ONE, x.multiply(y).mod(p))
    }

    private fun add(
        a: Point,
        b: Point,
    ): Point {
        val aa = a.y.subtract(a.x).multiply(b.y.subtract(b.x)).mod(p)
        val bb = a.y.add(a.x).multiply(b.y.add(b.x)).mod(p)
        val cc = BigInteger.TWO.multiply(a.t).multiply(b.t).multiply(d).mod(p)
        val dd = BigInteger.TWO.multiply(a.z).multiply(b.z).mod(p)
        val e = bb.subtract(aa)
        val f = dd.subtract(cc)
        val gg = dd.add(cc)
        val h = bb.add(aa)
        return Point(e.multiply(f).mod(p), gg.multiply(h).mod(p), f.multiply(gg).mod(p), e.multiply(h).mod(p))
    }

    private fun multiply(
        s: BigInteger,
        point: Point,
    ): Point {
        var q = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
        var r = point
        var n = s
        while (n.signum() > 0) {
            if (n.testBit(0)) q = add(q, r)
            r = add(r, r)
            n = n.shiftRight(1)
        }
        return q
    }

    private fun same(
        a: Point,
        b: Point,
    ): Boolean =
        a.x.multiply(b.z).subtract(b.x.multiply(a.z)).mod(p).signum() == 0 &&
            a.y.multiply(b.z).subtract(b.y.multiply(a.z)).mod(p).signum() == 0

    private fun recoverX(
        y: BigInteger,
        sign: Int,
    ): BigInteger? {
        if (y >= p) return null
        val x2 = y.multiply(y).subtract(BigInteger.ONE).multiply(d.multiply(y).multiply(y).add(BigInteger.ONE).modInverse(p)).mod(p)
        if (x2.signum() == 0) return if (sign == 1) null else BigInteger.ZERO
        var x = x2.modPow(p.add(BigInteger.valueOf(3)).shiftRight(3), p)
        if (x.multiply(x).subtract(x2).mod(p).signum() != 0) x = x.multiply(i).mod(p)
        if (x.multiply(x).subtract(x2).mod(p).signum() != 0) return null
        if (x.testBit(0) != (sign == 1)) x = p.subtract(x)
        return x
    }

    private fun little(bytes: ByteArray) = BigInteger(1, bytes.reversedArray())

    private fun decode(bytes: ByteArray): Point? {
        if (bytes.size != 32) return null
        val sign = (bytes[31].toInt() shr 7) and 1
        val copy = bytes.copyOf().also { it[31] = (it[31].toInt() and 0x7f).toByte() }
        val y = little(copy)
        val x = recoverX(y, sign) ?: return null
        return Point(x, y, BigInteger.ONE, x.multiply(y).mod(p))
    }

    fun verify(
        publicKey: ByteArray,
        message: ByteArray,
        signature: ByteArray,
    ): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        val a = decode(publicKey) ?: return false
        val r = decode(signature.copyOfRange(0, 32)) ?: return false
        val s = little(signature.copyOfRange(32, 64))
        if (s >= l) return false
        val digest = MessageDigest.getInstance("SHA-512")
        digest.update(signature, 0, 32)
        digest.update(publicKey)
        digest.update(message)
        val h = little(digest.digest()).mod(l)
        return same(multiply(s, g), add(r, multiply(h, a)))
    }
}
