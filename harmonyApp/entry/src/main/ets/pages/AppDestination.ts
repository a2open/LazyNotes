/** 入栈与页面分发共用的路由名称。 */
export enum AppDestination {
  /** 笔记时间线，应用启动时显示的根页面。 */
  Timeline = 'timeline',
  /** 个人主页，从时间线顶栏的「更多」或笔记头像进入。 */
  Profile = 'profile',
  /** 时间线和个人主页共用的检索页。 */
  Search = 'search',
  /** 从个人主页进入的游客标签列表。 */
  TagManagement = 'tagManagement'
}
