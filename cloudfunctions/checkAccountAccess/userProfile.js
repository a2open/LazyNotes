'use strict'

const { randomUUID } = require('node:crypto')
const { withActiveAccount } = require('./access')
const { isFrozen } = require('./freeze')

const MAX_NICKNAME_LENGTH = 24
const MAX_AVATAR_BYTES = 1024 * 1024
const segments = new Intl.Segmenter('zh', { granularity: 'grapheme' })

/** 事务内检测到冻结时抛出以触发回滚，避免向已清理账号残留 `sync_counters/gate-<uid>`。 */
class AccountFrozenError extends Error {}

async function readDoc(doc) {
  try {
    const { data } = await doc.get()
    const value = Array.isArray(data) ? data[0] : data
    if (!value) throw new Error('Invalid document')
    return value
  } catch (error) {
    if (error.code === 'DOCUMENT_NOT_FOUND') return null
    throw error
  }
}

function normalizeNickname(raw) {
  if (raw == null) return { ok: true, value: null }
  if (typeof raw !== 'string') return { ok: false }
  const trimmed = raw.trim()
  if (!trimmed) return { ok: true, value: null }
  let count = 0
  for (const _ of segments.segment(trimmed)) {
    if (++count > MAX_NICKNAME_LENGTH) return { ok: false }
  }
  return { ok: true, value: trimmed }
}

/** 根据文件头魔数校验 JPEG/PNG，防止客户端伪造扩展名或上传非图片载荷。 */
function decodeAvatarImage(base64) {
  if (typeof base64 !== 'string') return null
  const cleaned = base64.trim()
  if (!cleaned || cleaned.length > Math.ceil(MAX_AVATAR_BYTES * 4 / 3) + 16) return null
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(cleaned) || cleaned.length % 4 !== 0) return null
  const buffer = Buffer.from(cleaned, 'base64')
  if (!buffer.length || buffer.length > MAX_AVATAR_BYTES) return null
  if (buffer.length >= 3 && buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return { buffer, ext: 'jpg' }
  }
  if (
    buffer.length >= 8 &&
    buffer[0] === 0x89 && buffer[1] === 0x50 && buffer[2] === 0x4e && buffer[3] === 0x47 &&
    buffer[4] === 0x0d && buffer[5] === 0x0a && buffer[6] === 0x1a && buffer[7] === 0x0a
  ) {
    return { buffer, ext: 'png' }
  }
  return null
}

/** 校验云存储标识必须归属当前环境与当前 UID 的 avatars 目录，与 deleteAccountData 规则一致。 */
function isOwnedAvatarFileID(envId, uid, fileID) {
  if (typeof fileID !== 'string' || typeof envId !== 'string' || !envId) return false
  const prefix = 'cloud://' + envId + '.'
  if (!fileID.startsWith(prefix)) return false
  const [bucket, folder, owner, filename, ...extra] = fileID.slice(prefix.length).split('/')
  return (
    /^[a-z0-9-]+$/.test(bucket || '') &&
    folder === 'avatars' &&
    owner === uid &&
    /^[a-zA-Z0-9_-]+(?:\.[a-zA-Z0-9]+)?$/.test(filename || '') &&
    extra.length === 0
  )
}

async function resolveTempUrl(storage, fileID) {
  if (!fileID) return null
  try {
    const { fileList } = await storage.getTempFileURL({ fileList: [fileID] })
    const item = fileList?.[0]
    const url = typeof item?.tempFileURL === 'string' ? item.tempFileURL.trim() : ''
    return url || null
  } catch {
    return null
  }
}

async function deleteFileQuietly(storage, fileID) {
  if (!fileID) return
  try {
    await storage.deleteFile({ fileList: [fileID] })
  } catch {
    // 清理失败不覆盖主流程错误或已提交的新头像结果。
  }
}

