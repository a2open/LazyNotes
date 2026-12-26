import assert from 'node:assert/strict';
import { mkdirSync, mkdtempDisposableSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { syncOhosDebug } from '../hvigor/syncOhosDebug.ts';

const windows = process.platform === 'win32';

// 用真正的子进程检查工作目录、带空格的路径和退出码，不下载 Gradle 或调用开发机上的共享工程。
function fixture(t) {
  const root = mkdtempDisposableSync(join(tmpdir(), 'LazyNotes sync '));
  t.after(() => root.remove());
  const app = join(root.path, 'harmonyApp');
  const shared = join(root.path, 'shared');
  const sdk = join(root.path, 'DevEco Studio', 'sdk');
  for (const dir of [app, shared, sdk]) mkdirSync(dir, { recursive: true });
  const wrapper = join(shared, windows ? 'gradlew.bat' : 'gradlew');
  return { app, shared, sdk, wrapper };
}

test('从 shared 调用 Wrapper，只在子进程中设置鸿蒙参数、SDK 和备用 JBR', async t => {
  const { app, shared, sdk, wrapper } = fixture(t);
  const jbr = join(sdk, '..', 'jbr');
  mkdirSync(join(jbr, 'bin'), { recursive: true });
  writeFileSync(join(jbr, 'bin', windows ? 'java.exe' : 'java'), '');
  const previous = process.env.JAVA_HOME;
  t.after(() => {
    if (previous === undefined) delete process.env.JAVA_HOME;
    else process.env.JAVA_HOME = previous;
  });
  const originalSdk = process.env.DEVECO_SDK_HOME;
  process.env.JAVA_HOME = join(app, 'missing');
  writeFileSync(wrapper, windows ? '@node probe.cjs %*\r\n' : '#!/bin/sh\nexec node probe.cjs "$@"\n', { mode: 0o755 });
  writeFileSync(join(shared, 'probe.cjs'), `
    const { JAVA_HOME, DEVECO_SDK_HOME } = process.env;
    require('node:fs').writeFileSync('result.json', JSON.stringify([JAVA_HOME, DEVECO_SDK_HOME, ...process.argv.slice(2)]));
  `);

  await syncOhosDebug(app, sdk);
  const result = JSON.parse(readFileSync(join(shared, 'result.json'), 'utf8'));
  assert.deepEqual(result.slice(0, 4), [jbr, sdk, '-Pohos=true', ':shared:syncOhosDebug']);
  assert.equal(process.env.JAVA_HOME, join(app, 'missing'));
  assert.equal(process.env.DEVECO_SDK_HOME, originalSdk);
});

test('Wrapper 缺失或 Gradle 失败时中止打包，不沿用旧库', async t => {
  const { app, sdk, wrapper } = fixture(t);
  await assert.rejects(syncOhosDebug(app, sdk), /Gradle Wrapper/);
  writeFileSync(wrapper, windows ? '@exit /b 7\r\n' : '#!/bin/sh\nexit 7\n', { mode: 0o755 });
  await assert.rejects(syncOhosDebug(app, sdk), /7.*:shared:syncOhosDebug/);
});
