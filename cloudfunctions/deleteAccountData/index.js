'use strict'

const app = require('@cloudbase/node-sdk').init({})
const { tcb } = require('tencentcloud-sdk-nodejs-tcb')
const { retryPendingDeletions } = require('./deleteAccount')
const { createAdapters, handleDeletion } = require('./runtime')

/** 仅从云函数运行环境读取临时凭据；请求体不能指定环境或管理权限。 */
function adapters() {
  const env = process.env
  const EnvId = env.TCB_ENV || env.SCF_NAMESPACE
  const credential = {
    secretId: env.TENCENTCLOUD_SECRETID,
    secretKey: env.TENCENTCLOUD_SECRETKEY,
    token: env.TENCENTCLOUD_SESSIONTOKEN,
  }
  if (!EnvId || !Object.values(credential).every(Boolean)) throw new Error('缺少运行时配置')
  const admin = new tcb.v20180608.Client({
    credential, region: env.TENCENTCLOUD_REGION || 'ap-shanghai',
  })
  return createAdapters(app, admin, EnvId)
}

/** 用户入口不接受指定 UID、验证码挑战 ID 或调度参数。 */
exports.main = async event => {
  try {
    return await handleDeletion(app.auth().getUserInfo(), event, adapters())
  } catch {
    return { status: 'UNAVAILABLE' }
  }
}

/** 单独部署为仅定时触发的入口，绝不依据用户事件字段切换到此处理器。 */
exports.retry = async event => {
  if (event?.Type !== 'Timer' || app.auth().getUserInfo()?.uid) return { status: 'DENIED' }
  const deps = adapters()
  let cursor = null
  do {
    const page = await retryPendingDeletions(deps, cursor)
    cursor = page.nextCursor
  } while (cursor)
}
