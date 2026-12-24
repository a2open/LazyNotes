'use strict'

const { STAGES, operations, loadProgress, advanceProgress, pendingPage } = require('./progress')

/** 用户入口只接受运行时身份。发起注销必须验证邮箱，已冻结的账号无需再次验证。 */
async function deleteAccount(identity, request, deps) {
  const uid = identity?.uid
  if (typeof uid !== 'string' || !uid.trim() || identity.isAnonymous) {
    return { status: 'REAUTHENTICATE' }
  }
  try {
    let stage = await loadProgress(deps.db, uid)
    if (!stage) {
      const code = typeof request?.verificationCode === 'string' ? request.verificationCode.trim() : ''
      if (!code) return { status: 'INVALID_CODE' }
      const result = await deps.verifyEmailCode(uid, code)
      if (result === 'INVALID_CODE' || result === 'EXPIRED_CODE') return { status: result }
      if (result !== 'VALID') return { status: 'UNAVAILABLE' }
      stage = await advanceProgress(deps.db, uid, 'FROZEN')
    }
    return runCleanup(uid, stage, deps)
  } catch {
    return { status: 'UNAVAILABLE' }
  }
}

/** 身份删除后客户端可能无法再登录。仅供服务端补偿任务凭已提交的冻结断点收尾。 */
async function resumeDeletion(uid, deps) {
  if (typeof uid !== 'string' || !uid.trim()) return { status: 'NOT_STARTED' }
  try {
    const stage = await loadProgress(deps.db, uid)
    if (!stage) return { status: 'NOT_STARTED' }
    return runCleanup(uid, stage, deps)
  } catch {
    return { status: 'UNAVAILABLE' }
  }
}

/** 定时任务每次消费一页，使用返回的游标继续。单个账号失败不阻塞其余账号。 */
async function retryPendingDeletions(deps, afterUid = null) {
  const uids = await pendingPage(deps.db, afterUid)
  const results = []
  for (const uid of uids) results.push(await resumeDeletion(uid, deps))
  return { results, nextCursor: uids.at(-1) ?? null }
}

// 身份删除成功但回执丢失时，只有明确的身份不存在才等同完成。
async function runStep(uid, next, deps) {
  try {
    await deps[operations[next]](uid)
  } catch (error) {
    if (next !== 'COMPLETED' || error.code !== 'IDENTITY_NOT_FOUND') throw error
  }
}

// 外部删除无法随数据库事务回滚。先执行删除再提交断点，避免跳过未完成的步骤。
// 删除成功而断点写入失败时会重做同一步，因此各删除操作必须支持重复调用。
async function runCleanup(uid, stage, deps) {
  while (stage !== 'COMPLETED') {
    const next = STAGES[STAGES.indexOf(stage) + 1]
    try {
      await runStep(uid, next, deps)
      stage = await advanceProgress(deps.db, uid, next)
    } catch {
      return { status: 'CLEANUP_INTERRUPTED', stage }
    }
  }
  return { status: 'COMPLETED' }
}

module.exports = { deleteAccount, resumeDeletion, retryPendingDeletions, STAGES }
