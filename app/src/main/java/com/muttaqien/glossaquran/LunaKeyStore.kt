package com.muttaqien.glossaquran

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Only the wrapping key lives in Android Keystore. Ciphertext is excluded from backup.
internal class LunaKeyStore(context: Context, private val provider: AiProvider) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "${provider.id}.key"))
    private val alias = "glossa.${provider.id}.v1"
    private val store by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    fun exists() = file.baseFile.exists()

    private fun wrappingKey() = store.getKey(alias, null) as? SecretKey

    @Synchronized
    fun save(token: String) {
        require(provider.acceptsKey(token))
        val key = wrappingKey() ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val bytes = token.toByteArray()
        val encrypted = try { cipher.doFinal(bytes) } finally { bytes.fill(0) }
        val output = file.startWrite()
        try {
            output.write(cipher.iv.size)
            output.write(cipher.iv)
            output.write(encrypted)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    @Synchronized
    fun read(): String {
        val data = file.readFully()
        val start = 1 + data.first().toInt()
        require(start > 1 && data.size > start + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, checkNotNull(wrappingKey()), GCMParameterSpec(128, data, 1, start - 1))
        val bytes = cipher.doFinal(data, start, data.size - start)
        return try { String(bytes, Charsets.UTF_8) } finally { bytes.fill(0) }
    }

    @Synchronized
    fun remove() {
        store.deleteEntry(alias)
        file.delete()
        check(!exists())
    }
}
