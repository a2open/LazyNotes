'use strict'

const { withActiveAccount } = require('./access')
const { isFrozen } = require('./freeze')

const validId = id => typeof id === 'string' && /^[a-zA-Z0-9_-]{1,128}$/.test(id)
const types = ['NOTE', 'TAG']

function validCursor(cursor) {
  return cursor == null || (Number.isSafeInteger(cursor.serverSeq) && cursor.serverSeq > 0 &&
    types.includes(cursor.entityType) && validId(cursor.entityId))
}

// 只返回业务字段。删除记录即使残留旧字段也不能携带正文。
function change(row, entityType, uid) {
  if (row.uid !== uid || !validId(row.entityId) || !Number.isSafeInteger(row.serverSeq) ||
      row.serverSeq < 1 || typeof row.deleted !== 'boolean') throw Error('Invalid record')
  const { entityId, serverSeq, deleted } = row
  const result = { entityType, entityId, serverSeq, deleted }
  if (deleted) return result
  if (entityType === 'TAG') return { ...result, name: row.name }
  const { body, createdAtMs, updatedAtMs, tagIds } = row
  return { ...result, body, createdAtMs, updatedAtMs, tagIds }
}

// 同序号按 NOTE、TAG 和各自 ID 排序。每个集合多读一条判断是否仍有下一页。
async function scan(db, uid, type, cursor, limit) {
  const table = type === 'NOTE' ? 'notes' : 'tags'
  const seq = cursor?.serverSeq || 0
  const cmd = db.command
  const later = { uid, serverSeq: cmd.gt(seq) }
  let filter = later
  if (cursor && type >= cursor.entityType) {
    const same = { uid, serverSeq: seq }
    if (type === cursor.entityType) same.entityId = cmd.gt(cursor.entityId)
    filter = cmd.or([same, later])
  }
  // PG Document 连续调用 orderBy 时实际可能只按最后一列排序，截断后会漏掉小序号。
  // 先按序号取候选。边界处同序号的记录可能被截断，单独按 ID 读取该组前缀。
  const { data } = await db.collection(table).where(filter)
    .orderBy('serverSeq', 'asc').limit(limit + 1).get()
  let rows = data
  if (data.length > limit && data[limit].serverSeq === data[limit - 1].serverSeq) {
    const boundary = data[limit].serverSeq
    const earlier = data.filter(row => row.serverSeq < boundary)
    const equal = { uid, serverSeq: boundary }
    if (cursor && boundary === seq && type === cursor.entityType) equal.entityId = cmd.gt(cursor.entityId)
    const group = await db.collection(table).where(equal).orderBy('entityId', 'asc')
      .limit(limit + 1 - earlier.length).get()
    rows = earlier.concat(group.data)
  }
  return rows.map(row => change(row, type, uid)).sort((a, b) =>
    a.serverSeq - b.serverSeq || (a.entityId < b.entityId ? -1 : a.entityId > b.entityId ? 1 : 0))
}

// 改名会把标签移到后续页面。按引用补齐查询时的最新状态，允许先看到超过主列表上限的改名或删除。
// 补充项不推进游标，后续主列表仍会按序处理同一 ID。
async function referencedTags(db, uid, changes) {
  const ids = new Set(changes.flatMap(row => row.tagIds || []))
  for (const row of changes) if (row.entityType === 'TAG') ids.delete(row.entityId)
  const keys = [...ids]
  const tags = []
  for (let i = 0; i < keys.length; i += 20) {
    const batch = keys.slice(i, i + 20)
    const { data } = await db.collection('tags').where({ uid, entityId: db.command.in(batch) }).limit(20).get()
    tags.push(...data.map(row => change(row, 'TAG', uid)))
  }
  return tags
}

async function pull(db, uid, cursor, limit) {
  // 先取账号已提交的最大序号，避免两次集合查询间的新写入使游标跳过另一集合的变更。
  let upper = 0
  try {
    const { data } = await db.collection('sync_counters').doc(uid).get()
    const counter = Array.isArray(data) ? data[0] : data
    if (counter.frozen) return { access: 'REAUTHENTICATE' }
    upper = counter.serverSeq
    if (!Number.isSafeInteger(upper) || upper < 0) throw Error('Invalid sequence')
  } catch (error) {
    if (error.code !== 'DOCUMENT_NOT_FOUND') throw error
  }
  if (cursor && cursor.serverSeq > upper) return { access: 'RESET', uid }
  const streams = await Promise.all(types.map(type => scan(db, uid, type, cursor, limit)))
  // 各集合内顺序已经由数据库确定，稳定排序保留同序号的类型和 ID 次序。
  const rows = streams.flat().filter(row => row.serverSeq <= upper).sort((a, b) => a.serverSeq - b.serverSeq)
  const changes = rows.slice(0, limit)
  const tags = await referencedTags(db, uid, changes)
  if (await isFrozen(db, uid)) return { access: 'REAUTHENTICATE' }
  return { access: 'ACTIVE', uid, changes, tags, hasMore: rows.length > limit }
}

/** 调用方不能指定目标账号或集合。鉴权失败和读取异常均不返回部分结果。 */
async function syncPull(identity, event, { db, lookup }) {
  return withActiveAccount(identity, { lookup, isFrozen: uid => isFrozen(db, uid) }, async uid => {
    const { cursor, limit = 20 } = event || {}
    if (!validCursor(cursor) || !Number.isInteger(limit) || limit < 1 || limit > 20) return { access: 'INVALID' }
    try {
      return await pull(db, uid, cursor, limit)
    } catch {
      return { access: 'UNAVAILABLE' }
    }
  })
}

module.exports = { syncPull }
