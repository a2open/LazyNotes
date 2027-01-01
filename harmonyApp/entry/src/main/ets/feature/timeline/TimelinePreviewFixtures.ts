import type { NoteRow, NoteTag } from '../../../cpp/types/libkn/ffi_export';
import { SaveStatus } from '../../core/generated/SharedEnums';

/** 按共享声明构造虚构行，预览不加载原生库。 */
function previewRow(id: string, body: string, timeLabel: string | null, tags: string[] = [],
  status: SaveStatus = SaveStatus.Saved, syncFailed: boolean = false): NoteRow {
  const ordinal = Object.values(SaveStatus).indexOf(status);
  return {
    id,
    body,
    createdAtMs: BigInt(0),
    timeLabel,
    tags: tags.map((name: string): NoteTag => ({ id: name, name })),
    saveStatus: {
      name: status,
      ordinal,
      compareTo: other => ordinal - other.ordinal
    },
    syncFailed,
    canShowMenu: status === SaveStatus.Saved || status === SaveStatus.Failed,
    canEditTags: status === SaveStatus.Saved
  };
}

/** 与共享层 TimelinePreviewFixtures 保持一致。 */
export const sampleRows: NoteRow[] = [
  previewRow('preview-1', '周末骑车去湖边\n记得带相机', '昨天 23:55', ['户外', '灵感']),
  previewRow('preview-2', '早上买了手冲咖啡豆，味道不错。', '09:10', ['咖啡日常与手冲记录超长标签名称示例']),
  previewRow('preview-3', '下午整理一下 v0.2 原生整理与检索的细节。', null)
];

/** 对照本地保存失败、云端同步失败及写入中三种状态。 */
export const savingRows: NoteRow[] = [
  previewRow('failed', '周末骑车去湖边，记得带相机。', '09:10', ['户外'], SaveStatus.Failed),
  previewRow('cloud', '已保存在本机，等待重试', null, [], SaveStatus.Saved, true),
  previewRow('saving', '买咖啡豆', null, [], SaveStatus.Saving)
];
