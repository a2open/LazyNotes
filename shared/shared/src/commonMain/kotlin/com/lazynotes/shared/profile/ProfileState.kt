package com.lazynotes.shared.profile

import com.lazynotes.shared.tags.graphemeCount
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField

/** 游客、跳过或清空自定义昵称时，首页顶栏显示的默认标题。 */
const val DEFAULT_TIMELINE_TITLE = "懒人笔记"

/** 游客、跳过或清空自定义昵称时，个人主页显示的默认称呼。 */
const val DEFAULT_PROFILE_NAME = "懒人"

/** 自定义昵称最大长度（按 Unicode 17 扩展字素簇计）。 */
const val NICKNAME_LIMIT = 24

/** 个人主页展示的同步状态摘要；使用枚举确保三端穷尽匹配。 */
@KNExportClass(exportAll = true)
enum class ProfileSyncStatus {
    /** 本地游客态或已登录且无待同步失败项。 */
    Idle,

    /** 正在同步中。 */
    Syncing,

    /** 当前离线，等待恢复网络。 */
    Offline,

    /** 存在云端同步失败项，可从个人主页手动重试。 */
    Failed,

    /** 本地内容保留，用户修正后自动上传新版。 */
    ContentRejected,

    /** 操作标识冲突，手动同步不会重发该版本。 */
    Conflict,

    /** 会话已被服务端拒绝，需要重新登录。 */
    ReauthenticationRequired,
}

/** 个人主页业务错误类型，由三端映射为可读提示文案。 */
@KNExportClass(exportAll = true)
enum class ProfileError {
    StatsReadFailed,
    NicknameTooLong,
    NicknameSaveFailed,
    AvatarUploadFailed,
    SyncUnavailable,
}

/** 个人资料输入与展示名称规则，确保首页标题与个人主页名称在三端完全一致。 */
object ProfileInputRules {
    /**
     * 规范化昵称输入：去除首尾空白；空串或纯空白返回 null，表示清空并恢复默认标题与称呼。
     * 用户主动输入「懒人」会保留为 `"懒人"`，使首页与个人主页均显示「懒人」。
     */
    fun normalizeNickname(input: String?): String? = input?.trim()?.ifEmpty { null }

    /** 按扩展字素簇统计规范化后的昵称长度；空白视为清空，长度为 0。 */
    fun nicknameLength(input: String): Int = normalizeNickname(input)?.let(::graphemeCount) ?: 0

    /** 校验昵称是否在长度上限内；留空合法（表示清空恢复默认）。 */
    fun isNicknameValid(input: String): Boolean = nicknameLength(input) <= NICKNAME_LIMIT

    /** 根据登录状态与自定义昵称计算首页顶栏标题。 */
    fun timelineTitle(signedIn: Boolean, customNickname: String?): String =
        if (signedIn) customNickname ?: DEFAULT_TIMELINE_TITLE else DEFAULT_TIMELINE_TITLE

    /** 根据登录状态与自定义昵称计算个人主页主名称。 */
    fun profileDisplayName(signedIn: Boolean, customNickname: String?): String =
        if (signedIn) customNickname ?: DEFAULT_PROFILE_NAME else DEFAULT_PROFILE_NAME
}

/**
 * 已保存的身份资料，编辑草稿不影响顶卡展示。
 * @property signedIn 是否处于已登录账号态；false 表示游客。
 * @property email 已登录账号的邮箱，游客态为 null。
 * @property customNickname 已保存的自定义昵称，跳过、清空或游客态为 null。
 * @property avatarPath 当前生效的头像来源（远端 HTTPS 签名链接或本地临时文件路径）；头像替换失败时保持旧值不变。
 */
@KNExportClass
@ConsistentCopyVisibility
data class ProfileIdentity internal constructor(
    @KNExportField
    val signedIn: Boolean = false,
    @KNExportField
    val email: String? = null,
    val customNickname: String? = null,
    @KNExportField
    val avatarPath: String? = null,
) {
    /** 首页顶栏标题，与个人主页主名称保持同一规则源。 */
    @KNExportField
    val timelineTitle: String get() = ProfileInputRules.timelineTitle(signedIn, customNickname)

    /** 个人主页主名称：缺省时为「懒人」，保存自定义昵称后立即更新。 */
    @KNExportField
    val displayName: String get() = ProfileInputRules.profileDisplayName(signedIn, customNickname)

    /** 个人主页副标题：已登录显示邮箱，游客显示本地说明。 */
    @KNExportField
    val subtitle: String get() = if (signedIn) email.orEmpty() else "游客 · 仅在本机记录"

    /** 昵称设置行右侧展示文案。 */
    @KNExportField
    val nicknameSummary: String get() = customNickname ?: "未设置"
}

/**
 * 当前空间统计，读取失败时保留上次的数量。
 * @property noteCount 当前空间已保存笔记数。
 * @property tagCount 当前空间仍有关联的标签数。
 * @property loading 统计数据是否正在加载或重试。
 * @property readFailed 统计读取失败且可重试，与 [loading] 互斥。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class ProfileStats internal constructor(
    val noteCount: Int = 0,
    val tagCount: Int = 0,
    val loading: Boolean = true,
    val readFailed: Boolean = false,
)

/**
 * 个人主页不可变状态快照，仅由 [ProfileStore] 或 [ProfilePreviewFixtures] 构建。
 * @property identity 会话提供的个人资料，默认展示游客身份。
 * @property stats 当前空间统计，默认处于加载中。
 * @property syncStatus 当前账号同步状态。
 * @property nicknameDraft 非空表示昵称编辑弹层已打开并持有当前草稿。
 * @property savingNickname 是否正在提交昵称修改。
 * @property uploadingAvatar 是否正在上传并替换头像。
 * @property signOutDialog 非空表示正在展示退出登录二次确认弹窗。
 * @property deleteAccountDialog 非空表示正在展示注销账号二次确认与邮箱复核弹层。
 * @property deletionPostponed 已收起不可撤销的清理提示，保留继续处理入口。
 * @property error 最近一次可提示或可恢复的业务错误。
 */
@KNExportClass
@ConsistentCopyVisibility
data class ProfileState internal constructor(
    @KNExportField
    val identity: ProfileIdentity = ProfileIdentity(),
    @KNExportField
    val stats: ProfileStats = ProfileStats(),
    @KNExportField
    val syncStatus: ProfileSyncStatus = ProfileSyncStatus.Idle,
    @KNExportField
    val nicknameDraft: String? = null,
    @KNExportField
    val savingNickname: Boolean = false,
    @KNExportField
    val uploadingAvatar: Boolean = false,
    @KNExportField
    val signOutDialog: SignOutDialogState? = null,
    @KNExportField
    val deleteAccountDialog: DeleteAccountDialogState? = null,
    @KNExportField
    val deletionPostponed: Boolean = false,
    @KNExportField
    val error: ProfileError? = null,
    internal val accountActive: Boolean = identity.signedIn,
) {
    /** 当前是否允许发起头像更换或打开昵称编辑；仅服务端核验通过的活跃会话可编辑资料。 */
    @KNExportField
    val canEditProfile: Boolean
        get() = accountActive && !savingNickname && !uploadingAvatar &&
            signOutDialog == null && deleteAccountDialog == null

    /** 昵称编辑弹层当前是否允许点击保存。 */
    @KNExportField
    val canSaveNickname: Boolean
        get() = accountActive && nicknameDraft != null && !savingNickname && ProfileInputRules.isNicknameValid(
            nicknameDraft
        )
}
