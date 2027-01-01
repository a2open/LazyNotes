import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import './arktsLoader.mjs';

const NetCap = {
  NET_CAPABILITY_INTERNET: 12,
  NET_CAPABILITY_VALIDATED: 16,
  NET_CAPABILITY_PORTAL: 17
};

function createConnectionStub(initialValidated) {
  let defaultNet = initialValidated ? { netId: 101 } : { netId: 0 };
  let capabilitiesById = new Map(
    initialValidated ? [[101, { networkCap: [NetCap.NET_CAPABILITY_INTERNET, NetCap.NET_CAPABILITY_VALIDATED] }]] : []
  );
  const created = [];

  const api = {
    NetCap,
    getDefaultNetSync() {
      return defaultNet;
    },
    getNetCapabilitiesSync(handle) {
      return capabilitiesById.get(handle.netId) ?? { networkCap: [] };
    },
    createNetConnection() {
      const listeners = new Map();
      const instance = {
        registered: 0,
        unregistered: 0,
        on(event, callback) {
          listeners.set(event, callback);
        },
        register(callback) {
          this.registered++;
          callback(undefined);
        },
        unregister(callback) {
          this.unregistered++;
          callback(undefined);
        },
        emit(event, payload) {
          listeners.get(event)?.(payload);
        }
      };
      created.push(instance);
      return instance;
    },
    setHandleCaps(netId, networkCap) {
      defaultNet = { netId };
      capabilitiesById.set(netId, { networkCap });
    },
    created
  };
  return api;
}

const proxyState = { current: null };
globalThis.__NetSyncTestProxy = new Proxy({}, {
  get(_target, prop) {
    return proxyState.current[prop];
  }
});

async function loadObserverClass() {
  const networkKit = 'data:text/javascript,export const connection = globalThis.__NetSyncTestProxy;';
  const basicKit = 'data:text/javascript,export const BusinessError = null;';
  const perfKit = 'data:text/javascript,export const hilog = { warn() {}, error() {} };';
  const hook = registerHooks({
    resolve(specifier, context, nextResolve) {
      if (specifier === '@kit.NetworkKit') return { url: networkKit, shortCircuit: true };
      if (specifier === '@kit.BasicServicesKit') return { url: basicKit, shortCircuit: true };
      if (specifier === '@kit.PerformanceAnalysisKit') return { url: perfKit, shortCircuit: true };
      return nextResolve(specifier, context);
    }
  });
  try {
    const mod = await import('../entry/src/main/ets/core/network/NetworkSyncObserver.ets');
    return mod.NetworkSyncObserver;
  } finally {
    hook.deregister();
  }
}

const NetworkSyncObserver = await loadObserverClass();

test('在线冷启动时不误触发，断网后恢复已校验网络时只触发一次，未认证网络不触发', () => {
  const stub = createConnectionStub(true);
  proxyState.current = stub;
  const observer = new NetworkSyncObserver();
  let recovers = 0;

  observer.start(() => { recovers++; });
  observer.start(() => { recovers++; });
  assert.equal(stub.created.length, 1);
  const [conn] = stub.created;
  assert.equal(conn.registered, 1);

  // 已在线时收到 netAvailable 或重复 validated 不应误触发。
  conn.emit('netAvailable', { netId: 101 });
  conn.emit('netCapabilitiesChange', {
    netCap: { networkCap: [NetCap.NET_CAPABILITY_INTERNET, NetCap.NET_CAPABILITY_VALIDATED] }
  });
  assert.equal(recovers, 0);

  // 断网后收到未认证 Portal 网络不触发，认证通过（含 INTERNET + VALIDATED）后触发一次。
  conn.emit('netLost', { netId: 101 });
  conn.emit('netCapabilitiesChange', {
    netCap: { networkCap: [NetCap.NET_CAPABILITY_INTERNET, NetCap.NET_CAPABILITY_PORTAL] }
  });
  assert.equal(recovers, 0);

  conn.emit('netCapabilitiesChange', {
    netCap: { networkCap: [NetCap.NET_CAPABILITY_INTERNET, NetCap.NET_CAPABILITY_VALIDATED] }
  });
  assert.equal(recovers, 1);

  // 连续能力更新不重复触发。
  conn.emit('netCapabilitiesChange', {
    netCap: { networkCap: [NetCap.NET_CAPABILITY_INTERNET, NetCap.NET_CAPABILITY_VALIDATED] }
  });
  assert.equal(recovers, 1);

  observer.stop();
  observer.stop();
  assert.equal(conn.unregistered, 1);
  // 停止后迟到的断网与恢复回调均被忽略。
  conn.emit('netLost', { netId: 101 });
  conn.emit('netAvailable', { netId: 101 });
  assert.equal(recovers, 1);
});

test('离线冷启动后首次连上已校验网络立即唤醒同步', () => {
  const stub = createConnectionStub(false);
  proxyState.current = stub;
  const observer = new NetworkSyncObserver();
  let recovers = 0;

  observer.start(() => { recovers++; });
  const [conn] = stub.created;
  stub.setHandleCaps(102, [NetCap.NET_CAPABILITY_INTERNET, NetCap.NET_CAPABILITY_VALIDATED]);
  conn.emit('netAvailable', { netId: 102 });
  assert.equal(recovers, 1);

  observer.stop();
});
