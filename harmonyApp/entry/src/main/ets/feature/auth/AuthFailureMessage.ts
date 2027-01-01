import { AuthFailureReason } from '../../core/generated/SharedEnums';

/** 与其他平台共用认证失败分类，只展示固定提示，避免暴露服务端原文。 */
export function authFailureMessage(reason: AuthFailureReason): string {
  switch (reason) {
    case AuthFailureReason.InvalidEmail: return '请输入有效的邮箱地址';
    case AuthFailureReason.InvalidCredentials: return '邮箱或密码不正确，请核对后重试';
    case AuthFailureReason.EmailAlreadyRegistered: return '该邮箱已注册，请直接登录';
    case AuthFailureReason.InvalidVerificationCode: return '验证码不正确或尚未获取';
    case AuthFailureReason.VerificationExpired: return '验证码已过期，请重新发送';
    case AuthFailureReason.WeakPassword: return '密码需 8～60 位，至少包含大写字母、小写字母、数字或符号中的两种';
    case AuthFailureReason.RateLimited: return '操作过于频繁或触发安全校验，请稍后再试';
    case AuthFailureReason.AccountRejected: return '该账号当前不可用，请重新验证或更换账号';
    case AuthFailureReason.StorageError: return '本机安全存储不可用，请确认设备已解锁后重试';
    case AuthFailureReason.ServiceUnavailable: return '网络或服务暂时不可用，请稍后重试';
  }
}
