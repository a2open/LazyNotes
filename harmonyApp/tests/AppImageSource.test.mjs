import assert from 'node:assert/strict';
import { test } from 'node:test';
import { resolveImageSource } from '../entry/src/main/ets/core/image/AppImageSource.ts';

test('空来源和不支持的协议不发起图片请求', () => {
  for (const path of [undefined, '', '  ', 'not-a-path', 'file://', 'https://', 'http:///file', 'ftp://host/file']) {
    assert.equal(resolveImageSource(path), undefined);
  }
});

test('沙箱绝对路径与 file URI 共用加载地址，保留相册 URI 的授权信息', () => {
  const path = '/data/storage/el2/base/头像 1.png';
  for (const pathOrUri of [path, 'file:' + path, 'file://' + path]) {
    assert.deepEqual(resolveImageSource(pathOrUri), { loadSrc: 'file://' + path });
  }
  const uri = 'file://media/Photo/123.jpg?token=sample';
  assert.deepEqual(resolveImageSource(uri), { loadSrc: uri });
});

test('同一头像刷新签名后复用缓存，下载仍使用完整的新地址', () => {
  const base = 'https://bucket.example/avatars/alice/a.png';
  const next = base + '?sign=second#preview';
  const first = resolveImageSource('  ' + base + '?sign=first  ');
  const refreshed = resolveImageSource(next);
  assert.equal(refreshed.loadSrc, next);
  assert.equal(first.signature, 'lazynotes:' + base);
  assert.equal(refreshed.signature, first.signature);
});

test('换账号、替换头像或切换存储桶时不得复用旧头像', () => {
  const paths = [
    'https://bucket.example/avatars/alice/a.png',
    'https://bucket.example/avatars/bob/a.png',
    'https://bucket.example/avatars/alice/b.png',
    'https://other.example/avatars/alice/a.png'
  ];
  const keys = paths.map(path => resolveImageSource(path + '?sign=sample').signature);
  assert.equal(new Set(keys).size, paths.length);
});

test('普通远程图片的查询参数可以决定实际内容，保留完整地址作为缓存依据', () => {
  const url = 'https://images.example/thumbnail?id=one&width=120';
  assert.deepEqual(resolveImageSource(url), { loadSrc: url });
  assert.deepEqual(resolveImageSource('HTTP://example.org/a.png'), { loadSrc: 'http://example.org/a.png' });
});