async function getProfile(uid, { db, storage, envId }) {
  const record = await readDoc(db.collection('profiles').doc(uid))
  const nickname = typeof record?.nickname === 'string' ? record.nickname.trim() || null : null
  const rawFileID = typeof record?.avatarFileID === 'string' ? record.avatarFileID : null
  const avatarFileID = isOwnedAvatarFileID(envId, uid, rawFileID) ? rawFileID : null
  const avatarUrl = await resolveTempUrl(storage, avatarFileID)
  return { access: 'ACTIVE', uid, nickname, avatarFileID, avatarUrl }
}

async function updateNickname(uid, rawNickname, { db }) {
  const parsed = normalizeNickname(rawNickname)
  if (!parsed.ok) return { access: 'INVALID' }
  try {
    return await db.runTransaction(async tx => {
      await tx.collection('sync_counters').doc('gate-' + uid).set({ uid, gate: true })
      if (await isFrozen(tx, uid)) throw new AccountFrozenError()
      const doc = tx.collection('profiles').doc(uid)
      const existing = await readDoc(doc)
      const avatarFileID = typeof existing?.avatarFileID === 'string' ? existing.avatarFileID : null
      await doc.set({ uid, nickname: parsed.value, avatarFileID, updatedAtMs: Date.now() })
      return { access: 'ACTIVE', uid, nickname: parsed.value }
    })
  } catch (error) {
    if (error instanceof AccountFrozenError) return { access: 'REAUTHENTICATE' }
    throw error
  }
}

async function replaceAvatar(uid, imageBase64, { db, storage, envId }) {
  const image = decodeAvatarImage(imageBase64)
  if (!image) return { access: 'INVALID' }
  if (await isFrozen(db, uid)) return { access: 'REAUTHENTICATE' }

  const cloudPath = `avatars/${uid}/${randomUUID()}.${image.ext}`
  const uploaded = await storage.uploadFile({ cloudPath, fileContent: image.buffer })
  const newFileID = uploaded?.fileID
  if (!isOwnedAvatarFileID(envId, uid, newFileID)) {
    await deleteFileQuietly(storage, newFileID)
    return { access: 'UNAVAILABLE' }
  }

  let previousFileID
  try {
    previousFileID = await db.runTransaction(async tx => {
      await tx.collection('sync_counters').doc('gate-' + uid).set({ uid, gate: true })
      if (await isFrozen(tx, uid)) throw new AccountFrozenError()
      const doc = tx.collection('profiles').doc(uid)
      const existing = await readDoc(doc)
      const nickname = typeof existing?.nickname === 'string' ? existing.nickname.trim() || null : null
      const previous = typeof existing?.avatarFileID === 'string' ? existing.avatarFileID : null
      await doc.set({ uid, nickname, avatarFileID: newFileID, updatedAtMs: Date.now() })
      return previous
    })
  } catch (error) {
    // 资料表写入失败或账号已冻结时回滚事务并回收刚上传的孤儿文件，保证旧头像不受破坏。
    await deleteFileQuietly(storage, newFileID)
    if (error instanceof AccountFrozenError) return { access: 'REAUTHENTICATE' }
    return { access: 'UNAVAILABLE' }
  }

  if (previousFileID && previousFileID !== newFileID && isOwnedAvatarFileID(envId, uid, previousFileID)) {
    await deleteFileQuietly(storage, previousFileID)
  }

  return { access: 'ACTIVE', uid, avatarFileID: newFileID }
}

/** 个人资料读写与私有头像替换入口，运行时身份决定归属并与注销冻结串行化。 */
async function userProfile(identity, event, deps) {
  return withActiveAccount(identity, { lookup: deps.lookup, isFrozen: uid => isFrozen(deps.db, uid) }, async uid => {
    const action = event?.action
    try {
      if (action === 'get') return await getProfile(uid, deps)
      if (action === 'updateNickname') return await updateNickname(uid, event?.nickname, deps)
      if (action === 'replaceAvatar') return await replaceAvatar(uid, event?.imageBase64, deps)
      return { access: 'INVALID' }
    } catch {
      return { access: 'UNAVAILABLE' }
    }
  })
}

module.exports = { userProfile, isOwnedAvatarFileID }
