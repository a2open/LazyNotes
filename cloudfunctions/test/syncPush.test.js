'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const { createMemoryDeps } = require('./memoryDb')
const { syncPush } = require('../checkAccountAccess/syncPush')
const { advanceProgress } = require('../deleteAccountData/progress')

const lookup = async uid => ({
  Total: 1, UserList: [{ Uid: uid, UserStatus: 'ACTIVE', Type: 'externalUser' }]
})
const note = (opId, body) => ({
  opId, entityType: 'NOTE', entityId: 'n', action: 'UPSERT',
  payload: { body, createdAtMs: 1, updatedAtMs: 2, tagIds: [] }
})

function fixture() {
  const { deps: { db }, store } = createMemoryDeps()
  const send = (op, uid = 'a') => syncPush({ uid }, op, { db, lookup })
  const rows = name => [...store].filter(([k]) => k.startsWith(name + '/')).map(([, v]) => v)
  return { db, send, rows }
}

// 04.6a：与共享层 NoteInputTest 对照。拒绝内容时不能写入对象、回执或占用序号。
test('拒绝空白正文与包含非法字符的标签，正文里的非空白内容原样保存', async () => {
  const { send, rows } = fixture()
  const tag = name => send({ entityType: 'TAG', action: 'UPSERT', opId: 'tag', entityId: 't', payload: { name } })
  const spaces = '\t\n\u000B\u000C\r\u001C\u001D\u001E\u001F \u0085\u00A0\u1680\u2000\u200A\u2028\u2029\u202F\u205F\u3000'
  for (const space of spaces) {
    assert.equal((await send(note('n', space))).access, 'INVALID', String(space.codePointAt(0)))
    assert.equal((await send(note('n', space + '\uFEFF' + space))).access, 'INVALID')
    assert.equal((await tag('wo' + space + 'rk')).access, 'INVALID')
  }
  for (const name of ['', '\uFEFFwork', 'wo\uFEFFrk', 'work\uFEFF', ' work', 'a，b', 'a#b']) {
    assert.equal((await tag(name)).access, 'INVALID')
  }
  assert.equal(rows('sync_operations').length, 0)
  assert.equal(rows('tags').length, 0)
  assert.equal(rows('notes').length, 0)
  assert.equal((await tag('Straße')).serverSeq, 1)
  assert.equal(rows('tags')[0].nameKey, 'STRASSE')
  const body = '正文 #wo\uFEFFrk'
  assert.equal((await send(note('n', body))).serverSeq, 2)
  assert.equal(rows('notes')[0].body, body)
})

test('按 Unicode 17 字素限制正文，标签引用最多九个且不可重复', async () => {
  for (const unit of ['e\u0301', '👨‍👩‍👧‍👦', 'a\u1ACF']) {
    const { send } = fixture()
    const op = note('n', '文'.repeat(999) + unit)
    const ids = Array.from({ length: 9 }, (_, i) => 't' + i)
    for (const extra of ['t0', 't9']) {
      op.payload.tagIds = [...ids, extra]
      assert.equal((await send(op)).access, 'INVALID')
    }
    op.payload.tagIds = ['t0', 't0']
    assert.equal((await send(op)).access, 'INVALID')
    op.payload.tagIds = ids
    assert.equal((await send(note('bad', op.payload.body + '文'))).access, 'INVALID')
    assert.equal((await send(op)).serverSeq, 1, unit)
  }
})

test('首个回执丢失，后续编辑成功后重放只返回原序号，账号间操作 ID 隔离', async () => {
  const { send, rows } = fixture()
  const first = note('one', '初稿')
  const receipts = await Promise.all([send(first), send(first), send(note('two', '终稿'))])
  assert.deepEqual(receipts.map(it => it.serverSeq), [1, 1, 2])
  assert.deepEqual(await send(first), receipts[0])
  assert.equal(rows('notes')[0].body, '终稿')
  assert.equal(rows('sync_operations').length, 2)
  assert.ok(rows('sync_operations').every(row => !('body' in row) && !('payload' in row)))
  assert.equal((await send({ ...first, uid: 'a' }, 'b')).serverSeq, 1)
  assert.deepEqual(rows('notes').map(row => row.uid), ['a', 'b'])
})

