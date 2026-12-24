package com.lazynotes.shared.account

import kotlinx.serialization.json.*

/** 各平台按环境独立存储，调用方负责在后台串行读写。null 表示没有凭据，读取异常不能当作退出。 */
internal interface SessionVault {
    /** 按环境持久化，不含身份或令牌。删除凭据失败后，冷启动必须先完成清理。 */
    var clearPending: Boolean
    fun read(): String?
    fun write(value: String)
    /** 只删除凭据，允许重复调用。待清理标记由调用方在本方法成功返回后撤销。 */
    fun clear()
}

/** 冷启动只需账号标识和刷新凭据。恢复后重新换取访问令牌，重新核验身份。 */
internal class SavedSession(val uid: String, val refresh: String)

internal fun SessionVault.restore(): SavedSession? {
    // 只有记录不存在才返回 null。格式损坏或字段缺失交给 Store 报告存储故障。
    val json = Json.parseToJsonElement(read() ?: return null).jsonObject
    fun field(key: String) = json.getValue(key).jsonPrimitive.run {
        check(isString && content.isNotBlank())
        content
    }
    return SavedSession(field("uid"), field("refresh"))
}

internal fun SessionVault.save(tokens: Tokens) = write(buildJsonObject {
    put("uid", tokens.uid)
    put("refresh", tokens.refresh)
}.toString())
