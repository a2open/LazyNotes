'use strict'

const collection = 'account_deletions'

// 键为已提交的阶段，值为抵达该阶段前必须完成的外部操作。冻结由事务本身完成。
// 身份最后删除，让用户在数据或头像清理中断时仍能凭原身份请求续跑。
const operations = Object.freeze({
  FROZEN: null,
  DATA_CLEARED: 'clearBusinessData',
  AVATAR_CLEARED: 'clearAvatars',
  COMPLETED: 'deleteIdentity',
})
const STAGES = Object.freeze(Object.keys(operations))

/** 只把缺失文档当成未开始，无法识别的进度不能用于授权清理。 */
async function loadProgress(db, uid) {
  try {
    const { data } = await db.collection(collection).doc(uid).get()
    const record = Array.isArray(data) ? data[0] : data
    if (!STAGES.includes(record?.stage)) throw new Error('Invalid deletion stage')
    return record.stage
  } catch (error) {
    if (error.code === 'DOCUMENT_NOT_FOUND') return null
    throw error
  }
}

/** 只推进相邻阶段。并发请求已提交更新进度时，迟到请求直接采用该进度。 */
async function advanceProgress(db, uid, stage) {
  const nextIndex = STAGES.indexOf(stage)
  if (nextIndex < 0) throw new Error('Invalid deletion stage')
  return db.runTransaction(async tx => {
    // 用户重试和定时任务可能同时执行。以事务内读到的最新阶段为准，避免较慢的请求写回旧进度。
    const current = await loadProgress(tx, uid)
    const index = STAGES.indexOf(current)
    if (index >= nextIndex) return current
    if (nextIndex !== index + 1) throw new Error('Unexpected deletion step')
    // 冻结与首个断点必须一起提交，否则账号可能已被禁用，补偿任务却找不到它。
    if (stage === 'FROZEN') {
      // 与上传按同一顺序获取写锁，等待已开始的上传提交后再冻结。
      await tx.collection('sync_counters').doc('gate-' + uid).set({ uid, gate: true })
      await tx.collection('sync_counters').doc(uid).set({ uid, frozen: true })
      await tx.collection('account_freezes').doc(uid).set({ frozen: true })
    }
    await tx.collection(collection).doc(uid).set({ stage, updatedAtMs: Date.now() })
    return stage
  })
}

/** 按 UID 分页，成功项退出待处理集合后也不会跳过下一页。 */
async function pendingPage(db, afterUid) {
  const filter = { stage: db.command.in(STAGES.slice(0, -1)) }
  if (afterUid) filter._id = db.command.gt(afterUid)
  const { data } = await db.collection(collection).where(filter).orderBy('_id', 'asc').limit(20).get()
  return data.map(row => row._id)
}

module.exports = { STAGES, operations, loadProgress, advanceProgress, pendingPage }
