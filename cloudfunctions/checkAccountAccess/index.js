'use strict'

const app = require('@cloudbase/node-sdk').init({})
const { tcb } = require('tencentcloud-sdk-nodejs-tcb')
const { withActiveAccount } = require('./access')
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
exports.main = async () => withActiveAccount(
  app.auth().getUserInfo(),
  { lookup, isFrozen: uid => isFrozen(app.database(), uid) },
  uid => ({ access: 'ACTIVE', uid })
)
