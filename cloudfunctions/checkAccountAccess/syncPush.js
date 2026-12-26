'use strict'

const { createHash } = require('node:crypto')
const { splitGraphemes } = require('unicode-segmenter/grapheme')
const { withActiveAccount } = require('./access')
const { isFrozen } = require('./freeze')

// 账号和对象共同决定文档键，禁止客户端指定集合、路径或归属。
const key = (uid, id) => createHash('sha256').update(JSON.stringify([uid, id])).digest('hex')
const validId = value => typeof value === 'string' && /^[a-zA-Z0-9_-]{1,128}$/.test(value)

// 与 KMP 一致：Unicode White_Space 加 U+001C–U+001F。U+FEFF 不能充当正文或出现在标签中。
const invalidTag = /[\p{White_Space}\u001C-\u001F\uFEFF#，。！？、,!?]/u
const hasContent = /[^\p{White_Space}\u001C-\u001F\uFEFF]/u
const bodyLimit = 1000

function validBody(body) {
  if (typeof body !== 'string' || !hasContent.test(body)) return false
  if (body.length <= bodyLimit) return true
  // 固定 Unicode 17，避免运行时 ICU 升级改变千字边界。超限后不再扫描剩余内容。
  let count = 0
  for (const _ of splitGraphemes(body)) if (++count > bodyLimit) return false
  return true
}

function parseOperation(event) {
  const { opId, entityId, entityType, action, payload } = event || {}
  if (!validId(opId) || !validId(entityId) || !['NOTE', 'TAG'].includes(entityType)) return null
  const op = { opId, entityId, entityType, action }
  if (action === 'DELETE') return payload == null ? op : null
  if (action !== 'UPSERT' || !payload) return null
  if (entityType === 'TAG') {
    const { name } = payload
    if (typeof name !== 'string' || !name || invalidTag.test(name)) return null
    return { ...op, payload: { name, nameKey: name.toLowerCase().toUpperCase() } }
  }
  const { body, createdAtMs, updatedAtMs, tagIds } = payload
  if (!validBody(body) || !Number.isSafeInteger(createdAtMs) ||
      !Number.isSafeInteger(updatedAtMs) || !Array.isArray(tagIds) || tagIds.length > 9 ||
      new Set(tagIds).size !== tagIds.length || !tagIds.every(validId)) return null
  return { ...op, payload: { body, createdAtMs, updatedAtMs, tagIds } }
}

async function read(doc) {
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

async function commit(tx, uid, op) {
  // PG Document 的读后覆盖不会自动检测并发丢失更新。先写同一账号的独立文档，
  // 让事务在读取冻结状态、回执和序号之前串行化。注销事务也先写这个键。
  await tx.collection('sync_counters').doc('gate-' + uid).set({ uid, gate: true })
  if (await isFrozen(tx, uid)) return { access: 'REAUTHENTICATE' }
  const { opId, entityId, entityType, action } = op
  const receipt = tx.collection('sync_operations').doc(key(uid, opId))
  // 对规范化载荷做摘要，避免同一目标复用操作 ID 时误确认不同内容。旧回执沿用目标校验。
  const payloadHash = createHash('sha256').update(JSON.stringify(op.payload ?? null)).digest('hex')
  const previous = await read(receipt)
  if (previous) {
    if (previous.entityId !== entityId || previous.entityType !== entityType || previous.action !== action ||
        (previous.payloadHash != null && previous.payloadHash !== payloadHash)) {
      return { access: 'INVALID', uid, opId, reason: 'OP_ID_CONFLICT' }
    }
    return { access: 'ACTIVE', uid, opId, serverSeq: previous.serverSeq, deleted: previous.deleted }
  }

  const counter = tx.collection('sync_counters').doc(uid)
  const current = await read(counter)
  if (current?.frozen) return { access: 'REAUTHENTICATE' }
  const target = tx.collection(entityType === 'NOTE' ? 'notes' : 'tags').doc(key(uid, entityId))
  const existing = await read(target)
  const deleted = action === 'DELETE' || existing?.deleted === true
  // 删除为终态，重复删除或迟到编辑沿用原删除序号，绝不回写旧正文。
  const serverSeq = existing?.deleted ? existing.serverSeq : (current ? current.serverSeq : 0) + 1
  if (!Number.isSafeInteger(serverSeq) || serverSeq < 1) throw new Error('Invalid sequence')
  if (!existing?.deleted) {
    await counter.set({ uid, serverSeq })
    await target.set({ uid, entityId, serverSeq, deleted, ...(deleted ? {} : op.payload) })
  }
  await receipt.set({ uid, opId, payloadHash, entityId, entityType, action, serverSeq, deleted })
  return { access: 'ACTIVE', uid, opId, serverSeq, deleted }
}

/** 每次调用先核验身份。事务冲突或回执丢失时用原操作 ID 重试。 */
async function syncPush(identity, event, { db, lookup }) {
  return withActiveAccount(identity, { lookup, isFrozen: uid => isFrozen(db, uid) }, async uid => {
    const op = parseOperation(event)
    if (!op) {
      // 无法识别操作时不给出永久拒绝，防止协议不匹配导致隔离。
      if (event?.action === 'UPSERT' && validId(event.opId) && validId(event.entityId) &&
          ['NOTE', 'TAG'].includes(event.entityType)) {
        return { access: 'INVALID', uid, opId: event.opId, reason: 'CONTENT_REJECTED' }
      }
      return { access: 'INVALID' }
    }
    try {
      return await db.runTransaction(tx => commit(tx, uid, op))
    } catch {
      return { access: 'UNAVAILABLE' }
    }
  })
}

module.exports = { syncPush }
