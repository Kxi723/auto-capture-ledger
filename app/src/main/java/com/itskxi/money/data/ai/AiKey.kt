package com.itskxi.money.data.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Locks and unlocks a secret with something that never leaves this phone. */
interface SecretBox {
    fun seal(plain: ByteArray): ByteArray

    /** @throws GeneralSecurityException when it was sealed on another phone or was changed. */
    fun open(sealed: ByteArray): ByteArray
}

/** [SecretBox] with a key inside the phone's Android Keystore. */
class KeystoreBox : SecretBox {
    override fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray {
        if (sealed.size <= IV_BYTES) throw GeneralSecurityException("Too short")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "ai_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/**
 * The owner's own Gemini API key, and the model it is used with. The key is typed in on the phone, stored encrypted, and left out of every
 * backup. The app never shows it again.
 */
class AiKey(private val prefs: SharedPreferences, private val box: SecretBox) {
    private val present = MutableStateFlow(prefs.contains(KEY))

    /** True when there is a key; the add sheet then offers the camera and the microphone. */
    val isSet: StateFlow<Boolean> = present.asStateFlow()

    fun get(): String? {
        val sealed = prefs.getString(KEY, null) ?: return null
        return try {
            box.open(Base64.decode(sealed, Base64.NO_WRAP)).decodeToString()
        } catch (_: GeneralSecurityException) {
            clear()
            null
        } catch (_: IllegalArgumentException) {
            clear()
            null
        }
    }

    fun set(key: String) {
        prefs.edit { putString(KEY, Base64.encodeToString(box.seal(key.encodeToByteArray()), Base64.NO_WRAP)) }
        present.value = true
    }

    private val chosenModel = MutableStateFlow(prefs.getString(MODEL, null) ?: DEFAULT_MODEL)

    /** Id of the model that reads receipts and voice, as Google names it. */
    val model: StateFlow<String> = chosenModel.asStateFlow()

    fun setModel(id: String) {
        prefs.edit { putString(MODEL, id) }
        chosenModel.value = id
    }

    fun clear() {
        prefs.edit { remove(KEY) }
        present.value = false
    }

    companion object {
        /** Also named in res/xml/backup_rules.xml and data_extraction_rules.xml, which leave it out. */
        const val FILE_NAME = "ai_settings"
        private const val KEY = "gemini_key"
        private const val MODEL = "model"

        /** Fast, cheap, and has a free tier. */
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"

        /** [text] without the spaces a paste brings along, or null when it cannot be a key. */
        fun clean(text: String): String? = text.trim().takeIf { SHAPE.matches(it) }

        private val SHAPE = Regex("""[A-Za-z0-9._\-]{20,200}""")

        fun create(context: Context) =
            AiKey(context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE), KeystoreBox())
    }
}
