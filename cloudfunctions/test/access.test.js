'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const { checkAccountAccess, withActiveAccount: authorize } = require('../checkAccountAccess/access')
const { freezeAccount, isFrozen } = require('../checkAccountAccess/freeze')
const withActiveAccount = (user, lookup, handle) => authorize(user, { lookup, isFrozen: () => false }, handle)

const identity = { uid: 'a', isAnonymous: false }
const active = { Uid: 'a', UserStatus: 'ACTIVE', Type: 'externalUser' }
const result = account => ({ Total: 1, UserList: [account] })
const forbidden = () => assert.fail('拒绝访问时不应调用业务逻辑')

test('冻结先于身份删除，重复冻结不影响其他账号', async () => {
  const frozen = new Map()
  const db = { collection: () => ({
    doc: uid => ({
      set: value => frozen.set(uid, value),
      get() {
        if (!frozen.has(uid)) throw Object.assign(new Error(), { code: 'DOCUMENT_NOT_FOUND' })
        return { data: frozen.get(uid) }
      }
    })
  }) }
  const checks = { lookup: async () => result(active), isFrozen: uid => isFrozen(db, uid) }
  await freezeAccount(db, 'a')
  await freezeAccount(db, 'a')
  assert.deepEqual(await authorize(identity, checks, forbidden), { access: 'REAUTHENTICATE' })
  assert.equal(await isFrozen(db, 'b'), false)
  checks.isFrozen = async () => { throw new Error('timeout') }
  assert.deepEqual(await authorize(identity, checks, forbidden), { access: 'UNAVAILABLE' })
})

test('同一令牌再次请求时重新查询，账号删除后拒绝访问', async () => {
  let account = result(active)
  const lookup = async uid => {
    assert.equal(uid, identity.uid)
    return account
  }
  assert.equal(await withActiveAccount(identity, lookup, uid => uid), 'a')
  account = { Total: 0, UserList: [] }
  assert.deepEqual(await withActiveAccount(identity, lookup, forbidden), { access: 'REAUTHENTICATE' })
})

test('匿名或缺失身份不发起管理端查询', async () => {
  for (const user of [null, {}, { uid: ' ' }, { ...identity, isAnonymous: true }]) {
    assert.deepEqual(await withActiveAccount(user, forbidden, forbidden), { access: 'REAUTHENTICATE' })
  }
})

test('冻结的账号不允许继续使用旧会话', async () => {
  const lookup = async () => result({ ...active, UserStatus: 'BLOCKED' })
  assert.deepEqual(await withActiveAccount(identity, lookup, forbidden), { access: 'REAUTHENTICATE' })
})

test('管理接口故障、身份不匹配、状态不明确时均拒绝访问，客户端可稍后重试', async () => {
  for (const response of [
    null, {}, { Total: 1, UserList: [] }, { Total: 2, UserList: [active, active] },
    result({ ...active, Uid: 'b' }), result({ ...active, Type: 'internalUser' }),
    result({ ...active, UserStatus: 'UNKNOWN' })
  ]) {
    assert.deepEqual(await withActiveAccount(identity, async () => response, forbidden), { access: 'UNAVAILABLE' })
  }
  const unavailable = async () => { throw new Error('timeout') }
  assert.deepEqual(await withActiveAccount(identity, unavailable, forbidden), { access: 'UNAVAILABLE' })
})

test('会话恢复仅返回当前账号的展示邮箱和身份，不透传管理端资料', async () => {
  const email = 'a@example.invalid'
  const checks = { lookup: async () => result({ ...active, Email: email }), isFrozen: () => false }
  assert.deepEqual(await checkAccountAccess(identity, checks), { access: 'ACTIVE', uid: 'a', email })
})
