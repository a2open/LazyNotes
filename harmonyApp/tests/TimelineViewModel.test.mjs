import assert from 'node:assert/strict';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

const { EMPTY_FEEDBACK } = await import('../entry/src/main/ets/feature/timeline/TimelineDraft');
const { parseSaveStatus, SaveStatus, TimelineError, ViewState } =
  await import('../entry/src/main/ets/core/generated/SharedEnums');
const { kn, TimelineViewModel } = await loadWithNativeStub('../entry/src/main/ets/feature/timeline/TimelineViewModel');
const { AppContainer } = await loadWithNativeStub('../entry/src/main/ets/core/state/AppContainer');

test('保存状态按枚举名转换，拒绝未知值和原型属性', () => {
  for (const status of Object.values(SaveStatus)) {
    assert.equal(parseSaveStatus({ name: status }), status);
  }
  for (const status of ['Faild', 'constructor']) {
    assert.throws(() => parseSaveStatus({ name: status }), { message: `未知的SaveStatus：${status}` });
  }
});

test('预览无需原生库，使用共享行的时间、标签和菜单字段', async () => {
  const { sampleRows, savingRows } = await import('../entry/src/main/ets/feature/timeline/TimelinePreviewFixtures');
  assert.equal(sampleRows[2].timeLabel, null);
  assert.deepEqual(sampleRows[0].tags.map(tag => tag.name), ['户外', '灵感']);
  assert.deepEqual(savingRows.map(row => [parseSaveStatus(row.saveStatus), row.syncFailed, row.canShowMenu]), [
    [SaveStatus.Failed, false, true], [SaveStatus.Saved, true, true], [SaveStatus.Saving, false, false]
  ]);
});

function feedback(text, editing) {
  const counter = text === '超限' ? '1001/1000 字，超出 1 字' : null;
  const tagsOnly = !editing && text.startsWith('#');
  return {
    canSubmit: !!text.trim() && !counter && !tagsOnly,
    showSubmit: editing || !!text.trim(),
    counter,
    warning: !!counter,
    tagsOnly
  };
}

function noteRow(id, body) {
  return { id, body, timeLabel: null, tags: [], saveStatus: { name: SaveStatus.Saved }, canShowMenu: true };
}

function sharedState(fields = {}, rows = [], editingId = null) {
  return {
    viewState: { name: fields.viewState ?? (rows.length ? ViewState.Success : ViewState.Empty) },
    showReadErrorBanner: fields.showReadErrorBanner ?? false,
    loading: fields.loading ?? false,
    writing: fields.writing ?? false,
    canWrite: fields.canWrite ?? true,
    editingId,
    confirmation: fields.confirming ? { id: 'target' } : null,
    error: fields.error ? { name: fields.error } : null,
    readyScrollRequest: fields.scroll ? { id: fields.scroll } : null,
    rows,
    sharesRowsWith(previous) { return previous.sourceRows === rows; },
    sourceRows: rows
  };
}

function createFixture(validate = feedback, autoOpen = true) {
  const calls = [];
  const instances = [];

  class FakeStore {
    constructor(replaceDraft) {
      this.replaceDraft = replaceDraft;
      this.observer = undefined;
      this.rows = [];
      this.editingId = null;
      this.snapshot = sharedState({ viewState: ViewState.Loading, loading: true, canWrite: false }, [], null);
      instances.push(this);
    }

    observe(observer) {
      calls.push('observe');
      this.observer = observer;
      return {
        cancel: () => {
          if (this.observer === observer) {
            this.observer = undefined;
            calls.push('cancel');
          }
        }
      };
    }

    push(next = {}) {
      if (typeof next === 'function') {
        this.observer?.(next());
        return;
      }
      if ('rows' in next) this.rows = next.rows;
      if ('editingId' in next) this.editingId = next.editingId;
      this.observer?.(sharedState(next, this.rows, this.editingId));
    }

    refreshTime() { calls.push(['refreshTime']); }
    submit(text) { calls.push(['submit', text]); }
    requestEdit(id, hasDraft) { calls.push(['requestEdit', id, hasDraft]); }
    cancelEdit() { calls.push(['cancelEdit']); }
    requestDelete(id) { calls.push(['requestDelete', id]); }
    confirm() { calls.push(['confirm']); }
    dismiss() { calls.push(['dismiss']); }
    retrySave(id) { calls.push(['retrySave', id]); }
    retryRead() { calls.push(['retryRead']); }
    acknowledgeScroll(id) { calls.push(['acknowledgeScroll', id]); }
    close() {
      calls.push('close');
      this.observer = undefined;
    }
  }

  const accountStore = {
    receiveIdentity: undefined,
    requestNoteSync: () => calls.push(['requestNoteSync'])
  };

  Object.assign(kn, {
    createTimelineStore: (account, callback) => {
      assert.equal(account, accountStore);
      return new FakeStore(callback);
    },
    observeAccountIdentity(account, receive) {
      assert.equal(account, accountStore);
      assert.equal(account.receiveIdentity, undefined);
      account.receiveIdentity = receive;
      return { cancel() { account.receiveIdentity = undefined; } };
    },
    observeTimeline: (store, observer) => store.observe(observer),
    composerFeedback: validate
  });
  const model = new TimelineViewModel(new AppContainer(accountStore));
  const draft = model.draft;
  if (autoOpen) model.startObserving();
  return {
    model,
    accountStore,
    draft,
    calls,
    instances,
    get focusRequests() { return draft.focusToken; },
    push: next => instances.at(-1).push(next),
    replace: text => instances.at(-1).replaceDraft(text)
  };
}

