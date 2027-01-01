/** 入栈与页面分发共用的路由名称。 */
export enum AppDestination {
  /** 笔记时间线，应用启动时显示的根页面。 */
  Timeline = 'timeline',
  /** 个人主页，从时间线顶栏的「更多」或笔记头像进入。 */
  Profile = 'profile',
  /** 从已登录账号的身份行进入个人信息。 */
  ProfileInfo = 'profileInfo',
  /** 游客从个人主页进入的邮箱登录和注册表单。 */
  Auth = 'auth',
  /** 时间线和个人主页共用的检索页。 */
  Search = 'search',
  /** 从个人主页进入的标签列表。 */
  TagManagement = 'tagManagement'
}
