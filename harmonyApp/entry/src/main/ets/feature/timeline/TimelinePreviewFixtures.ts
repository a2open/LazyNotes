import type { NoteRow } from './TimelineModels';

/** 与共享层 TimelinePreviewFixtures 保持一致，预览不依赖 libkn。 */
export const sampleRows: NoteRow[] = [
  {
    id: 'preview-1',
    body: '周末骑车去湖边\n记得带相机',
    time: '昨天 23:55',
    tags: ['户外', '灵感'],
    status: 'Saved'
  },
  {
    id: 'preview-2',
    body: '早上买了手冲咖啡豆，味道不错。',
    time: '09:10',
    tags: ['咖啡日常与手冲记录超长标签名称示例'],
    status: 'Saved'
  },
  {
    id: 'preview-3',
    body: '下午整理一下 v0.2 原生整理与检索的细节。',
    time: '',
    tags: [],
    status: 'Saved'
  }
];

/** 对照本地失败、保存成功及写入中三种状态。 */
export const savingRows: NoteRow[] = [
  {
    id: 'failed',
    body: '周末骑车去湖边，记得带相机。',
    time: '09:10',
    tags: ['户外'],
    status: 'Failed'
  },
  // 共享样例的第二条已写入本机，阶段 04 再接入云端失败标记。
  {
    id: 'cloud',
    body: '已保存在本机，等待重试',
    time: '',
    tags: [],
    status: 'Saved'
  },
  {
    id: 'saving',
    body: '买咖啡豆',
    time: '',
    tags: [],
    status: 'Saving'
  }
];
