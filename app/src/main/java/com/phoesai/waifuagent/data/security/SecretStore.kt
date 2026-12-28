package com.phoesai.waifuagent.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Every secret the user can bring. [storageKey] is the preference name and must stay stable. */
enum class SecretId(val storageKey: String, val label: String) {
    GEMINI_API_KEY("gemini_api_key", "Gemini 2.5 Flash"),
    GROQ_API_KEY("groq_api_key", "Groq Fallback"),
    OPENROUTER_API_KEY("openrouter_api_key", "OpenRouter :free Fallback"),
    TURSO_DB_URL("turso_db_url", "Turso libSQL URL"),
    TURSO_AUTH_TOKEN("turso_auth_token", "Turso Auth Token"),
    TELEGRAM_BOT_TOKEN("telegram_bot_token", "Telegram Bot Token"),
    TELEGRAM_OWNER_ID("telegram_owner_id", "Telegram Owner ID");

    companion object {
        /** The AI provider keys counted by the header badge. */
        val AI_KEYS = listOf(GEMINI_API_KEY, GROQ_API_KEY, OPENROUTER_API_KEY)
    }
}

sealed interface SecretResult<out T> {
    /** Not a data class: a generated toString() would print the secret. */
    class Success<out T>(val value: T) : SecretResult<T> {
        override fun toString() = "Success(redacted)"
    }

    /** [message] is safe to show to the user and never contains a secret. */
    data class Failure(val message: String) : SecretResult<Nothing>
}

/** What is really in storage. [Saved] means the value was decrypted successfully, not just that it exists. */
sealed interface SecretStatus {
    data object NotSet : SecretStatus
    data object Saved : SecretStatus
    data class Error(val message: String) : SecretStatus
}

/**
 * BYOK secrets, encrypted with an AES-256-GCM key that never leaves Android Keystore and stored as
 * Base64(IV + ciphertext) in private preferences.
 *
 * Fails closed: if anything goes wrong the caller gets a [SecretResult.Failure] to display. There is
 * no fallback key and no plaintext path. All functions are safe to call from the main thread.
 */
class SecretStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _statuses = MutableStateFlow<Map<SecretId, SecretStatus>>(emptyMap())

    /** Checked state per secret. An id that is missing from the map has not been checked yet. */
    val statuses: StateFlow<Map<SecretId, SecretStatus>> = _statuses.asStateFlow()

    /** Re-checks every secret by actually decrypting it. */
    suspend fun refresh() = SecretId.entries.forEach { read(it) }

    /** The decrypted value, or null when nothing is stored. */
    suspend fun read(id: SecretId): SecretResult<String?> = exclusive {
        load(id).also { publish(id, it) }
    }

    suspend fun save(id: SecretId, value: String): SecretResult<Unit> = exclusive {
        val result = attempt(SAVE, id) {
            val sealed = encrypt(id, value)
            // Prove it can be read back before it replaces a value that still works.
            if (decrypt(id, sealed) != value) throw GeneralSecurityException("Read-back mismatch")
            persist(id, sealed)
        }
        publish(id, load(id))
        result
    }

    suspend fun clear(id: SecretId): SecretResult<Unit> = exclusive {
        val result = attempt(CLEAR, id) { persist(id, null) }
        publish(id, load(id))
        result
    }

    /** Runs off the main thread, one at a time, and to completion even if the calling screen closes. */
    private suspend fun <T> exclusive(block: () -> T): T =
        withContext(NonCancellable + Dispatchers.IO) { mutex.withLock { block() } }

    private fun load(id: SecretId): SecretResult<String?> = attempt(READ, id) {
        prefs.getString(id.storageKey, null)?.let { decrypt(id, it) }
    }

    private fun publish(id: SecretId, stored: SecretResult<String?>) {
        val status = when (stored) {
            is SecretResult.Failure -> SecretStatus.Error(stored.message)
            is SecretResult.Success -> if (stored.value == null) SecretStatus.NotSet else SecretStatus.Saved
        }
        _statuses.update { it + (id to status) }
    }

    private fun encrypt(id: SecretId, value: String): String {
        // With nothing stored, no ciphertext depends on the old key. Starting fresh is therefore
        // safe, and it is the way out if a phone ever ends up with an unusable Keystore entry.
        val nothingStored = SecretId.entries.none { prefs.contains(it.storageKey) }
        val key = (if (nothingStored) null else existingKey()) ?: createKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(id.associatedData)
        val ciphertext = cipher.doFinal(value.toByteArray())
        if (cipher.iv.size != IV_BYTES) throw GeneralSecurityException("Unexpected IV size")
        return Base64.getEncoder().encodeToString(cipher.iv + ciphertext)
    }

    private fun decrypt(id: SecretId, stored: String): String {
        val blob = try {
            Base64.getDecoder().decode(stored)
        } catch (e: IllegalArgumentException) {
            throw DamagedValueException(e)
        }
        if (blob.size <= IV_BYTES + TAG_BITS / 8) throw DamagedValueException(null)
        val key = existingKey() ?: throw MissingKeyException()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES))
        cipher.updateAAD(id.associatedData)
        return String(cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES))
    }

    /** Writes synchronously and checks the result; null removes the entry. */
    private fun persist(id: SecretId, sealed: String?) {
        val previous = prefs.getString(id.storageKey, null)
        if (prefs.edit().putString(id.storageKey, sealed).commit()) return
        // commit() already changed the in-memory copy, so bring it back in line with the disk.
        prefs.edit().putString(id.storageKey, previous).apply()
        throw NotWrittenException()
    }

    private fun existingKey(): SecretKey? =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(KEY_ALIAS, null) as? SecretKey

    private fun createKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setKeySize(KEY_BITS)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()

    /** Turns every exception, including odd runtime ones from vendor Keystores, into a visible failure. */
    private inline fun <T> attempt(action: String, id: SecretId, block: () -> T): SecretResult<T> =
        try {
            SecretResult.Success(block())
        } catch (e: Exception) {
            // These exceptions describe the Keystore or storage problem and never carry the value.
            Log.e(TAG, "Could not $action ${id.storageKey}", e)
            SecretResult.Failure(explain(action, e))
        }

    private fun explain(action: String, e: Exception): String = when {
        e is NotWrittenException ->
            "Could not $action: the phone's storage rejected the write. Nothing was changed."
        action == READ && e is MissingKeyException ->
            "The encryption key is no longer in Android Keystore. Save the value again or clear it."
        action == READ && (e is DamagedValueException || e is BadPaddingException || e is IllegalBlockSizeException) ->
            "The stored value is damaged or was encrypted with a different key. Save it again or clear it."
        else ->
            "Could not $action: Android Keystore error (${e.javaClass.simpleName}). Try again. If it keeps " +
                "failing, clear every saved value, then save again to create a new key."
    }

    private class NotWrittenException : IOException("SharedPreferences commit returned false")
    private class MissingKeyException : GeneralSecurityException("No key for alias $KEY_ALIAS")
    private class DamagedValueException(cause: Throwable?) : GeneralSecurityException("Malformed stored value", cause)

    private companion object {
        const val TAG = "SecretStore"
        const val READ = "read"
        const val SAVE = "save"
        const val CLEAR = "clear"
        const val PREFS_NAME = "waifu_secure_store" // excluded in res/xml/data_extraction_rules.xml
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "waifu_byok_aes_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val IV_BYTES = 12
        const val TAG_BITS = 128

        /** Shared by all instances, so an activity restart can never race two key creations. */
        val mutex = Mutex()

        /** Ties a ciphertext to its own entry, so stored values cannot be swapped between entries. */
        val SecretId.associatedData get() = storageKey.toByteArray()
    }
}
