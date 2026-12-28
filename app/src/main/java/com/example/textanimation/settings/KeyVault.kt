package com.example.textanimation.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface KeyVault {
    /** Empty when nothing is stored or the stored value can no longer be read. */
    suspend fun get(): String
    suspend fun set(value: String)
}

private const val ALIAS = "provider_api_key"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private val CIPHERTEXT = stringPreferencesKey("api_key_ciphertext")

/** AES-GCM with a key that never leaves AndroidKeyStore; only "iv:ciphertext" is stored. */
class KeystoreKeyVault(private val store: DataStore<Preferences>) : KeyVault {

    override suspend fun get(): String = withContext(Dispatchers.IO) {
        try {
            val stored = store.data.first()[CIPHERTEXT] ?: return@withContext ""
            val (iv, data) = stored.split(':').map { Base64.decode(it, Base64.NO_WRAP) }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            // Keystore providers throw many types; an unreadable key just has to be typed again.
            ""
        }
    }

    override suspend fun set(value: String) {
        withContext(Dispatchers.IO) {
            if (value.isEmpty()) {
                store.edit { it.remove(CIPHERTEXT) }
            } else {
                val cipher = encryptor()
                val data = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
                val encoded = listOf(cipher.iv, data).joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) }
                store.edit { it[CIPHERTEXT] = encoded }
            }
        }
    }

    /** A key that has become unusable is replaced once; a second failure is thrown to the caller. */
    private fun encryptor(): Cipher {
        fun create() = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return try {
            create()
        } catch (e: Exception) {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)
            create()
        }
    }

    private fun key(): SecretKey {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keys.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
