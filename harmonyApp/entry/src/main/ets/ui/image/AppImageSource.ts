/** 下载地址保留完整签名。只有可按路径唯一识别的资源才设置稳定缓存键。 */
export interface AppImageSource {
  /** ImageKnifePro 支持的网络或本地文件地址。 */
  loadSrc: string;

  /** 由原生缓存键生成器识别。普通文件和带业务查询参数的 URL 沿用原地址。 */
  signature?: string;
}

/** 空地址和不支持的协议直接展示占位图，避免把无效路径交给下载器。 */
export function resolveImageSource(path: string = ''): AppImageSource | undefined {
  path = path.trim();
  if (!path) {
    return undefined;
  }
  // ImageKnifePro 1.0.19 不识别单斜杠 file:/，统一转为沙箱文件 URI。
  if (path.startsWith('/')) {
    return { loadSrc: 'file://' + path };
  }
  if (/^file:\/[^/]/.test(path)) {
    return { loadSrc: 'file://' + path.slice(5) };
  }
  if (path.startsWith('file://') && path.length > 'file://'.length) {
    return { loadSrc: path };
  }
  if (!/^https?:\/\/[^/?#\s]+([/?#]|$)/i.test(path)) {
    return undefined;
  }

  // 云函数每次换头像都会生成新文件名。保留域名、账号和文件名，临时签名轮换不影响命中。
  path = path.replace(/^https?:/i, (scheme: string): string => scheme.toLowerCase());
  const location = path.split(/[?#]/, 1)[0];
  if (/^https?:\/\/[^/]+\/avatars\/[^/]+\/[^/]+$/.test(location)) {
    return { loadSrc: path, signature: 'lazynotes:' + location };
  }
  return { loadSrc: path };
}
