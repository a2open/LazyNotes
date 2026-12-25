'use strict'

const { test } = require('node:test')
const assert = require('node:assert/strict')
const { createMemoryDeps } = require('./memoryDb')
const { createAdapters, handleDeletion } = require('../deleteAccountData/runtime')

function fixture() {
  const { deps: { db }, store } = createMemoryDeps()
  let account = { Uid: 'alice', Email: 'alice@example.org', Type: 'externalUser', UserStatus: 'ACTIVE' }
  const deleted = []
  const requests = []
  const admin = {
    async DescribeUserList() {
      return { Data: { Total: account ? 1 : 0, UserList: account ? [account] : [] } }
    },
    async DeleteUsers({ Uids }) {
      deleted.push(...Uids)
      account = null
    },
  }
  const app = {
    database: () => db,
    async deleteFile({ fileList }) {
      deleted.push(...fileList)
      return { fileList: [{ fileID: fileList[0], code: 'SUCCESS' }] }
    },
  }
  const deps = createAdapters(app, admin, 'dev', async (url, options) => {
    const body = JSON.parse(options.body)
    requests.push(body)
    const ok = url.endsWith('/verification') || body.verification_code === '456789'
    return { ok, status: ok ? 200 : 400, json: async () => ok
      ? { verification_id: 'server', verification_token: 'valid' } : { error: 'invalid' } }
  })
  const invoke = event => handleDeletion({ uid: 'alice' }, event, deps)
  return { deps, store, requests, deleted, invoke }
}

test('发码和校验由运行时身份绑定，客户端伪造邮箱、挑战和续跑标记无效', async () => {
  const { deps, store, requests, invoke } = fixture()
  assert.equal((await handleDeletion(null, { action: 'sendCode' }, deps)).status, 'REAUTHENTICATE')
  await invoke({ action: 'sendCode', uid: 'bob', email: 'bob@example.org' })
  assert.deepEqual(requests[0], { email: 'alice@example.org', target: 'USER' })
  const bad = await invoke({ action: 'delete', verificationCode: '123456', id: 'forged', resumingCleanup: true })
  assert.equal(bad.status, 'INVALID_CODE')
  assert.equal(requests[1].verification_id, 'server')
  store.get('deletion_challenges/alice').sentAt = 1
  assert.equal((await invoke({ action: 'delete', verificationCode: '456789' })).status, 'EXPIRED_CODE')
  assert.equal(store.has('account_freezes/alice'), false)
})

test('多页清理只删除当前账号，保留冻结记录，重复请求不重复删除', async () => {
  const { store, invoke, deleted } = fixture()
  for (let n = 0; n < 42; n++) store.set('notes/' + n, { uid: 'alice' })
  store.set('notes/other', { uid: 'bob' })
  const avatarFileID = 'cloud://dev.bucket/avatars/alice/image.jpg'
  store.set('profiles/alice', { avatarFileID })
  await invoke({ action: 'sendCode' })
  assert.equal((await invoke({ action: 'delete', verificationCode: '456789' })).status, 'COMPLETED')
  assert.equal((await invoke({ action: 'delete' })).status, 'COMPLETED')
  assert.deepEqual(deleted, [avatarFileID, 'alice'])
  assert.deepEqual([...store.keys()].sort(), ['account_deletions/alice', 'account_freezes/alice', 'notes/other'])
})

test('头像引用越界时不删除其他用户文件或当前身份，修复后从断点继续', async () => {
  const { store, invoke, deleted } = fixture()
  store.set('profiles/alice', { avatarFileID: 'cloud://dev.bucket/avatars/bob/other.jpg' })
  await invoke({ action: 'sendCode' })
  assert.equal((await invoke({ action: 'delete', verificationCode: '456789' })).status, 'CLEANUP_INTERRUPTED')
  assert.deepEqual(deleted, [])
  store.set('profiles/alice', {})
  assert.equal((await invoke({ action: 'delete' })).status, 'COMPLETED')
  assert.deepEqual(deleted, ['alice'])
})
