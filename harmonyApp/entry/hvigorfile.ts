import type { HvigorPlugin } from '@ohos/hvigor';
import { hapTasks, OhosPluginId, type OhosAppContext } from '@ohos/hvigor-ohos-plugin';
import { generateSharedEnums } from '../hvigor/generateSharedEnums';
import { syncOhosDebug } from '../hvigor/syncOhosDebug';

const sharedLibrary: HvigorPlugin = {
  pluginId: 'com.lazynotes.shared',
  apply(node) {
    // 两个消费者可以并行执行，共用一个前置任务。增量判定交给 Gradle，避免漏掉工程外的 Kotlin 变更。
    node.registerTask({
      name: 'syncOhosDebug',
      postDependencies: ['default@CompileArkTS', 'default@ProcessLibs'],
      async run() {
        const app: OhosAppContext = node.getParentNode()?.getContext(OhosPluginId.OHOS_APP_PLUGIN);
        if (app.getBuildMode() !== 'debug') {
          throw new Error('共享库目前只支持鸿蒙 Debug 构建');
        }
        await syncOhosDebug(app.getProjectPath(), app.getSdkDetails().getSdkDir());
        generateSharedEnums(app.getProjectPath());
      }
    });
  }
};

export default { system: hapTasks, plugins: [sharedLibrary] };