test('生命周期：构造建会话，隐藏保留会话和草稿，恢复重新订阅，关闭幂等', () => {
  const f = createFixture();
  assert.equal(f.instances.length, 1);
  assert.equal(typeof f.instances[0].replaceDraft, 'function');
  assert.equal(f.model.state, f.instances[0].snapshot);
  assert.equal(f.model.viewState, ViewState.Loading);
  assert.equal(f.model.error, null);

  // 已订阅期间重复 startObserving 不产生多余订阅。
  f.model.startObserving();
  assert.deepEqual(f.calls, ['observe']);

  f.push({ rows: [noteRow('a', '第一条')] });
  f.model.updateDraft('保留草稿');

  // 隐藏仅退订，不关闭会话、不清空草稿。
  f.model.stopObserving();
  f.model.stopObserving();
  assert.equal(f.model.draft.text, '保留草稿');
  assert.deepEqual(f.calls, ['observe', 'cancel']);

  // 重新显示复用原会话并重新订阅，刷新时间由路由层显式触发。
  f.model.startObserving();
  assert.equal(f.instances.length, 1);
  assert.deepEqual(f.calls, ['observe', 'cancel', 'observe']);

  // 关闭时先退订再关闭会话并清空列表状态。
  f.model.close();
  assert.deepEqual(f.calls, ['observe', 'cancel', 'observe', 'cancel', 'close']);
  assert.deepEqual(f.model.rows, []);
});

test('编辑中往返个人主页，保留草稿、编辑目标和列表，不重新聚焦或定位', () => {
  const f = createFixture();
  const rows = [noteRow('a', '原文')];
  f.push({ rows, editingId: 'a' });
  f.replace('原文');
  f.model.updateDraft('尚未提交的修改');
  for (let visit = 0; visit < 3; visit++) {
    f.model.stopObserving();
    f.model.startObserving();
    f.model.startObserving();
    f.push();
    assert.equal(f.model.rows, rows);
    assert.equal(f.model.state.editingId, 'a');
    assert.equal(f.model.draft.text, '尚未提交的修改');
    assert.equal(f.focusRequests, 1);
    assert.equal(f.model.state.readyScrollRequest, null);
  }
  assert.equal(f.instances.length, 1);
  assert.equal(f.calls.filter(call => call === 'observe').length, 4);
  assert.equal(f.calls.filter(call => call === 'cancel').length, 3);
});

test('只在列表变化时读取数组，发布快照无需预读行内容', () => {
  const f = createFixture();
  // 访问行字段会跨语言取值，交给可见气泡按需读取。
  const row = new Proxy(noteRow('a', '原文'), {
    get(_, key) { assert.fail('不应预读行字段 ' + String(key)); }
  });
  const firstRows = [row];
  let reads = 0;
  const initial = {
    editingId: null,
    sharesRowsWith: () => false,
    get rows() { reads++; return firstRows; }
  };
  f.push(() => initial);
  assert.equal(f.model.state, initial);
  assert.equal(f.model.rows, firstRows);
  assert.equal(reads, 1);

  // 仅滚动请求变化且共享列表引用：不读取 rows，复用 rows 数组并更新 state。
  const scrolled = {
    editingId: null,
    readyScrollRequest: { id: 'a' },
    sharesRowsWith: previous => previous === initial,
    get rows() { throw new Error('不应重新读取列表'); }
  };
  f.push(() => scrolled);
  assert.equal(f.model.rows, firstRows);
  assert.equal(f.model.state, scrolled);
  assert.equal(reads, 1);
  assert.equal(f.model.state.readyScrollRequest.id, 'a');

  // 展示字段相同也应交付最新快照，未展示的字段可能已变化。
  const highlighted = {
    editingId: null,
    highlightedId: 'a',
    readyScrollRequest: { id: 'a' },
    sharesRowsWith: previous => previous === scrolled,
    get rows() { throw new Error('不应重新读取列表'); }
  };
  f.push(() => highlighted);
  assert.equal(f.model.state, highlighted);
  assert.equal(f.model.rows, firstRows);

  // 同一 ID 的共享行更新后必须发布新数组，避免复用旧气泡内容。
  const replacement = [noteRow('a', '修改后')];
  f.push({ rows: replacement });
  assert.equal(f.model.rows, replacement);
  assert.equal(f.model.rows[0].body, '修改后');

  // 空数组会清空列表。
  f.push({ rows: [], scroll: null });
  assert.deepEqual(f.model.rows, []);
  assert.equal(f.model.state.readyScrollRequest, null);
  f.model.close();
});

