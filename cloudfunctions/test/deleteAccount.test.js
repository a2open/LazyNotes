'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const { deleteAccount, resumeDeletion, retryPendingDeletions } = require('../deleteAccountData/deleteAccount')
const { loadProgress } = require('../deleteAccountData/progress')

const identity = { uid: 'u-1', isAnonymous: false }

function createMemoryDeps(overrides = {}) {
  const store = new Map()
  const calls = []
  const controls = {}
  // 事务先写副本，回调成功才提交；按顺序处理并发事务，外部清理仍可交错。
  const collection = records => name => ({
    where(filter) {
      const rows = [...records].filter(([key, value]) =>
        key.startsWith(name + '/') && filter.stage.includes(value.stage)
      ).map(([key]) => ({ _id: key.slice(name.length + 1) }))
        .filter(row => !filter._id || row._id > filter._id)
      return {
        orderBy: () => ({
          limit: count => ({ get: async () => ({ data: rows.slice(0, count) }) }),
        }),
      }
    },
    doc: uid => ({
      async set(value) {
        if (name === 'account_freezes') {
          calls.push(`freeze:${uid}`)
          await overrides.freeze?.(uid)
        }
        if (value.stage === controls.failStage && value.stage) throw new Error('progress write failed')
        records.set(`${name}/${uid}`, value)
      },
      async get() {
        const data = records.get(`${name}/${uid}`)
        if (!data) throw Object.assign(new Error(), { code: 'DOCUMENT_NOT_FOUND' })
        return { data }
      },
    }),
  })
  let tail = Promise.resolve()
  const db = {
    command: { in: values => values, gt: cursor => cursor },
    collection: collection(store),
    runTransaction(block) {
      const result = tail.then(async () => {
        const draft = new Map(store)
        const value = await block({ collection: collection(draft) })
        for (const [key, row] of draft) store.set(key, row)
        return value
      })
      tail = result.catch(() => {})
      return result
    },
  }
  const deps = {
    db,
    verifyEmailCode: async (uid, code) => {
      calls.push(`verify:${uid}:${code}`)
      return 'VALID'
    },
    clearBusinessData: async uid => calls.push(`data:${uid}`),
    clearAvatars: async uid => calls.push(`avatars:${uid}`),
    deleteIdentity: async uid => calls.push(`identity:${uid}`),
    ...overrides,
  }
  return { deps, calls, store, controls }
}

test('匿名或缺失身份直接拒绝注销，不发起任何查询或写入', async () => {
  const fail = () => assert.fail('不应执行任何步骤')
  const deps = { db: { collection: fail, runTransaction: fail }, verifyEmailCode: fail, clearBusinessData: fail, clearAvatars: fail, deleteIdentity: fail }
  for (const user of [null, {}, { uid: ' ' }, { ...identity, isAnonymous: true }]) {
    assert.deepEqual(await deleteAccount(user, { verificationCode: '123456' }, deps), { status: 'REAUTHENTICATE' })
  }
})

test('验证码为空、错误或过期时不写冻结记录，账号保持可恢复', async () => {
  const { deps, calls } = createMemoryDeps({
    verifyEmailCode: async (_, code) => (code === '000000' ? 'EXPIRED_CODE' : 'INVALID_CODE'),
  })
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '   ' }, deps), { status: 'INVALID_CODE' })
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '111111' }, deps), { status: 'INVALID_CODE' })
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '000000' }, deps), { status: 'EXPIRED_CODE' })
  assert.deepEqual(calls, [])
})

test('正常注销严格按验证 → 冻结 → 清业务数据 → 清头像 → 删身份顺序执行', async () => {
  const { deps, calls } = createMemoryDeps()
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '654321' }, deps), { status: 'COMPLETED' })
  assert.deepEqual(calls, [
    'verify:u-1:654321',
    'freeze:u-1',
    'data:u-1',
    'avatars:u-1',
    'identity:u-1',
  ])
  // 重复调用保持幂等完成，不重复执行清理。
  assert.deepEqual(await deleteAccount(identity, {}, deps), { status: 'COMPLETED' })
  assert.equal(calls.length, 5)
})