test('先删后改不复活，标签与笔记共享序号，拒绝复用操作 ID 改写目标', async () => {
  const { send, rows } = fixture()
  const remove = { ...note('delete', ''), action: 'DELETE', payload: null }
  assert.equal((await send(remove)).deleted, true)
  assert.equal((await send(note('late', '迟到'))).deleted, true)
  assert.equal(rows('notes')[0].body, undefined)
  assert.equal((await send({ ...remove, entityId: 'other' })).access, 'INVALID')
  const tag = { entityType: 'TAG', action: 'UPSERT', opId: 'tag', entityId: 't', payload: { name: 'Work' } }
  assert.equal((await send(tag)).serverSeq, 2)
  assert.equal(rows('tags')[0].nameKey, 'WORK')
})

test('身份检查后发生冻结，事务内再次检查，禁止在途写入', async () => {
  const { db, rows } = fixture()
  const result = await syncPush({ uid: 'a' }, note('n', '草稿'), {
    db, lookup: async uid => {
      await advanceProgress(db, uid, 'FROZEN')
      return lookup(uid)
    }
  })
  assert.equal(result.access, 'REAUTHENTICATE')
  assert.equal(rows('sync_operations').length, 0)
  assert.equal(rows('notes').length, 0)
  assert.equal(rows('sync_counters').find(row => !row.gate).frozen, true)
  assert.equal(rows('sync_counters').find(row => row.gate).uid, 'a')
})

test('回执写入故障整笔回滚，原 ID 可重试，非法输入不占用序号', async () => {
  const { db, send, rows } = fixture()
  const op = note('one', '测试')
  const original = db.runTransaction
  db.runTransaction = block => original(tx => block({
    collection: name => {
      if (name !== 'sync_operations') return tx.collection(name)
      return { doc: id => ({ ...tx.collection(name).doc(id), set: async () => { throw Error('conflict') } }) }
    }
  }))
  assert.equal((await send(op)).access, 'UNAVAILABLE')
  assert.equal(rows('notes').length, 0)
  assert.equal(rows('sync_counters').length, 0)
  db.runTransaction = original
  assert.equal((await send(note('bad', '字'.repeat(1001)))).access, 'INVALID')
  assert.equal((await send(op)).serverSeq, 1)
})

test('A03 交换设备时钟和上传顺序，最后成功的编辑胜出，删除后重放不恢复关联', async () => {
  for (const fast of ['a', 'b']) {
    for (const last of ['a', 'b']) {
      for (const deleteFirst of [true, false]) {
        const { send, rows } = fixture()
        await send({ entityType: 'TAG', action: 'UPSERT', opId: 'tag', entityId: 't', payload: { name: '工作' } })
        const create = note('create', '初稿')
        const original = await send(create)
        const edit = device => ({
          ...note(device, device),
          payload: { ...note(device, device).payload, updatedAtMs: device === fast ? 9000 : 100, tagIds: ['t'] }
        })
        const first = edit(last === 'a' ? 'b' : 'a')
        const earlier = await send(first)
        const winner = await send(edit(last))
        assert.ok(winner.serverSeq > earlier.serverSeq)
        assert.deepEqual(rows('notes').map(row => row.body), [last])
        assert.deepEqual(await send(first), earlier)
        assert.equal(rows('notes')[0].body, last)

        const remove = { ...create, opId: 'delete', action: 'DELETE', payload: null }
        const offline = note('offline', '离线编辑')
        offline.payload.tagIds = ['t']
        if (deleteFirst) {
          // 迟到的编辑复用删除序号，不能推进拉取游标。
          const deletion = await send(remove)
          const late = await send(offline)
          assert.equal(late.deleted, true)
          assert.equal(late.serverSeq, deletion.serverSeq)
        } else {
          assert.equal((await send(offline)).deleted, false)
          await send(remove)
        }
        assert.deepEqual(await send(create), original)
        assert.deepEqual(await send(edit(last)), winner)
        const notes = rows('notes')
        assert.equal(notes.length, 1)
        assert.equal(notes[0].deleted, true)
        assert.equal(notes[0].body, undefined)
        assert.equal(notes[0].tagIds, undefined)
      }
    }
  }
})

test('拒绝响应绑定账号和操作，同目标不同内容不能复用回执', async () => {
  const { send, rows } = fixture()
  assert.deepEqual(await send(note('bad', ' ')), {
    access: 'INVALID', uid: 'a', opId: 'bad', reason: 'CONTENT_REJECTED'
  })
  const first = await send(note('one', '初稿'))
  assert.deepEqual(await send(note('one', '修改')), {
    access: 'INVALID', uid: 'a', opId: 'one', reason: 'OP_ID_CONFLICT'
  })
  assert.deepEqual(await send(note('one', '初稿')), first)
  assert.equal(rows('notes')[0].body, '初稿')
  assert.equal(rows('sync_operations').length, 1)
})
