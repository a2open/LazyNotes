import { BusinessError } from '@kit.BasicServicesKit';
import { connection } from '@kit.NetworkKit';
import { hilog } from '@kit.PerformanceAnalysisKit';

/**
 * 监听系统默认网络连通性：离线或未校验网络恢复为可访问互联网时回调唤醒账号同步。
 * 与 Android AccountSyncEffect / iOS NetworkSyncMonitor 对齐，仅在配置云端环境时注册。
 */
export class NetworkSyncObserver {
  private netConnection?: connection.NetConnection;
  private wasUnavailable: boolean = false;

  /** 开始监听默认网络变化；重复调用保持幂等，离线冷启动后首次联网也能触发恢复回调。 */
  start(onRecover: () => void): void {
    if (this.netConnection) {
      return;
    }
    try {
      this.wasUnavailable = !this.isDefaultNetworkValidated();
      const conn = connection.createNetConnection();
      this.netConnection = conn;
      conn.on('netLost', (): void => {
        if (this.netConnection !== conn) {
          return;
        }
        this.wasUnavailable = true;
      });
      conn.on('netUnavailable', (): void => {
        if (this.netConnection !== conn) {
          return;
        }
        this.wasUnavailable = true;
      });
      conn.on('netAvailable', (handle: connection.NetHandle): void => {
        if (this.netConnection !== conn) {
          return;
        }
        if (this.wasUnavailable && this.isHandleValidated(handle)) {
          this.wasUnavailable = false;
          onRecover();
        }
      });
      conn.on('netCapabilitiesChange', (info: connection.NetCapabilityInfo): void => {
        if (this.netConnection !== conn) {
          return;
        }
        const validated = this.hasValidatedInternet(info.netCap?.networkCap);
        if (!validated) {
          this.wasUnavailable = true;
        } else if (this.wasUnavailable) {
          this.wasUnavailable = false;
          onRecover();
        }
      });
      conn.register((error: BusinessError): void => {
        if (error) {
          hilog.warn(0, 'LazyNotes', '注册网络恢复监听失败');
        }
      });
    } catch {
      this.netConnection = undefined;
      hilog.warn(0, 'LazyNotes', '无法初始化网络恢复监听');
    }
  }

  /** Ability 销毁时释放网络监听，忽略后续迟到事件，可重复调用。 */
  stop(): void {
    const conn = this.netConnection;
    if (!conn) {
      return;
    }
    this.netConnection = undefined;
    this.wasUnavailable = false;
    try {
      conn.unregister((): void => {});
    } catch {
      hilog.warn(0, 'LazyNotes', '无法取消网络恢复监听');
    }
  }

  private isDefaultNetworkValidated(): boolean {
    try {
      const handle = connection.getDefaultNetSync();
      if (!handle || handle.netId < 100) {
        return false;
      }
      return this.isHandleValidated(handle);
    } catch {
      return false;
    }
  }

  private isHandleValidated(handle: connection.NetHandle): boolean {
    try {
      const capabilities = connection.getNetCapabilitiesSync(handle);
      return this.hasValidatedInternet(capabilities?.networkCap);
    } catch {
      return false;
    }
  }

  private hasValidatedInternet(caps?: Array<connection.NetCap>): boolean {
    if (!caps || caps.length === 0) {
      return false;
    }
    return caps.includes(connection.NetCap.NET_CAPABILITY_INTERNET) &&
      caps.includes(connection.NetCap.NET_CAPABILITY_VALIDATED);
  }
}
