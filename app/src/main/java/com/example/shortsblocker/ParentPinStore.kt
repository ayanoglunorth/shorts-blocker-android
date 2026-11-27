package com.example.shortsblocker

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

class ParentPinStore(context: Context) {

    sealed class VerificationResult {
        data object Success : VerificationResult()
        data class Locked(val remainingMillis: Long) : VerificationResult()
        data object Incorrect : VerificationResult()
    }

    private data class PinRecord(
        val salt: ByteArray,
        val hash: ByteArray,
        val hashAlgorithm: String,
        val failedAttempts: Int,
        val lockedUntil: Long
    )

    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = readRecord() != null

    fun create(pin: CharArray): Boolean {
        return runCatching {
            val salt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }
            val hashAlgorithm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) HASH_ALGORITHM_SHA256 else HASH_ALGORITHM_SHA1
            val record = PinRecord(salt, deriveHash(pin, salt, hashAlgorithm), hashAlgorithm, 0, 0L)
            writeRecord(record)
        }.getOrDefault(false)
    }

    fun verify(pin: CharArray): VerificationResult {
        val record = readRecord() ?: return VerificationResult.Incorrect
        val now = System.currentTimeMillis()
        if (record.lockedUntil > now) {
            return VerificationResult.Locked(record.lockedUntil - now)
        }

        val matches = runCatching { deriveHash(pin, record.salt, record.hashAlgorithm).contentEquals(record.hash) }.getOrDefault(false)
        return runCatching {
            if (matches) {
                if (writeRecord(record.copy(failedAttempts = 0, lockedUntil = 0L))) VerificationResult.Success else VerificationResult.Incorrect
            } else {
                val attempts = record.failedAttempts + 1
                val lockedUntil = if (attempts >= MAX_FAILED_ATTEMPTS) now + LOCK_DURATION_MS else 0L
                val updated = record.copy(failedAttempts = if (lockedUntil > 0) 0 else attempts, lockedUntil = lockedUntil)
                if (writeRecord(updated) && lockedUntil > 0) VerificationResult.Locked(LOCK_DURATION_MS) else VerificationResult.Incorrect
            }
        }.getOrDefault(VerificationResult.Incorrect)
    }

    fun clear(): Boolean = preferences.edit().remove(KEY_ENCRYPTED_RECORD).commit()

    private fun readRecord(): PinRecord? {
        val encrypted = preferences.getString(KEY_ENCRYPTED_RECORD, null) ?: return null
        return runCatching {
            val raw = decrypt(encrypted).split("|")
            require(raw.size == 5)
            PinRecord(
                Base64.decode(raw[0], Base64.NO_WRAP),
                Base64.decode(raw[1], Base64.NO_WRAP),
                raw[2],
                raw[3].toInt(),
                raw[4].toLong()
            )
        }.getOrElse {
            clear()
            null
        }
    }

    private fun writeRecord(record: PinRecord): Boolean {
        val plainText = listOf(
            Base64.encodeToString(record.salt, Base64.NO_WRAP),
            Base64.encodeToString(record.hash, Base64.NO_WRAP),
            record.hashAlgorithm,
            record.failedAttempts.toString(),
            record.lockedUntil.toString()
        ).joinToString("|")
        return preferences.edit().putString(KEY_ENCRYPTED_RECORD, encrypt(plainText)).commit()
    }

    private fun deriveHash(pin: CharArray, salt: ByteArray, algorithm: String): ByteArray {
        val spec = PBEKeySpec(pin, salt, PBKDF2_ITERATIONS, HASH_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        require(bytes.size > GCM_IV_LENGTH)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, bytes.copyOfRange(0, GCM_IV_LENGTH)))
        return String(cipher.doFinal(bytes.copyOfRange(GCM_IV_LENGTH, bytes.size)), StandardCharsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = javax.crypto.KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build())
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "ParentPinSecurePrefs"
        const val KEY_ENCRYPTED_RECORD = "encrypted_pin_record"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "shorts_blocker_parent_pin_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_LENGTH_BITS = 128
        const val SALT_LENGTH = 16
        const val PBKDF2_ITERATIONS = 600_000
        const val HASH_ALGORITHM_SHA256 = "PBKDF2WithHmacSHA256"
        const val HASH_ALGORITHM_SHA1 = "PBKDF2WithHmacSHA1"
        const val HASH_LENGTH_BITS = 256
        const val MAX_FAILED_ATTEMPTS = 3
        const val LOCK_DURATION_MS = 30_000L
    }
}
