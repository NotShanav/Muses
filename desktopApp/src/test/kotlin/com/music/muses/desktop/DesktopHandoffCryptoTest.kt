package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** HANDOFF H7: the pairing proof and the sealing of every message, including what must be refused. */
class DesktopHandoffCryptoTest {

    private class Pair2(val secretPhone: ByteArray, val secretDesktop: ByteArray, val tagOk: Boolean)

    private fun pair(codePhone: String, codeDesktop: String): Pair2 {
        val d = HandoffCrypto.newKeyPair(); val p = HandoffCrypto.newKeyPair()
        val dPub = d.public.encoded; val pPub = p.public.encoded
        val zP = HandoffCrypto.agree(p.private, HandoffCrypto.decodePublic(dPub))
        val zD = HandoffCrypto.agree(d.private, HandoffCrypto.decodePublic(pPub))
        val tagP = HandoffCrypto.pairTag(HandoffCrypto.pairKey(zP, codePhone), "phone", pPub, dPub)
        val tagD = HandoffCrypto.pairTag(HandoffCrypto.pairKey(zD, codeDesktop), "phone", pPub, dPub)
        return Pair2(HandoffCrypto.deviceSecret(zP, pPub, dPub), HandoffCrypto.deviceSecret(zD, pPub, dPub), HandoffCrypto.equal(tagP, tagD))
    }

    @Test
    fun theRightCodeGivesTheSameSecretOnBothSides() {
        val r = pair("123456", "123456")
        assertTrue(r.tagOk)
        assertTrue(r.secretPhone.contentEquals(r.secretDesktop))
        assertEquals(32, r.secretPhone.size)
    }

    @Test
    fun aWrongCodeFailsTheProof() {
        assertTrue(!pair("123456", "654321").tagOk)
    }

    @Test
    fun sealedMessagesOpenOnlyForTheirOwnRouteDeviceAndSecret() {
        val secret = ByteArray(32) { it.toByte() }
        val sealed = HandoffCrypto.seal(secret, "req|state|d1", "now playing".toByteArray())
        assertEquals("now playing", String(HandoffCrypto.open(secret, "req|state|d1", sealed)!!))
        assertNull(HandoffCrypto.open(secret, "req|time|d1", sealed))
        assertNull(HandoffCrypto.open(secret, "req|state|d2", sealed))
        assertNull(HandoffCrypto.open(secret, "res|state|d1", sealed))
        assertNull(HandoffCrypto.open(ByteArray(32), "req|state|d1", sealed))
    }

    @Test
    fun aTamperedOrGarbageMessageIsRefused() {
        val secret = ByteArray(32) { 5 }
        val raw = HandoffCrypto.decode(HandoffCrypto.seal(secret, "a", "x".toByteArray()))!!
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 1).toByte()
        assertNull(HandoffCrypto.open(secret, "a", HandoffCrypto.encode(raw)))
        assertNull(HandoffCrypto.open(secret, "a", "%%%not base64"))
        assertNull(HandoffCrypto.open(secret, "a", "AAAA"))
    }

    @Test
    fun everyMessageHasItsOwnRandomValue() {
        val secret = ByteArray(32) { 1 }
        val a = HandoffCrypto.ivOf(HandoffCrypto.seal(secret, "a", "x".toByteArray()))
        val b = HandoffCrypto.ivOf(HandoffCrypto.seal(secret, "a", "x".toByteArray()))
        assertTrue(a != null && a != b)
    }
}
