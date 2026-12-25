'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const { syncPull } = require('../checkAccountAccess/syncPull')

const note = (entityId, serverSeq) => ({
  uid: 'a', entityId, serverSeq, deleted: false, body: '样例', tagIds: [], createdAtMs: 10, updatedAtMs: 20
})

function fixture(later = { serverSeq: 5, deleted: false, name: '改名' }) {
  const notes = [note('z', 1), note('b', 1), note('a', 1), { ...note('c', 2), tagIds: ['later'] },
    { ...note('other', 1), uid: 'b' }, { ...note('gone', 4), deleted: true }, note('future', 6)]
  const tags = [{ uid: 'a', entityId: 'a', serverSeq: 1, deleted: false, name: '标签' },
    { uid: 'a', entityId: 'later', ...later }]
  const matches = (row, filter) => typeof filter === 'function' ? filter(row) :
    Object.entries(filter).every(([key, criterion]) =>
      typeof criterion === 'function' ? criterion(row[key]) : row[key] === criterion)
  const db = {
    command: {
      gt: value => field => field > value,
      in: values => field => values.includes(field),
      or: filters => row => filters.some(filter => matches(row, filter))
    },
    collection(name) {
      return {
        doc: () => ({ async get() {
          if (name === 'account_freezes') throw Object.assign(Error(), { code: 'DOCUMENT_NOT_FOUND' })
          return { data: { serverSeq: 5 } }
        } }),
        where(filter) {
          const rows = (name === 'tags' ? tags : notes).filter(row => matches(row, filter))
          const keys = []
          return {
            // 模拟已在开发环境复现的最后一列排序覆盖前一列。
            orderBy(key) { keys[0] = key; return this },
            limit(n) {
              for (const key of keys.reverse()) rows.sort((a, b) => a[key] < b[key] ? -1 : a[key] > b[key] ? 1 : 0)
              return { get: async () => ({ data: rows.slice(0, n) }) }
            }
          }
        }
      }
    }
  }
  const lookup = async uid => ({ Total: 1, UserList: [{ Uid: uid, UserStatus: 'ACTIVE', Type: 'externalUser' }] })
  return event => syncPull({ uid: 'a' }, event, { db, lookup })
}

test('逐条跨集合分页，同序号不漏项，不返回其他账号或本次查询开始后的写入', async () => {
  const pull = fixture()
  const keys = []
  let cursor = null
  for (let i = 0; i < 7; i++) {
    const page = await pull({ cursor, uid: 'b', limit: 1 })
    assert.equal(page.access, 'ACTIVE')
    const [row] = page.changes
    keys.push(row.entityType + row.entityId)
    if (row.entityId === 'c') assert.equal(page.tags[0].name, '改名')
    if (row.deleted) assert.deepEqual(Object.keys(row).sort(), ['deleted', 'entityId', 'entityType', 'serverSeq'])
    cursor = row
    if (!page.hasMore) break
  }
  assert.deepEqual(keys, ['NOTEa', 'NOTEb', 'NOTEz', 'TAGa', 'NOTEc', 'NOTEgone', 'TAGlater'])
  assert.deepEqual((await pull({ cursor })).changes, [])
})

test('补充标签允许读到上限之后的删除，主列表和分页进度仍受本次上限约束', async () => {
  const pull = fixture({ serverSeq: 6, deleted: true })
  const page = await pull({ limit: 20 })
  assert.deepEqual(page.tags, [{ entityType: 'TAG', entityId: 'later', serverSeq: 6, deleted: true }])
  assert.equal(page.changes.at(-1).serverSeq, 4)
  assert.equal(page.hasMore, false)
})

test('无效页大小和不完整游标拒绝，超前游标要求重拉', async () => {
  const pull = fixture()
  assert.equal((await pull({ limit: 21 })).access, 'INVALID')
  assert.equal((await pull({ cursor: { serverSeq: 1 } })).access, 'INVALID')
  assert.equal((await pull({ cursor: { serverSeq: 9, entityType: 'TAG', entityId: 'a' } })).access, 'RESET')
})
