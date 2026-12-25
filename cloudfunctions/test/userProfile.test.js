'use strict'

const test = require('node:test')
const assert = require('node:assert/strict')
const { userProfile } = require('../checkAccountAccess/userProfile')

const ENV_ID = 'lazynotes-dev'
const JPEG_BASE64 = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]).toString('base64')
const PNG_BASE64 = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00]).toString('base64')

function createStore({ failTxWrite = false } = {}) {
  const tables = new Map()
  const doc = (name, id) => ({
    async get() {
      const value = tables.get(name)?.get(id)
      if (!value) throw Object.assign(new Error('missing'), { code: 'DOCUMENT_NOT_FOUND' })
      return { data: structuredClone(value) }
    },
    async set(value) {
      if (failTxWrite && name === 'profiles') throw new Error('db write failed')
      if (!tables.has(name)) tables.set(name, new Map())
      tables.get(name).set(id, structuredClone(value))
    },
  })
  const db = {
    collection: name => ({ doc: id => doc(name, id) }),
    async runTransaction(fn) {
      const snapshot = structuredClone(tables)
      try {
        return await fn({ collection: name => ({ doc: id => doc(name, id) }) })
      } catch (error) {
        tables.clear()
        for (const [k, v] of snapshot) tables.set(k, v)
        throw error
      }
    },
  }
  return { db, tables }
}

function createStorage() {
  const files = new Map()
  const deleted = []
  return {
    files,
    deleted,
    async uploadFile({ cloudPath, fileContent }) {
      const fileID = `cloud://${ENV_ID}.bucket-1/${cloudPath}`
      files.set(fileID, fileContent)
      return { fileID }
    },
    async getTempFileURL({ fileList }) {
      return {
        fileList: fileList.map(fileID => ({
          fileID,
          tempFileURL: files.has(fileID) ? `https://signed.example/${encodeURIComponent(fileID)}` : '',
        })),
      }
    },
    async deleteFile({ fileList }) {
      for (const fileID of fileList) {
        deleted.push(fileID)
        files.delete(fileID)
      }
      return { fileList: fileList.map(fileID => ({ fileID, code: 'SUCCESS' })) }
    },
  }
}

const activeLookup = async uid => ({
  Total: 1,
  UserList: [{ Uid: uid, UserStatus: 'ACTIVE', Type: 'externalUser', Email: `${uid}@example.com` }],
})

test('匿名或冻结账号拒绝访问个人资料', async () => {
  const { db, tables } = createStore()
  const storage = createStorage()
  const anon = await userProfile({ uid: '', isAnonymous: true }, { action: 'get' }, { db, storage, envId: ENV_ID, lookup: activeLookup })
  assert.equal(anon.access, 'REAUTHENTICATE')

  tables.set('account_freezes', new Map([['u-1', { frozen: true }]]))
  const frozen = await userProfile({ uid: 'u-1' }, { action: 'updateNickname', nickname: '小满' }, { db, storage, envId: ENV_ID, lookup: activeLookup })
  assert.equal(frozen.access, 'REAUTHENTICATE')
})

test('读写昵称规范化、清空与字素簇长度校验，并按 UID 隔离', async () => {
  const { db } = createStore()
  const storage = createStorage()
  const deps = { db, storage, envId: ENV_ID, lookup: activeLookup }

  const empty = await userProfile({ uid: 'u-a' }, { action: 'get' }, deps)
  assert.deepEqual(empty, { access: 'ACTIVE', uid: 'u-a', nickname: null, avatarFileID: null, avatarUrl: null })

  const saved = await userProfile({ uid: 'u-a' }, { action: 'updateNickname', nickname: '  小满  ' }, deps)
  assert.deepEqual(saved, { access: 'ACTIVE', uid: 'u-a', nickname: '小满' })

  // 账号 B 不可见账号 A 的昵称。
  const other = await userProfile({ uid: 'u-b' }, { action: 'get' }, deps)
  assert.equal(other.nickname, null)

  // 24 个复合 Emoji 合法，25 个拒绝。
  const okEmoji = await userProfile({ uid: 'u-a' }, { action: 'updateNickname', nickname: '👨‍👩‍👧‍👦'.repeat(24) }, deps)
  assert.equal(okEmoji.access, 'ACTIVE')
  const tooLong = await userProfile({ uid: 'u-a' }, { action: 'updateNickname', nickname: '字'.repeat(25) }, deps)
  assert.equal(tooLong.access, 'INVALID')

  const cleared = await userProfile({ uid: 'u-a' }, { action: 'updateNickname', nickname: '   ' }, deps)
  assert.deepEqual(cleared, { access: 'ACTIVE', uid: 'u-a', nickname: null })
})

