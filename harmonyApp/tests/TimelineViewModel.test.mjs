import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';

// 生产代码遵循 ArkTS 无后缀导入，测试运行在 Node ESM 下时自动补全 .ts 后缀。
registerHooks({
  resolve(specifier, context, nextResolve) {
    try {
      return nextResolve(specifier, context);
    } catch (error) {
      if ((specifier.startsWith('./') || specifier.startsWith('../')) && !specifier.endsWith('.ts')) {
        return nextResolve(`${specifier}.ts`, context);
      }
      throw error;
    }
  }
});

const { EMPTY_FEEDBACK, INITIAL_TIMELINE_STATE } = await import('../entry/src/main/ets/feature/timeline/TimelineModels');
const { TimelineViewModel } = await import('../entry/src/main/ets/feature/timeline/TimelineViewModel');

function feedback(text, editing) {
  const counter = text === '超限' ? '1001/1000 字，超出 1 字' : null;
  const tagsOnly = !editing && text.startsWith('#');
  return {
    canSubmit: !!text.trim() && !counter && !tagsOnly,
    showSubmit: editing || !!text.trim(),
    counter: tagsOnly ? '标签 1/9' : counter,
    warning: !!counter,
    tagsOnly
  };
}

function noteRow(id, body, overrides = {}) {
  return { id, body, time: '', tags: [], status: 'Saved', ...overrides };
}

function sharedState(fields = {}, rows = [], editingId = '') {
  return {
    loading: fields.loading ?? false,
    writing: fields.writing ?? false,
    canWrite: fields.canWrite ?? true,
    editingId: editingId || null,
    confirmation: fields.confirming ? { id: 'target' } : null,
    error: fields.error ? { name: fields.error } : null,
    readyScrollRequest: fields.scroll ? { id: fields.scroll } : null,
    get rows() {
      return rows.map(row => ({
        id: row.id,
        body: row.body,
        timeLabel: row.time === '' ? null : row.time,
        saveStatus: { name: row.status },
        tags: row.tags.map(name => ({ name }))
      }));
    },
    sharesRowsWith(previous) { return previous.sourceRows === rows; },
    sourceRows: rows
  };
}

