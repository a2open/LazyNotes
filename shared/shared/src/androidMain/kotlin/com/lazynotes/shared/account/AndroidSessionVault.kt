package com.lazynotes.shared.account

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

/** 密钥留在 Android Keystore，密文原子替换且不参与设备备份。 */
internal class AndroidSessionVault(context: Context, environment: String) : SessionVault {
    private val alias = "com.lazynotes.session.$environment"
    // 应用在主线程创建 Store，首次后台读写时再访问目录和密钥库，未配置环境时无需初始化。
    private val file by lazy { AtomicFile(File(context.noBackupFilesDir, alias)) }
    private val marker by lazy { File(context.noBackupFilesDir, "$alias.clear") }
    private val keys by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    override var clearPending: Boolean
        get() = marker.exists()
        set(value) {
            if (value) check(marker.createNewFile() || marker.isFile)
            else check(marker.delete() || !marker.exists())
        }

    override fun read(): String? {
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        // 文件依次存放 12 字节初始化向量、密文和 16 字节认证标签。校验失败时不能使用明文。
        check(bytes.size >= 12 + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val key = checkNotNull(keys.getKey(alias, null) as? SecretKey)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString(throwOnInvalidSequence = true)
    }

    override fun write(value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keys.getKey(alias, null) as? SecretKey ?: generateKey())
        check(cipher.iv.size == 12)
        val encrypted = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        val output = file.startWrite()
        try {
            output.write(encrypted)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return generator.generateKey()
    }

    override fun clear() {
        file.delete()
        check(!file.baseFile.exists())
        keys.deleteEntry(alias)
    }
}
