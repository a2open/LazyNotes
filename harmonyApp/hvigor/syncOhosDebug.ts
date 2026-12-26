import { spawn } from 'node:child_process';
import { once } from 'node:events';
import { existsSync } from 'node:fs';
import { join, resolve } from 'node:path';

const windows = process.platform === 'win32';

// DevEco 启动时可能继承了旧的 JAVA_HOME。仅在子进程中回退到 SDK 旁的 JBR。
function gradleEnvironment(sdkDir: string): NodeJS.ProcessEnv {
  const env: NodeJS.ProcessEnv = { ...process.env, DEVECO_SDK_HOME: sdkDir };
  const java = windows ? 'java.exe' : 'java';
  const jbr = resolve(sdkDir, '../jbr');
  if ((!env.JAVA_HOME || !existsSync(join(env.JAVA_HOME, 'bin', java))) && existsSync(join(jbr, 'bin', java))) {
    env.JAVA_HOME = jbr;
  }
  return env;
}

/** 在相邻的共享工程中执行 Wrapper。只有同步成功后，Hvigor 才能使用声明和动态库。 */
export async function syncOhosDebug(appDir: string, sdkDir: string): Promise<void> {
  const cwd = resolve(appDir, '../shared');
  const wrapper = windows ? '.\\gradlew.bat' : './gradlew';
  if (!existsSync(resolve(cwd, wrapper))) {
    throw new Error('找不到 Gradle Wrapper，请确认 shared/ 和 harmonyApp/ 位于同一目录下');
  }

  const args = ['-Pohos=true', ':shared:syncOhosDebug', '--console=plain'];
  // Windows 通过 cmd 启动批处理。路径只通过 cwd 和环境变量传递，兼容带空格的安装目录。
  const [command, ...prefix] = windows ? ['cmd.exe', '/d', '/c', wrapper] : [wrapper];
  const gradle = spawn(command, [...prefix, ...args], {
    cwd,
    env: gradleEnvironment(sdkDir),
    stdio: 'inherit',
    windowsHide: true
  });
  const [code, signal] = await once(gradle, 'close');
  if (code !== 0) {
    throw new Error(`共享库同步失败（${signal ?? code}），请检查 :shared:syncOhosDebug 的 Gradle 输出`);
  }
}
