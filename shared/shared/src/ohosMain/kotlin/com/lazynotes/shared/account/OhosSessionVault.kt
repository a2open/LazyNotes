@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.account

import kotlinx.cinterop.*
import platform.AssetStoreKit.AssetApi.OH_Asset_Add
import platform.AssetStoreKit.AssetApi.OH_Asset_FreeResultSet
import platform.AssetStoreKit.AssetApi.OH_Asset_ParseAttr
import platform.AssetStoreKit.AssetApi.OH_Asset_Query
import platform.AssetStoreKit.AssetApi.OH_Asset_Remove
import platform.AssetStoreKit.AssetType.*

/** 在 IO 线程按环境读写系统关键资产。别名不含用户信息，凭据仅写入 SECRET。 */
internal class OhosSessionVault(environment: String) : SessionVault {
    private val alias = "lazynotes.session.$environment".encodeToByteArray()

    override fun read(): String? = memScoped {
        val query = attributes(2)
        query[1].tag = ASSET_TAG_RETURN_TYPE
        query[1].value.u32 = ASSET_RETURN_ALL
        val result = alloc<Asset_ResultSet> {
            count = 0u
            results = null
        }
        try {
            val status = OH_Asset_Query(query, 2u, result.ptr).toUInt()
            // 设备锁定等错误交给 AccountStore 重试，不能当作无凭据。
            if (status == ASSET_NOT_FOUND) return@memScoped null
            check(status == ASSET_SUCCESS && result.count == 1u)
            val secret = checkNotNull(OH_Asset_ParseAttr(result.results, ASSET_TAG_SECRET))
            val blob = secret.pointed.value.blob
            checkNotNull(blob.data).readBytes(blob.size.toInt()).decodeToString()
        } finally {
            OH_Asset_FreeResultSet(result.ptr)
        }
    }

    override fun write(value: String) = memScoped {
        // 刷新凭据轮换时直接覆盖，避免先删再写导致中断后无法恢复。
        val attrs = attributes(5)
        attrs[1].tag = ASSET_TAG_SECRET
        val bytes = value.encodeToByteArray()
        attrs[1].value.blob.size = bytes.size.toUInt()
        attrs[1].value.blob.data = bytes.refTo(0).getPointer(this).reinterpret()
        attrs[2].tag = ASSET_TAG_CONFLICT_RESOLUTION
        attrs[2].value.u32 = ASSET_CONFLICT_OVERWRITE
        attrs[3].tag = ASSET_TAG_ACCESSIBILITY
        attrs[3].value.u32 = ASSET_ACCESSIBILITY_DEVICE_FIRST_UNLOCKED
        attrs[4].tag = ASSET_TAG_SYNC_TYPE
        attrs[4].value.u32 = ASSET_SYNC_TYPE_NEVER
        check(OH_Asset_Add(attrs, 5u).toUInt() == ASSET_SUCCESS)
    }

    override fun clear() = memScoped {
        val status = OH_Asset_Remove(attributes(1), 1u).toUInt()
        check(status == ASSET_SUCCESS || status == ASSET_NOT_FOUND)
    }

    private fun MemScope.attributes(count: Int): CPointer<Asset_Attr> {
        val attrs = allocArray<Asset_Attr>(count)
        attrs[0].tag = ASSET_TAG_ALIAS
        attrs[0].value.blob.size = alias.size.toUInt()
        attrs[0].value.blob.data = alias.refTo(0).getPointer(this).reinterpret()
        return attrs
    }
}
