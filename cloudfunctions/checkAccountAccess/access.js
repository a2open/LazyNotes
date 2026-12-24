'use strict'

/** 只接受运行时认证身份。账号查询不可用时禁止执行业务，但保留客户端本地会话。 */
async function checkAccountAccess(identity, { lookup, isFrozen }) {
  const uid = identity?.uid
  if (typeof uid !== 'string' || !uid.trim() || identity.isAnonymous) {
    return { access: 'REAUTHENTICATE' }
  }

  let data
  try {
    // 管理端状态存在传播延迟，先检查由注销流程同步写入的冻结记录。
    const frozen = await isFrozen(uid)
    if (frozen === true) return { access: 'REAUTHENTICATE' }
    if (frozen !== false) return { access: 'UNAVAILABLE' }
    data = await lookup(uid)
  } catch {
    return { access: 'UNAVAILABLE' }
  }

  // 空列表是删除后的正常结果。缺字段、查询条件未生效等异常不能当成注销。
  if (!Array.isArray(data?.UserList)) return { access: 'UNAVAILABLE' }
  if (data.Total === 0 && data.UserList.length === 0) return { access: 'REAUTHENTICATE' }
  const [account] = data.UserList
  if (data.Total !== 1 || data.UserList.length !== 1 || account?.Uid !== uid) {
    return { access: 'UNAVAILABLE' }
  }
  if (account.UserStatus === 'BLOCKED') return { access: 'REAUTHENTICATE' }
  if (account.UserStatus !== 'ACTIVE' || account.Type !== 'externalUser') {
    return { access: 'UNAVAILABLE' }
  }
  return { access: 'ACTIVE', uid, email: account.Email }
}

/** 每次请求重新核验，只有通过检查的 UID 能进入业务回调。 */
async function withActiveAccount(identity, checks, handle) {
  const result = await checkAccountAccess(identity, checks)
  return result.access === 'ACTIVE' ? handle(result.uid) : result
}

module.exports = { checkAccountAccess, withActiveAccount }
