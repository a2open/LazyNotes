'use strict'

const app = require('@cloudbase/node-sdk').init({})
const { tcb } = require('tencentcloud-sdk-nodejs-tcb')
const { checkAccountAccess } = require('./access')
const { isFrozen } = require('./freeze')

/** 使用本次云函数运行时的临时凭据，不接受请求体指定的环境、账号或密钥。 */
async function lookup(uid) {
  const {
    TENCENTCLOUD_SECRETID: secretId,
    TENCENTCLOUD_SECRETKEY: secretKey,
    TENCENTCLOUD_SESSIONTOKEN: token,
    TCB_ENV, SCF_NAMESPACE, TENCENTCLOUD_REGION
  } = process.env
  const EnvId = TCB_ENV || SCF_NAMESPACE
  if (!EnvId || !secretId || !secretKey || !token) return null
  const client = new tcb.v20180608.Client({
    credential: { secretId, secretKey, token },
    region: TENCENTCLOUD_REGION || 'ap-shanghai',
    profile: { httpProfile: { reqTimeout: 3 } }
  })
  const { Data } = await client.DescribeUserList({ EnvId, UidList: [uid] })
  return Data
}

/** 供客户端恢复会话时核对账号，结果不能作为后续业务请求的授权凭据。 */
exports.main = async () => checkAccountAccess(
  app.auth().getUserInfo(),
  { lookup, isFrozen: uid => isFrozen(app.database(), uid) }
)

/** syncPush 与会话检查共享部署目录，独立事件入口仅采用运行时身份。 */
exports.push = async event => require('./syncPush').syncPush(
  app.auth().getUserInfo(), event, { db: app.database(), lookup }
)

/** 增量拉取单独部署为 syncPull，运行时账号决定可见范围。 */
exports.pull = async event => require('./syncPull').syncPull(
  app.auth().getUserInfo(), event, { db: app.database(), lookup }
)

/** 个人资料读写与私有头像替换单独部署为 userProfile，按运行时身份隔离归属。 */
exports.profile = async event => require('./userProfile').userProfile(
  app.auth().getUserInfo(),
  event,
  {
    db: app.database(),
    storage: app,
    envId: process.env.TCB_ENV || process.env.SCF_NAMESPACE || '',
    lookup,
  },
)
