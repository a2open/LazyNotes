'use strict'

const collection = 'account_freezes'

/** 仅限服务端完成注销二次验证后调用。重复写入同一 UID 不会解除冻结。 */
async function freezeAccount(db, uid) {
  if (typeof uid !== 'string' || !uid.trim()) throw new Error('Missing verified UID')
  await db.collection(collection).doc(uid).set({ frozen: true })
}

/** 任意记录均表示已冻结，查询失败交由调用方拒绝访问。 */
async function isFrozen(db, uid) {
  try {
    const { data } = await db.collection(collection).doc(uid).get()
    if (!data || (Array.isArray(data) && !data.length)) throw new Error('Invalid freeze response')
    return true
  } catch (error) {
    // PG Document 按主键读取缺失文档会抛错，其余异常一律不放行。
    if (error.code === 'DOCUMENT_NOT_FOUND') return false
    throw error
  }
}

module.exports = { freezeAccount, isFrozen }