test('采用共享展示状态，重试时保留旧列表和读取错误横幅', () => {
  const f = createFixture();
  assert.equal(f.model.viewState, ViewState.Loading);
  assert.equal(f.model.state.editingId, null);
  // 首帧尚未到达时按新建模式校验，不能把 undefined 当成编辑目标。
  f.model.updateDraft('#标签');
  assert.equal(f.draft.feedback.tagsOnly, true);
  for (const viewState of [ViewState.Failure, ViewState.Loading, ViewState.Empty]) {
    f.push({ viewState });
    assert.equal(f.model.viewState, viewState);
  }
  const rows = [noteRow('a', '旧笔记')];
  f.push({ rows, viewState: ViewState.Success, showReadErrorBanner: true, loading: true,
    error: TimelineError.ReadFailed, canWrite: false });
  assert.equal(f.model.rows, rows);
  assert.equal(f.model.viewState, ViewState.Success);
  assert.equal(f.model.state.showReadErrorBanner, true);
  assert.equal(f.model.state.loading, true);
  f.push({ rows, viewState: ViewState.Success });
  assert.equal(f.model.state.showReadErrorBanner, false);
  assert.equal(f.model.state.loading, false);
  f.push({ viewState: 'Unknown' });
  assert.throws(() => f.model.viewState, /未知的ViewState：Unknown/);
  f.model.close();
});

test('时间线错误按共享名称校验，同名错误保持相同的展示值，恢复后清空', () => {
  const f = createFixture();
  for (const error of Object.values(TimelineError)) {
    f.push({ error });
    const first = f.model.error;
    assert.equal(first, error);
    f.push({ error });
    assert.equal(f.model.error, first);
  }
  f.push({});
  assert.equal(f.model.state.error, null);
  assert.equal(f.model.error, null);
  f.push({ error: 'ReadFaild' });
  assert.throws(() => f.model.error, /未知的TimelineError：ReadFaild/);
  f.model.close();
});

test('逐字输入和回填直接保留共享校验对象，计数允许为空', () => {
  const normal = feedback('正文', false);
  const warning = feedback('超限', false);
  const f = createFixture(text => text === '超限' ? warning : normal);
  f.model.updateDraft('正文');
  assert.equal(f.draft.feedback, normal);
  assert.equal(f.draft.feedback.counter, null);
  f.replace('超限');
  assert.equal(f.draft.feedback, warning);
  assert.equal(f.draft.feedback.counter, '1001/1000 字，超出 1 字');
  f.model.close();
});

test('草稿更新和清空均调用共享校验，不影响列表且不触发聚焦事件', () => {
  const checks = [];
  const f = createFixture((text, editing) => {
    const result = feedback(text, editing);
    checks.push({ text, editing, result });
    return result;
  });
  assert.equal(f.draft.feedback, EMPTY_FEEDBACK);
  assert.equal(checks.length, 0);
  f.push({ rows: [noteRow('a', '旧笔记')] });
  const rows = f.model.rows;

  f.model.updateDraft('新想法');
  assert.equal(f.draft.text, '新想法');
  assert.equal(f.draft.feedback.canSubmit, true);
  assert.equal(f.focusRequests, 0);
  assert.equal(f.model.rows, rows);
  assert.equal(checks.length, 1);

  // 清空后保留共享层返回的对象，不能沿用初始化常量。
  f.model.updateDraft('');
  assert.equal(checks.length, 2);
  assert.equal(checks[1].text, '');
  assert.equal(checks[1].editing, false);
  assert.equal(f.draft.feedback, checks[1].result);
  assert.deepEqual(f.draft.feedback, EMPTY_FEEDBACK);

  // 编辑模式清空输入仍显示禁用的保存按钮。
  f.push({ editingId: 'a' });
  f.model.updateDraft('');
  assert.equal(f.draft.feedback.showSubmit, true);
  assert.equal(f.draft.feedback.canSubmit, false);
  f.model.close();
});

