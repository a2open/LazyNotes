@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlinx.cinterop.*
import platform.CoreFoundation.*
import platform.Security.*

/** 仅本设备解锁时可读。不删除旧记录再插入，避免刷新期间中断导致凭据丢失。 */
internal class IosSessionVault(private val environment: String) : SessionVault {
    override fun read(): String? = withKeychainQuery { query ->
        CFDictionarySetValue(query, kSecReturnData, kCFBooleanTrue)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            // 设备锁定等读取错误保留异常以便解锁后重试，找不到记录视为无凭据。
            if (status == errSecItemNotFound) return@memScoped null
            check(status == errSecSuccess) { "Keychain read failed ($status)" }
            val data: CFDataRef = checkNotNull(result.value).reinterpret()
            try {
                val length = CFDataGetLength(data).toInt()
                val pointer = if (length > 0) CFDataGetBytePtr(data) else null
                if (pointer == null) {
                    clearQuietly()
                    return@memScoped null
                }
                try {
                    pointer.readBytes(length).decodeToString(throwOnInvalidSequence = true)
                } catch (_: CharacterCodingException) {
                    clearQuietly()
                    null
                }
            } finally {
                CFRelease(data)
            }
        }
    }

    override fun write(value: String) = withKeychainQuery { query ->
        val bytes = value.encodeToByteArray()
        val data = bytes.usePinned {
            checkNotNull(CFDataCreate(null, it.addressOf(0).reinterpret(), bytes.size.toLong()))
        }
        try {
            withMutableDictionary { changes ->
                CFDictionarySetValue(changes, kSecValueData, data)
                val status = SecItemUpdate(query, changes)
                if (status == errSecItemNotFound) {
                    CFDictionarySetValue(query, kSecValueData, data)
                    CFDictionarySetValue(
                        query,
                        kSecAttrAccessible,
                        kSecAttrAccessibleWhenUnlockedThisDeviceOnly
                    )
                    val addStatus = SecItemAdd(query, null)
                    check(addStatus == errSecSuccess) { "Keychain add failed ($addStatus)" }
                } else {
                    check(status == errSecSuccess) { "Keychain update failed ($status)" }
                }
            }
        } finally {
            CFRelease(data)
        }
    }

    override fun clear() = withKeychainQuery { query ->
        val status = SecItemDelete(query)
        check(status == errSecSuccess || status == errSecItemNotFound) {
            "Keychain delete failed ($status)"
        }
    }

    private fun <T> withKeychainQuery(block: (CFMutableDictionaryRef) -> T): T =
        withMutableDictionary { query ->
            // 钥匙串用服务名和环境 ID 定位记录。每个环境只保留一份当前会话，冷启动无需预先知道 UID。
            val service = checkNotNull(
                CFStringCreateWithCString(
                    null,
                    KEYCHAIN_SERVICE,
                    kCFStringEncodingUTF8
                )
            )
            val account =
                checkNotNull(CFStringCreateWithCString(null, environment, kCFStringEncodingUTF8))
            try {
                CFDictionarySetValue(query, kSecClass, kSecClassGenericPassword)
                CFDictionarySetValue(query, kSecAttrService, service)
                CFDictionarySetValue(query, kSecAttrAccount, account)
                block(query)
            } finally {
                CFRelease(account)
                CFRelease(service)
            }
        }

    private fun <T> withMutableDictionary(block: (CFMutableDictionaryRef) -> T): T {
        val dictionary = checkNotNull(
            CFDictionaryCreateMutable(
                null,
                0,
                kCFTypeDictionaryKeyCallBacks.ptr,
                kCFTypeDictionaryValueCallBacks.ptr,
            )
        )
        return try {
            block(dictionary)
        } finally {
            CFRelease(dictionary)
        }
    }

    private companion object {
        const val KEYCHAIN_SERVICE = "com.lazynotes.session"
    }
}
