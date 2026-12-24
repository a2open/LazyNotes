@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlinx.cinterop.*
import platform.CoreFoundation.*
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Security.*

/** 仅本设备解锁时可读。不删除旧记录再插入，避免刷新期间中断导致凭据丢失。 */
internal class IosSessionVault(private val environment: String) : SessionVault {
    // 钥匙串锁定时也要能记录退出意图。标记只按环境区分，不保存账号信息。
    private val marker by lazy { "${NSHomeDirectory()}/Library/com.lazynotes.session.$environment.clear" }

    override var clearPending: Boolean
        get() = NSFileManager.defaultManager.fileExistsAtPath(marker)
        set(value) {
            val files = NSFileManager.defaultManager
            if (value == clearPending) return
            if (value) check(files.createFileAtPath(marker, null, null))
            else check(files.removeItemAtPath(marker, null))
        }

    override fun read(): String? = query { query ->
        CFDictionarySetValue(query, kSecReturnData, kCFBooleanTrue)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            // 设备锁定等读取错误需要解锁后重试，只有找不到记录才视为无凭据。
            if (status == errSecItemNotFound) return@memScoped null
            check(status == errSecSuccess)
            val data: CFDataRef = checkNotNull(result.value).reinterpret()
            try {
                val bytes = checkNotNull(CFDataGetBytePtr(data)).readBytes(CFDataGetLength(data).toInt())
                bytes.decodeToString(throwOnInvalidSequence = true)
            } finally {
                CFRelease(data)
            }
        }
    }

    override fun write(value: String) = query { query ->
        val bytes = value.encodeToByteArray()
        val data = bytes.usePinned {
            checkNotNull(CFDataCreate(null, it.addressOf(0).reinterpret(), bytes.size.toLong()))
        }
        try {
            dictionary { changes ->
                CFDictionarySetValue(changes, kSecValueData, data)
                val status = SecItemUpdate(query, changes)
                if (status == errSecItemNotFound) {
                    CFDictionarySetValue(query, kSecValueData, data)
                    CFDictionarySetValue(query, kSecAttrAccessible, kSecAttrAccessibleWhenUnlockedThisDeviceOnly)
                    check(SecItemAdd(query, null) == errSecSuccess)
                } else check(status == errSecSuccess)
            }
        } finally {
            CFRelease(data)
        }
    }

    override fun clear() = query { query ->
        val status = SecItemDelete(query)
        check(status == errSecSuccess || status == errSecItemNotFound)
    }

    private fun <T> query(block: (CFMutableDictionaryRef) -> T): T = dictionary { query ->
        // 钥匙串用服务名和环境 ID 定位记录。每个环境只保留一份当前会话，冷启动无需预先知道 UID。
        val service = checkNotNull(CFStringCreateWithCString(null, "com.lazynotes.session", kCFStringEncodingUTF8))
        val account = checkNotNull(CFStringCreateWithCString(null, environment, kCFStringEncodingUTF8))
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

    private fun <T> dictionary(block: (CFMutableDictionaryRef) -> T): T {
        // 未提供保留和释放回调，调用方须让键和值存活到最后一次使用，字典不能逃出此代码块。
        val dictionary = checkNotNull(CFDictionaryCreateMutable(null, 0, null, null))
        return try { block(dictionary) } finally { CFRelease(dictionary) }
    }
}