function createFixture(validate = feedback, autoOpen = true) {
  const opened = [];
  const calls = [];
  const instances = [];

  class FakeStore {
    constructor(dir, replaceDraft) {
      this.replaceDraft = replaceDraft;
      this.observer = undefined;
      this.rows = [];
      this.editingId = '';
      opened.push(dir);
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

  const draft = { text: '', feedback: EMPTY_FEEDBACK, editFocusRequested: false };
  const model = new TimelineViewModel({
    createTimelineStore: (dir, callback) => new FakeStore(dir, callback),
    observeTimeline: (store, observer) => store.observe(observer),
    composerFeedback: validate
  }, draft);
  if (autoOpen) model.open('/sandbox');
  return {
    model,
    draft,
    opened,
    calls,
    instances,
    push: next => instances.at(-1).push(next),
    replace: text => instances.at(-1).replaceDraft(text)
  };
}

test('生命周期：首次打开建会话，隐藏保留会话和草稿，恢复先刷新时间再订阅，关闭幂等', () => {
  const f = createFixture();
  assert.deepEqual(f.opened, ['/sandbox']);
  assert.deepEqual(f.model.state, INITIAL_TIMELINE_STATE);

  // 已订阅期间重复 open 不产生多余订阅。
  f.model.open('/sandbox');
  assert.deepEqual(f.calls, ['observe']);

  f.push({ rows: [noteRow('a', '第一条')] });
  f.model.updateDraft('保留草稿');

  // 隐藏仅退订，不关闭会话、不清空草稿。
  f.model.hide();
  f.model.hide();
  assert.equal(f.model.draft.text, '保留草稿');
  assert.deepEqual(f.calls, ['observe', 'cancel']);

  // 重新显示复用原会话，先刷新时间标签再重新订阅。
  f.model.open('/sandbox');
  assert.equal(f.instances.length, 1);
  assert.deepEqual(f.calls, ['observe', 'cancel', ['refreshTime'], 'observe']);

  // 关闭时先退订再关闭会话，重复调用安全。
  f.model.close();
  f.model.close();
  assert.deepEqual(f.calls, ['observe', 'cancel', ['refreshTime'], 'observe', 'cancel', 'close']);
});

test('状态投影：每个原生属性只读一次，sharesRowsWith 为真跳过 rows，无变化复用 state', () => {
  const reads = new Map();
  function tracked(fields) {
    return new Proxy(fields, {
      get(target, key) {
        reads.set(key, (reads.get(key) ?? 0) + 1);
        return target[key];
      }
    });
  }

  const f = createFixture((text, editing) => tracked(feedback(text, editing)));
  const row = tracked({
    id: 'a', body: '原文', timeLabel: null,
    tags: [tracked({ name: '灵感' })], saveStatus: { name: 'Saved' }
  });
  const base = {
    editingId: null, canWrite: true, loading: false, writing: false,
    confirmation: null, error: null, readyScrollRequest: null
  };

  f.push(() => tracked({ ...base, rows: [row] }));
  const firstRows = f.model.rows;
  const firstState = f.model.state;
  assert.deepEqual(firstRows, [noteRow('a', '原文', { tags: ['灵感'] })]);
  for (const key of [...Object.keys(base), 'rows', 'id', 'body', 'saveStatus', 'timeLabel', 'tags', 'name']) {
    assert.equal(reads.get(key), 1, key);
  }

  // 仅滚动请求变化且共享列表引用：不读取 rows，复用 rows 数组并更新 state。
  reads.clear();
  f.push(() => tracked({
    ...base,
    readyScrollRequest: { id: 'a' },
    sharesRowsWith: previous => !!previous,
    get rows() { throw new Error('不应重新读取列表'); }
  }));
  assert.equal(f.model.rows, firstRows);
  assert.notEqual(f.model.state, firstState);
  assert.equal(f.model.state.scroll, 'a');
  assert.equal(reads.get('sharesRowsWith'), 1);
  assert.equal(reads.size, Object.keys(base).length + 1);

  // 所有字段与列表引用均未变化：复用 state 和 rows。
  const currentState = f.model.state;
  f.push(() => ({
    ...base,
    readyScrollRequest: { id: 'a' },
    sharesRowsWith: () => true,
    get rows() { throw new Error('不应重新读取列表'); }
  }));
  assert.equal(f.model.state, currentState);
  assert.equal(f.model.rows, firstRows);

  // 空数组会清空列表。
  f.push({ rows: [], scroll: '' });
  assert.deepEqual(f.model.rows, []);
  f.model.close();
});

test('草稿更新与空新建跳过原生校验，不影响列表和编辑聚焦标记', () => {
  let checks = 0;
  const f = createFixture((text, editing) => {
    checks++;
    return feedback(text, editing);
  });
  f.push({ rows: [noteRow('a', '旧笔记')] });
  const rows = f.model.rows;

  f.model.updateDraft('新想法');
  assert.equal(f.draft.text, '新想法');
  assert.equal(f.draft.feedback.canSubmit, true);
  assert.equal(f.draft.editFocusRequested, false);
  assert.equal(f.model.rows, rows);
  assert.equal(checks, 1);

  // 新建模式清空输入直接复用 EMPTY_FEEDBACK，不调用原生校验。
  f.model.updateDraft('');
  assert.equal(f.draft.feedback, EMPTY_FEEDBACK);
  assert.equal(checks, 1);

  // 编辑模式清空输入仍显示禁用的保存按钮。
  f.push({ editingId: 'a' });
  f.model.updateDraft('');
  assert.equal(f.draft.feedback.showSubmit, true);
  assert.equal(f.draft.feedback.canSubmit, false);
  f.model.close();
});

test('编辑回填置位 editFocusRequested 并支持回执清除，编辑模式切换刷新井号校验', () => {
  const f = createFixture();
  f.push({ rows: [noteRow('a', '#原文')] });

  // 模拟 Store.loadEditor：先同步 replaceDraft，再发布 editingId。
  f.replace('#原文');
  assert.equal(f.draft.text, '#原文');
  assert.equal(f.draft.editFocusRequested, true);
  f.push({ editingId: 'a' });
  assert.equal(f.draft.feedback.tagsOnly, false);
  assert.equal(f.draft.feedback.canSubmit, true);

  // 视图消费聚焦请求后清零标记。
  f.model.acknowledgeEditFocus();
  assert.equal(f.draft.editFocusRequested, false);

  // 重选同一条笔记没有新状态时，仍回填原文并再次置位聚焦。
  f.model.updateDraft('已改写');
  assert.equal(f.draft.editFocusRequested, false);
  f.replace('#原文');
  assert.equal(f.draft.text, '#原文');
  assert.equal(f.draft.editFocusRequested, true);
  f.model.acknowledgeEditFocus();

  // 空串或纯空白回填不置位聚焦。
  f.replace('  \n');
  assert.equal(f.draft.editFocusRequested, false);
  f.replace('');
  assert.equal(f.draft.editFocusRequested, false);

  // 退出编辑态后，同样含 # 的草稿切回新建校验规则。
  f.push({ editingId: '' });
  assert.equal(f.draft.feedback, EMPTY_FEEDBACK);
  f.model.updateDraft('#原文');
  assert.equal(f.draft.feedback.tagsOnly, true);
  assert.equal(f.draft.feedback.canSubmit, false);
  f.model.close();
});

test('隐藏期间异步编辑保存成功立即清空草稿，恢复订阅后反馈回到 EMPTY_FEEDBACK', () => {
  const f = createFixture();
  f.push({ rows: [noteRow('a', '原文')], editingId: 'a' });
  f.replace('原文');
  f.model.acknowledgeEditFocus();
  f.model.updateDraft('修改后');

  f.model.hide();
  // 后台异步保存完成，Store 调用 replaceDraft('')。
  f.replace('');
  assert.equal(f.draft.text, '');
  assert.equal(f.draft.editFocusRequested, false);

  // 返回前台收到退出编辑的新状态，反馈同步为新建空草稿。
  f.model.open('/sandbox');
  f.push({ rows: [noteRow('a', '修改后')], editingId: '' });
  assert.equal(f.draft.text, '');
  assert.equal(f.draft.feedback, EMPTY_FEEDBACK);
  f.model.close();
});

test('动作直接透传给会话（对齐 iOS），未打开或已关闭时为安全空操作', () => {
  const f = createFixture(feedback, false);

  // 未 open 前所有操作静默忽略。
  f.model.submitNote();
  f.model.requestEdit('a');
  f.model.retryRead();
  f.model.refreshTime();
  assert.deepEqual(f.calls, []);

  f.model.open('/sandbox');
  f.model.updateDraft('   ');
  f.model.requestEdit('a');
  f.model.submitNote();
  f.model.cancelEdit();
  f.model.deleteNote('a');
  f.model.confirmDiscardDraft();
  f.model.dismissDiscardConfirmation();
  f.model.retrySave('b');
  f.model.retryRead();
  f.model.acknowledgeScroll('c');
  f.model.refreshTime();

  assert.deepEqual(f.calls, [
    'observe',
    ['requestEdit', 'a', true],
    ['submit', '   '],
    ['cancelEdit'],
    ['requestDelete', 'a'],
    ['confirm'],
    ['dismiss'],
    ['retrySave', 'b'],
    ['retryRead'],
    ['acknowledgeScroll', 'c'],
    ['refreshTime']
  ]);

  f.model.close();
  const count = f.calls.length;
  f.model.submitNote();
  f.model.retryRead();
  assert.equal(f.calls.length, count);
});