test('编辑回填非空白触发聚焦事件，空串与空白不触发，编辑模式切换刷新井号校验', () => {
  const f = createFixture();
  f.push({ rows: [noteRow('a', '#原文')] });

  // 模拟 Store.loadEditor：先同步 replaceDraft，再发布 editingId。
  f.replace('#原文');
  assert.equal(f.draft.text, '#原文');
  assert.equal(f.focusRequests, 1);
  f.push({ editingId: 'a' });
  assert.equal(f.draft.feedback.tagsOnly, false);
  assert.equal(f.draft.feedback.canSubmit, true);

  // 重选同一条笔记没有新状态时，仍回填原文并再次触发聚焦事件。
  f.model.updateDraft('已改写');
  assert.equal(f.focusRequests, 1);
  f.replace('#原文');
  assert.equal(f.draft.text, '#原文');
  assert.equal(f.focusRequests, 2);

  // 空串或纯空白回填不触发聚焦事件。
  f.replace('  \n');
  assert.equal(f.focusRequests, 2);
  f.replace('');
  assert.equal(f.focusRequests, 2);

  // 退出编辑态后，同样含 # 的草稿切回新建校验规则。
  f.push({ editingId: null });
  assert.deepEqual(f.draft.feedback, EMPTY_FEEDBACK);
  assert.notEqual(f.draft.feedback, EMPTY_FEEDBACK);
  f.model.updateDraft('#原文');
  assert.equal(f.draft.feedback.tagsOnly, true);
  assert.equal(f.draft.feedback.canSubmit, false);
  f.model.close();
});

test('隐藏期间异步编辑保存成功立即清空草稿，恢复订阅后按新建模式重新校验', () => {
  const f = createFixture();
  f.push({ rows: [noteRow('a', '原文')], editingId: 'a' });
  f.replace('原文');
  assert.equal(f.focusRequests, 1);
  f.model.updateDraft('修改后');

  f.model.stopObserving();
  // 隐藏期间即便收到非空回填或后台保存完成清空草稿，都不触发聚焦事件。
  f.replace('后台回填');
  assert.equal(f.focusRequests, 1);
  f.replace('');
  assert.equal(f.draft.text, '');
  assert.equal(f.focusRequests, 1);

  // 返回前台收到退出编辑的新状态，反馈同步为新建空草稿。
  f.model.startObserving();
  f.push({ rows: [noteRow('a', '修改后')], editingId: null });
  assert.equal(f.draft.text, '');
  assert.deepEqual(f.draft.feedback, EMPTY_FEEDBACK);
  assert.notEqual(f.draft.feedback, EMPTY_FEEDBACK);
  f.model.close();
});

test('动作直接透传给会话（对齐 iOS），关闭时先退订再释放', () => {
  const f = createFixture(feedback, false);

  f.model.startObserving();
  f.model.updateDraft('   ');
  f.model.requestEdit('a');
  f.model.submitNote();
  f.model.cancelEdit();
  f.model.deleteNote('a');
  f.model.confirmDiscardDraft();
  f.model.dismissDiscardConfirmation();
  f.model.retrySave('b');
  f.model.retrySync();
  f.model.retryRead();
  f.model.acknowledgeScroll('c');
  f.model.refreshTime();
  f.model.close();

  assert.deepEqual(f.calls, [
    'observe',
    ['requestEdit', 'a', true],
    ['submit', '   '],
    ['cancelEdit'],
    ['requestDelete', 'a'],
    ['confirm'],
    ['dismiss'],
    ['retrySave', 'b'],
    ['requestNoteSync'],
    ['retryRead'],
    ['acknowledgeScroll', 'c'],
    ['refreshTime'],
    'cancel',
    'close'
  ]);
});

test('资料独立刷新，保留笔记数组与未发送草稿，隐藏和关闭时取消账号订阅', () => {
  const f = createFixture();
  f.push({ rows: [{ id: 'a' }] });
  const rows = f.model.rows;
  f.model.updateDraft('保留草稿');
  f.accountStore.receiveIdentity({ timelineTitle: '小满', avatarPath: '/avatar.jpg' });
  assert.equal(f.model.identity.timelineTitle, '小满');
  assert.equal(f.model.identity.avatarPath, '/avatar.jpg');
  assert.equal(f.model.rows, rows);
  f.model.stopObserving();
  assert.equal(f.accountStore.receiveIdentity, undefined);
  f.model.startObserving();
  f.accountStore.receiveIdentity({ timelineTitle: '懒人笔记', avatarPath: null });
  assert.equal(f.model.identity.timelineTitle, '懒人笔记');
  assert.equal(f.model.draft.text, '保留草稿');
  f.model.close();
  assert.equal(f.accountStore.receiveIdentity, undefined);
  assert.equal(f.model.identity, null);
});