test('业务数据、头像或身份删除中断时持久化断点，重试从中断步续跑且无需重复验证', async () => {
  let failData = true
  let failAvatars = true
  let failIdentity = true
  const { deps, calls } = createMemoryDeps({
    clearBusinessData: async uid => {
      calls.push(`data:${uid}`)
      if (failData) {
        failData = false
        throw new Error('db timeout')
      }
    },
    clearAvatars: async uid => {
      calls.push(`avatars:${uid}`)
      if (failAvatars) {
        failAvatars = false
        throw new Error('cos timeout')
      }
    },
    deleteIdentity: async uid => {
      calls.push(`identity:${uid}`)
      if (failIdentity) {
        failIdentity = false
        throw new Error('auth timeout')
      }
    },
  })

  // 第一次：冻结成功，清业务数据中断。
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '123456' }, deps), {
    status: 'CLEANUP_INTERRUPTED',
    stage: 'FROZEN',
  })
  // 第二次重试：跳过验证和冻结，清业务数据成功，清头像中断。
  assert.deepEqual(await deleteAccount(identity, {}, deps), {
    status: 'CLEANUP_INTERRUPTED',
    stage: 'DATA_CLEARED',
  })
  // 第三次重试：清头像成功，删身份中断。
  assert.deepEqual(await deleteAccount(identity, {}, deps), {
    status: 'CLEANUP_INTERRUPTED',
    stage: 'AVATAR_CLEARED',
  })
  // 第四次重试：删身份成功，注销完成。
  assert.deepEqual(await deleteAccount(identity, {}, deps), { status: 'COMPLETED' })

  assert.deepEqual(calls, [
    'verify:u-1:123456',
    'freeze:u-1',
    'data:u-1',
    'data:u-1',
    'avatars:u-1',
    'avatars:u-1',
    'identity:u-1',
    'identity:u-1',
  ])
})

test('冻结写入本身失败时返回 UNAVAILABLE，未进入不可逆状态', async () => {
  const { deps } = createMemoryDeps({
    freeze: async () => { throw new Error('freeze write failed') },
  })
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '123456' }, deps), { status: 'UNAVAILABLE' })
})

test('首个断点写入失败时冻结一并回滚，不能无验证启动清理', async () => {
  const { deps, controls, store } = createMemoryDeps()
  controls.failStage = 'FROZEN'
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '123456' }, deps), { status: 'UNAVAILABLE' })
  assert.equal(store.size, 0)
  assert.deepEqual(await resumeDeletion(identity.uid, deps), { status: 'NOT_STARTED' })
  assert.deepEqual(await deleteAccount(identity, {}, deps), { status: 'INVALID_CODE' })
})

test('身份已删除但完成记录写入失败，服务端无需用户会话即可收尾', async () => {
  let deleted = false
  const { deps, controls } = createMemoryDeps({
    async deleteIdentity() {
      if (deleted) throw Object.assign(new Error('gone'), { code: 'IDENTITY_NOT_FOUND' })
      deleted = true
    },
  })
  controls.failStage = 'COMPLETED'
  assert.deepEqual(await deleteAccount(identity, { verificationCode: '123456' }, deps),
    { status: 'CLEANUP_INTERRUPTED', stage: 'AVATAR_CLEARED' })
  assert.equal(deleted, true)
  controls.failStage = null
  const batch = await retryPendingDeletions(deps)
  assert.deepEqual(batch.results, [{ status: 'COMPLETED' }])
  assert.equal(batch.nextCursor, identity.uid)
  assert.deepEqual(await retryPendingDeletions(deps, batch.nextCursor), { results: [], nextCursor: null })
  assert.equal(await loadProgress(deps.db, identity.uid), 'COMPLETED')
})

test('两个请求交错，迟到的清理结果不能覆盖已完成阶段', async () => {
  let release, started
  const wait = new Promise(resolve => { release = resolve })
  const entered = new Promise(resolve => { started = resolve })
  const { deps } = createMemoryDeps()
  const slow = deleteAccount(identity, { verificationCode: '123456' }, {
    ...deps,
    clearBusinessData: async () => { started(); await wait },
    clearAvatars: async () => { throw new Error('stale operation') },
  })
  await entered
  assert.deepEqual(await deleteAccount(identity, {}, deps), { status: 'COMPLETED' })
  release()
  assert.deepEqual(await slow, { status: 'COMPLETED' })
  assert.equal(await loadProgress(deps.db, identity.uid), 'COMPLETED')
})

test('服务端分页补偿只处理已冻结的未完成账号，单个失败不影响下一页', async () => {
  const { deps, store, calls } = createMemoryDeps({
    async deleteIdentity(uid) {
      if (uid === 'u00') throw new Error('temporary failure')
      calls.push(uid)
    },
  })
  for (let i = 0; i < 21; i++) {
    store.set(`account_deletions/u${String(i).padStart(2, '0')}`, { stage: 'AVATAR_CLEARED' })
  }
  store.set('account_deletions/old', { stage: 'COMPLETED' })
  const first = await retryPendingDeletions(deps)
  assert.equal(first.nextCursor, 'u19')
  assert.equal(first.results[0].status, 'CLEANUP_INTERRUPTED')
  assert.equal(first.results.filter(r => r.status === 'COMPLETED').length, 19)
  const second = await retryPendingDeletions(deps, first.nextCursor)
  assert.deepEqual(second.results, [{ status: 'COMPLETED' }])
  assert.equal(calls.length, 20)
  assert.equal(calls.at(-1), 'u20')
  assert.equal(await loadProgress(deps.db, 'u00'), 'AVATAR_CLEARED')
})
