package com.rich.chester_app.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendCryptoTest {
    private val key = hex(
        "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff",
    )

    @Test
    fun decryptsLegacyStoredCiphertext() {
        val cipher = AesGcmFieldCipher(key)
        val value = "enc:v1:AAECAwQFBgcICQoLdHnWXSUnqZuqVAKMUKFJWwtG03jaE-oQPHUef8ZQr126jl4"
        assertEquals("backend-compat-test", cipher.decrypt(value))
    }

    @Test
    fun encryptsWithVersionedPrefixAndRoundTripsUnicode() {
        val cipher = AesGcmFieldCipher(key)
        val encrypted = cipher.encrypt("Reunión técnica — 100% remoto")
        assertTrue(encrypted.startsWith(CIPHERTEXT_PREFIX))
        assertEquals("Reunión técnica — 100% remoto", cipher.decrypt(encrypted))
        assertEquals(encrypted, cipher.encrypt(encrypted))
    }

    @Test
    fun managedCipherCanDecryptPreviousRotationKey() {
        val oldKey = hex("ff112233445566778899aabbccddeeff00112233445566778899aabbccddeeff")
        val oldCipher = AesGcmFieldCipher(oldKey)
        val activeCipher = AesGcmFieldCipher(key)
        val encrypted = oldCipher.encrypt("stored-before-rotation")
        val managed = ManagedFieldCipher(activeCipher, listOf(activeCipher, oldCipher))
        assertEquals("stored-before-rotation", managed.decrypt(encrypted))
    }

    @Test(expected = DataEncryptionException::class)
    fun rejectsCiphertextFromUnknownKey() {
        val otherKey = hex("aa112233445566778899aabbccddeeff00112233445566778899aabbccddeeff")
        AesGcmFieldCipher(otherKey).decrypt(
            "enc:v1:AAECAwQFBgcICQoLdHnWXSUnqZuqVAKMUKFJWwtG03jaE-oQPHUef8ZQr126jl4",
        )
    }

    private fun hex(value: String): ByteArray =
        value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