test('替换私有头像成功后清理旧文件并回读签名 URL，非法图片被拦截', async () => {
  const { db } = createStore()
  const storage = createStorage()
  const deps = { db, storage, envId: ENV_ID, lookup: activeLookup }

  const bad = await userProfile({ uid: 'u-1' }, { action: 'replaceAvatar', imageBase64: Buffer.from('not-an-image').toString('base64') }, deps)
  assert.equal(bad.access, 'INVALID')
  assert.equal(storage.files.size, 0)

  const first = await userProfile({ uid: 'u-1' }, { action: 'replaceAvatar', imageBase64: JPEG_BASE64 }, deps)
  assert.equal(first.access, 'ACTIVE')
  assert.match(first.avatarFileID, /^cloud:\/\/lazynotes-dev\.bucket-1\/avatars\/u-1\/[a-f0-9-]+\.jpg$/)
  assert.equal('avatarUrl' in first, false)

  const second = await userProfile({ uid: 'u-1' }, { action: 'replaceAvatar', imageBase64: PNG_BASE64 }, deps)
  assert.equal(second.access, 'ACTIVE')
  assert.match(second.avatarFileID, /\.png$/)
  assert.deepEqual(storage.deleted, [first.avatarFileID])

  const fetched = await userProfile({ uid: 'u-1' }, { action: 'get' }, deps)
  assert.equal(fetched.avatarFileID, second.avatarFileID)
  assert.ok(fetched.avatarUrl.startsWith('https://signed.example/'))
})

test('资料表写入失败时回收新上传孤儿文件且保留旧头像', async () => {
  const { db, tables } = createStore({ failTxWrite: true })
  const storage = createStorage()
  const oldFileID = `cloud://${ENV_ID}.bucket-1/avatars/u-1/old.jpg`
  storage.files.set(oldFileID, Buffer.from([0xff, 0xd8, 0xff]))
  tables.set('profiles', new Map([['u-1', { uid: 'u-1', nickname: '小满', avatarFileID: oldFileID }]]))

  const res = await userProfile({ uid: 'u-1' }, { action: 'replaceAvatar', imageBase64: JPEG_BASE64 }, { db, storage, envId: ENV_ID, lookup: activeLookup })
  assert.equal(res.access, 'UNAVAILABLE')
  // 新上传的文件被清理，旧头像和旧资料原封不动。
  assert.equal(storage.files.size, 1)
  assert.ok(storage.files.has(oldFileID))
  assert.equal(storage.deleted.length, 1)
  assert.notEqual(storage.deleted[0], oldFileID)
  assert.equal(tables.get('profiles').get('u-1').avatarFileID, oldFileID)
})

test('上传后事务提交前账号被冻结时回滚事务、不残留 gate 文档并回收孤儿文件', async () => {
  const { db, tables } = createStore()
  const baseStorage = createStorage()
  const storage = {
    ...baseStorage,
    async uploadFile(args) {
      const res = await baseStorage.uploadFile(args)
      // 模拟头像上传期间注销流程完成冻结并已清空 sync_counters。
      tables.set('account_freezes', new Map([['u-1', { frozen: true }]]))
      tables.delete('sync_counters')
      return res
    },
  }

  const res = await userProfile(
    { uid: 'u-1' },
    { action: 'replaceAvatar', imageBase64: JPEG_BASE64 },
    { db, storage, envId: ENV_ID, lookup: activeLookup },
  )
  assert.equal(res.access, 'REAUTHENTICATE')
  assert.equal(baseStorage.files.size, 0)
  assert.equal(baseStorage.deleted.length, 1)
  assert.equal(tables.get('sync_counters')?.has('gate-u-1') ?? false, false)
})
