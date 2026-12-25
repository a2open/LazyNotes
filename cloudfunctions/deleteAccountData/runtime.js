'use strict'

const { deleteAccount } = require('./deleteAccount')
const { loadProgress } = require('./progress')

/** 缺失与读取失败分开处理，避免服务故障被误判成已完成。 */
async function readDoc(ref) {
  try {
    const { data } = await ref.get()
    const value = Array.isArray(data) ? data[0] : data
    if (!value) throw new Error('无效文档')
    return value
  } catch (error) {
    if (error.code === 'DOCUMENT_NOT_FOUND') return null
    throw error
  }
}

async function handleDeletion(identity, request, deps) {
  const uid = identity?.uid
  if (typeof uid !== 'string' || !uid.trim() || identity.isAnonymous) return { status: 'REAUTHENTICATE' }
  if (request?.action === 'delete') return deleteAccount(identity, request, deps)
  if (request?.action !== 'sendCode' || await loadProgress(deps.db, uid)) {
    return { status: 'UNAVAILABLE' }
  }
  await deps.sendCode(uid)
  return { status: 'CODE_SENT' }
}

/** 只使用服务端查到的已绑定邮箱。挑战 ID 不发给客户端，防止用另一邮箱的验证码替换。 */
function createAdapters(app, admin, EnvId, request = fetch) {
  const db = app.database()
  const challenge = uid => db.collection('deletion_challenges').doc(uid)
  async function lookup(uid) {
    const { Data } = await admin.DescribeUserList({ EnvId, UidList: [uid] })
    if (Data?.Total === 0 && Data.UserList?.length === 0) return null
    if (Data?.Total !== 1 || Data.UserList?.length !== 1 || Data.UserList[0].Uid !== uid) {
      throw new Error('用户查询结果不一致')
    }
    return Data.UserList[0]
  }

  async function emailFor(uid) {
    const user = await lookup(uid)
    if (user?.Type !== 'externalUser' || user.UserStatus !== 'ACTIVE' || !user.Email?.trim()) {
      throw new Error('账号不可用')
    }
    return user.Email
  }

  async function auth(path, body) {
    const response = await request('https://' + EnvId + '.api.tcloudbasegateway.com/auth/v1/' + path, {
      method: 'POST', redirect: 'error', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body), signal: AbortSignal.timeout(10000),
    })
    return { ok: response.ok, status: response.status, data: await response.json() }
  }

  return {
    db,
    async sendCode(uid) {
      const email = await emailFor(uid)
      const { ok, data } = await auth('verification', { email, target: 'USER' })
      if (!ok || typeof data.verification_id !== 'string' || !data.verification_id.trim()) {
        throw new Error('发码失败')
      }
      // 发信期间另一次请求可能已冻结账号，不得在清理结束后重新写入邮箱。
      await db.runTransaction(async tx => {
        if (await loadProgress(tx, uid)) throw new Error('已进入注销流程')
        await tx.collection('deletion_challenges').doc(uid).set({
          uid, email, id: data.verification_id, sentAt: Date.now(),
        })
      })
    },
    async verifyEmailCode(uid, code) {
      if (!/^[0-9]{4,8}$/.test(code)) return 'INVALID_CODE'
      const saved = await readDoc(challenge(uid))
      if (!saved || Date.now() - saved.sentAt > 300000 || saved.email !== await emailFor(uid)) {
        return 'EXPIRED_CODE'
      }
      const { ok, status, data } = await auth('verification/verify', {
        verification_id: saved.id, verification_code: code,
      })
      if (ok && typeof data.verification_token === 'string' && data.verification_token.trim()) return 'VALID'
      if (status !== 400) return 'UNAVAILABLE'
      return /expired|过期/i.test(data.error + ' ' + data.error_description) ? 'EXPIRED_CODE' : 'INVALID_CODE'
    },
    async clearBusinessData(uid) {
      // 冻结后不再有新业务写入。分页删除并复查，避免单次批量删除上限造成遗漏。
      for (const name of ['notes', 'tags', 'sync_operations', 'sync_counters', 'deletion_challenges']) {
        const table = db.collection(name)
        while (true) {
          const { data } = await table.where({ uid }).limit(20).get()
          if (!Array.isArray(data)) throw new Error('无效查询结果')
          if (!data.length) break
          await Promise.all(data.map(row => {
            if (row.uid !== uid || !row._id) throw new Error('数据归属异常')
            return table.doc(row._id).remove()
          }))
        }
      }
    },
    async clearAvatars(uid) {
      const profile = db.collection('profiles').doc(uid)
      const record = await readDoc(profile)
      if (!record) return
      const fileID = record.avatarFileID
      if (record.avatarUrl && !fileID) throw new Error('头像缺少存储标识')
      if (fileID) {
        const prefix = 'cloud://' + EnvId + '.'
        const [bucket, folder, owner, filename, ...extra] = fileID.slice(prefix.length).split('/')
        if (!fileID.startsWith(prefix) || !/^[a-z0-9-]+$/.test(bucket) || folder !== 'avatars' ||
            owner !== uid || !/^[a-zA-Z0-9_-]+(?:\.[a-zA-Z0-9]+)?$/.test(filename || '') || extra.length) throw new Error('头像归属异常')
        const { fileList } = await app.deleteFile({ fileList: [fileID] })
        const result = fileList?.[0]
        if (result?.fileID !== fileID || !['SUCCESS', 'STORAGE_FILE_NONEXIST'].includes(result.code)) {
          throw new Error('头像清理未确认')
        }
      }
      await profile.remove()
    },
    async deleteIdentity(uid) {
      if (!await lookup(uid)) return
      await admin.DeleteUsers({ EnvId, Uids: [uid] })
      if (await lookup(uid)) throw new Error('等待身份删除生效')
    },
  }
}

module.exports = { createAdapters, handleDeletion }
