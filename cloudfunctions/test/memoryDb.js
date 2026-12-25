'use strict'

function createMemoryDeps(overrides = {}) {
  const store = new Map()
  const calls = []
  const controls = {}
  // 事务先写副本，回调成功才提交；按顺序处理并发事务，外部清理仍可交错。
  const collection = records => name => ({
    where(filter) {
      if ('uid' in filter) {
        const rows = [...records].filter(([key, value]) =>
          key.startsWith(name + '/') && filter.uid === value.uid
        ).map(([key, value]) => ({ ...value, _id: key.slice(name.length + 1) }))
        return { limit: count => ({ get: async () => ({ data: rows.slice(0, count) }) }) }
      }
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
      async remove() { records.delete(name + "/" + uid) },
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

module.exports = { createMemoryDeps }
