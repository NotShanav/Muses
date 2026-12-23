package com.music.muses.desktop

import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The cryptography of the handoff link. This file is identical on the phone and on the computer
 * (only the package line differs), and uses nothing but what Java and Android already ship.
 *
 * Pairing: both sides make a throwaway P-256 key pair and agree on a shared value Z (ECDH). Z is never
 * sent, so someone who only listens to the pairing learns nothing about it. Each side then proves it
 * knows the 6 digit code shown on the computer by sending an HMAC under a key made from Z and the code.
 * Both sides end up with the same long-term device secret S (also made from Z). The code is not stored
 * anywhere afterwards and is not usable twice.
 *
 * Every later message is sealed with AES-256-GCM under a key made from S. The device secret itself is
 * never sent again. A message that does not open was not made by the paired device, and a reply that
 * does not open was not made by the paired computer, so a stranger who answers the phone's search for
 * the computer on a public network learns nothing and cannot feed it fake data.
 */
internal object HandoffCrypto {

    private val random = SecureRandom()
    private val b64 = Base64.getEncoder()
    private val unb64 = Base64.getDecoder()

    const val SECRET_BYTES = 32
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun newKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"), random)
        return generator.generateKeyPair()
    }

    fun decodePublic(bytes: ByteArray): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))

    fun agree(own: PrivateKey, other: PublicKey): ByteArray {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(own)
        agreement.doPhase(other, true)
        return agreement.generateSecret()
    }

    /** HMAC-SHA256 over the parts, each length-prefixed so that ("ab","c") and ("a","bc") differ. */
    fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        for (part in parts) {
            mac.update(ByteBuffer.allocate(4).putInt(part.size).array())
            mac.update(part)
        }
        return mac.doFinal()
    }

    private fun text(value: String) = value.toByteArray(Charsets.UTF_8)

    fun pairKey(z: ByteArray, code: String): ByteArray = hmac(z, text("muses-pair-v2"), text(code))

    /** [role] is "phone" or "desktop": each side proves it, and one proof cannot stand in for the other. */
    fun pairTag(pairKey: ByteArray, role: String, phonePub: ByteArray, desktopPub: ByteArray): ByteArray =
        hmac(pairKey, text("tag"), text(role), phonePub, desktopPub)

    fun deviceSecret(z: ByteArray, phonePub: ByteArray, desktopPub: ByteArray): ByteArray =
        hmac(z, text("muses-device-v2"), phonePub, desktopPub)

    fun equal(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    fun encode(bytes: ByteArray): String = b64.encodeToString(bytes)

    fun decode(text: String): ByteArray? = runCatching { unb64.decode(text.trim()) }.getOrNull()

    private fun encryptionKey(secret: ByteArray) = SecretKeySpec(hmac(secret, text("enc")), "AES")

    /** Encrypts and authenticates [plain]; [aad] (route, device, direction) is covered but not hidden. */
    fun seal(secret: ByteArray, aad: String, plain: ByteArray): String {
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey(secret), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(text(aad))
        return encode(iv + cipher.doFinal(plain))
    }

    /** The plain bytes, or null when the message is not genuine, was altered, or is for another route. */
    fun open(secret: ByteArray, aad: String, sealed: String): ByteArray? {
        val raw = decode(sealed) ?: return null
        if (raw.size < IV_BYTES + TAG_BITS / 8) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(secret), GCMParameterSpec(TAG_BITS, raw.copyOfRange(0, IV_BYTES)))
            cipher.updateAAD(text(aad))
            cipher.doFinal(raw, IV_BYTES, raw.size - IV_BYTES)
        } catch (_: Exception) {
            null
        }
    }

    /** The random per-message value of a sealed message, used to refuse a replay. */
    fun ivOf(sealed: String): String? =
        decode(sealed)?.takeIf { it.size >= IV_BYTES }?.copyOfRange(0, IV_BYTES)?.let { encode(it) }
}
