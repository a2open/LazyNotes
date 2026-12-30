package com.lazynotes.shared.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 密钥留在 Android Keystore，密文原子替换且不参与设备备份。 */
internal class AndroidSessionVault(context: Context, environment: String) : SessionVault {
    private val keyAlias = "com.lazynotes.session.$environment"

    // 应用在主线程创建 Store，首次后台读写时再访问目录和密钥库，未配置环境时无需初始化。
    private val sessionFile by lazy { AtomicFile(File(context.noBackupFilesDir, keyAlias)) }
    private val keyStore by lazy { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) } }

    override fun read(): String? {
        // 直接走 AtomicFile.readFully()，确保写入中断残留的备份文件能自动恢复。
        val bytes = try {
            sessionFile.readFully()
        } catch (_: FileNotFoundException) {
            return null
        }
        // 文件依次存放 12 字节初始化向量、密文和 16 字节认证标签。
        // 密文损坏或密钥在系统升级后失效均不可恢复，直接清理并回退为无凭据，避免冷启动死循环。
        return try {
            check(bytes.size >= IV_SIZE_BYTES + GCM_TAG_SIZE_BYTES)
            val key = checkNotNull(keyStore.getKey(keyAlias, null) as? SecretKey)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(GCM_TAG_SIZE_BITS, bytes, 0, IV_SIZE_BYTES)
            )
            cipher.doFinal(bytes, IV_SIZE_BYTES, bytes.size - IV_SIZE_BYTES)
                .decodeToString(throwOnInvalidSequence = true)
        } catch (_: GeneralSecurityException) {
            clearQuietly()
            null
        } catch (_: IllegalStateException) {
            clearQuietly()
            null
        } catch (_: CharacterCodingException) {
            clearQuietly()
            null
        }
    }

    override fun write(value: String) {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            keyStore.getKey(keyAlias, null) as? SecretKey ?: generateKey()
        )
        check(cipher.iv.size == IV_SIZE_BYTES)
        val encrypted = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        val output = sessionFile.startWrite()
        try {
            output.write(encrypted)
            sessionFile.finishWrite(output)
        } catch (error: Exception) {
            sessionFile.failWrite(output)
            throw error
        }
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    override fun clear() {
        sessionFile.delete()
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE_BYTES = 12
        const val GCM_TAG_SIZE_BYTES = 16
        const val GCM_TAG_SIZE_BITS = 128
    }
}
