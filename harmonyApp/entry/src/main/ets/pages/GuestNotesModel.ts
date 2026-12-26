/** Kotlin 快照只传验收需要的稳定 ID 和解析后的正文。 */
export interface GuestNote {
  id: string;
  body: string;
}

/** 原生接口由 AKInterop 生成。空 ID 表示输入未通过校验，读写异常会拒绝 Promise。 */
export interface GuestBridge {
  previewTitle(): string;
  saveGuestNote(filesDir: string, input: string): Promise<string>;
  readGuestNotes(filesDir: string): Promise<string>;
}

/** 每次进入页面建立一个会话。页面退出后，已提交的事务可以完成，但结果不再发布。 */
export class GuestNotesModel {
  title: string = '';
  draft: string = '';
  notes: GuestNote[] = [];
  message: string = '';
  busy: boolean = false;
  // 成功读到快照才能区分空库和打开失败，读失败后只允许重读。
  ready: boolean = false;

  private closed: boolean = false;
  private bridge: GuestBridge;
  private filesDir: string;

  constructor(bridge: GuestBridge, filesDir: string) {
    this.bridge = bridge;
    this.filesDir = filesDir;
  }

  /** 退出当前页面时使未完成的回调失效。 */
  close(): void {
    this.closed = true;
  }

  /** 显式重试只读取，不重复上次的写入。 */
  async reload(): Promise<void> {
    if (this.closed || this.busy) {
      return;
    }
    this.busy = true;
    await this.refresh(false);
    if (!this.closed) {
      this.busy = false;
    }
  }

  /** 写入结果和后续读取分别处理，避免保存成功后因刷新失败再次插入。 */
  async save(): Promise<void> {
    if (this.closed || this.busy || !this.ready) {
      return;
    }
    const input = this.draft;
    this.busy = true;
    this.message = '';
    try {
      const id = await this.bridge.saveGuestNote(this.filesDir, input);
      if (this.closed) {
        return;
      }
      if (id.length === 0) {
        this.message = '请填写正文，最多 1000 字和 9 个有效标签';
        return;
      }
      if (this.draft === input) {
        this.draft = '';
      }
      await this.refresh(true);
    } catch {
      if (!this.closed) {
        this.message = '保存失败，输入已保留，请重试';
      }
    } finally {
      if (!this.closed) {
        this.busy = false;
      }
    }
  }

  private async refresh(saved: boolean): Promise<void> {
    this.message = '';
    try {
      if (!this.title) {
        this.title = this.bridge.previewTitle();
      }
      const json = await this.bridge.readGuestNotes(this.filesDir);
      if (this.closed) {
        return;
      }
      const rows = JSON.parse(json) as GuestNote[];
      if (!Array.isArray(rows) || rows.some(row =>
        !row || typeof row.id !== 'string' || !row.id || typeof row.body !== 'string')) {
        throw new Error('无效的时间线快照');
      }
      this.notes = rows;
      this.ready = true;
    } catch {
      if (!this.closed) {
        this.ready = false;
        this.message = saved ? '已保存，列表刷新失败，请重新读取' : '读取失败，请重新读取';
      }
    }
  }
}
