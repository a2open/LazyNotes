import assert from 'node:assert/strict';
import { registerHooks } from 'node:module';
import { test } from 'node:test';
import { loadWithNativeStub } from './arktsLoader.mjs';

// 保留宿主生命周期、展示组件计算属性及子组件输入/选择派生逻辑，替换 ArkUI 声明式渲染。
const hook = registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === '@kit.ArkUI') {
      return { url: 'data:text/javascript,export const LengthMetrics = { vp: v => v };', shortCircuit: true };
    }
    return nextResolve(specifier, context);
  },
  load(url, context, nextLoad) {
    const result = nextLoad(url, context);
    if (url.endsWith('/NoteTagEditor.ets')) {
      const contentBody = result.source
        .match(/struct NoteTagEditorContent \{([\s\S]*?)^  @Builder\s+header\(\)/m)[1]
        .replace(/@(?:Require|Param|Event|Local)\b\s*/g, '');
      const hostSource = result.source
        .replace(/^import .* from '\.\.\/\.\.\/ui\/layout\/KeyboardPadding';$/m, '')
        .replace(/^import .* from '.\/components\/NoteTagEditorSections';$/m, '')
        .replace(/@ComponentV2\s+struct NoteTagEditorContent\b[\s\S]*$/, '')
        .replace(/@ComponentV2\s+export\s+struct/, 'export class')
        .replace(/(?:@(?:Require|Once)\s+)*@Param\s+(\w+)\s*:([^=;]+);/g,
          '$1:$2 = globalThis.__arkuiParams?.$1;')
        .replace(/@Monitor\([^)]*\)|@(?:Require|Once|Param|Event|Local|Builder)\b/g, '')
        .replace(/KeyboardPadding\(\)\s*\{/g, '{')
        .replace('NoteTagEditorContent(', 'this.renderEditor(');
      const source = [
        hostSource,
        `export class NoteTagEditorContent { constructor(props = {}) { Object.assign(this, props); } ${contentBody} }`
      ].join('\n');
      return { ...result, source };
    }
    if (url.endsWith('/NoteTagEditorSections.ets')) {
      const inputRowBody = result.source
        .match(/export struct NoteTagInputRow \{([\s\S]*?)^  build\(\)/m)[1]
        .replace(/@(?:Require|Param|Event|Local)\b\s*/g, '')
        .replace(/\bprivate\s+/g, '');
      const selectionBody = result.source
        .match(/export struct NoteTagSelectionSection \{([\s\S]*?)^  @LocalBuilder/m)[1]
        .replace(/@(?:Require|Param|Event|Local)\b\s*/g, '');
      const source = [
        `import type { NoteTag, TagItem } from '../../../../cpp/types/libkn/ffi_export';`,
        `import { ViewState } from '../../../core/generated/SharedEnums';`,
        `export class NoteTagInputRow { constructor(props = {}) { Object.assign(this, props); } ${inputRowBody} }`,
        `export class NoteTagSelectionSection { constructor(props = {}) { Object.assign(this, props); } ${selectionBody} }`
      ].join('\n');
      return { format: 'module-typescript', source, shortCircuit: true };
    }
    return result;
  }
});

const { kn, NoteTagEditor, NoteTagEditorContent } = await loadWithNativeStub('../entry/src/main/ets/feature/tags/NoteTagEditor');
const { NoteTagInputRow, NoteTagSelectionSection } = await import('../entry/src/main/ets/feature/tags/components/NoteTagEditorSections');
const { NoteTagEditorViewModel } = await import('../entry/src/main/ets/feature/tags/NoteTagEditorViewModel');
const { TagError, ViewState } = await import('../entry/src/main/ets/core/generated/SharedEnums');
hook.deregister();

function mount() {
  globalThis.__arkuiParams = { noteId: 'note-1' };
  let sheet;
  try {
    sheet = new NoteTagEditor();
  } finally {
    globalThis.__arkuiParams = undefined;
  }
  sheet.shown = true;
  sheet.onWritingChange = writing => { sheet.reportedWriting = writing; };
  sheet.onDismiss = () => { sheet.shown = false; };
  sheet.renderEditor = props => { sheet.props = props; };
  sheet.aboutToAppear();
  sheet.build();
  return sheet;
}

const INITIAL_EDITOR_SNAPSHOT = {
  viewState: { name: 'Loading' },
  selectedTags: [],
  availableTags: [],
  tagLimit: 9,
  tooManyTags: false,
  writing: false,
  saved: false,
  error: null
};

test('标签面板按笔记创建，写入失败后解除关闭限制，取消释放会话', () => {
  const calls = [];
  let receive;
  const store = {
    snapshot: INITIAL_EDITOR_SNAPSHOT,
    addTag(name) { calls.push(name); return name === '周末'; },
    toggleTag(id) { calls.push(id); },
    removeNewTag(name) { calls.push('remove:' + name); },
    retryRead() { calls.push('retry'); },
    save() { calls.push('save'); },
    close() { calls.push('close'); }
  };
  kn.createNoteTagEditorStore = (account, id) => {
    assert.equal(account, null);
    calls.push(id);
    return store;
  };
  kn.observeNoteTagEditor = (session, observer) => {
    assert.equal(session, store);
    assert.equal(receive, undefined);
    receive = observer;
    return { cancel() { receive = undefined; } };
  };

  const sheet = mount();
  assert.equal(sheet.shown, true);
  assert.equal(sheet.props.viewState, ViewState.Loading);
  assert.equal(sheet.props.saved, false);

  const availableTags = [{ id: 'a', name: '阅读', count: 1 }];
  const state = { selectedTags: [], availableTags, viewState: { name: 'Failure' }, sharesAvailableTagsWith: () => false };
  receive(state);
  sheet.build();
  assert.equal(sheet.props.viewState, ViewState.Failure);
  sheet.props.onRetryRead();

  const selection = {
    selectedTags: [{ id: 'a', name: '阅读' }],
    tagLimit: 9,
    writing: false,
    saved: false,
    tooManyTags: false,
    viewState: { name: 'Success' },
    sharesAvailableTagsWith: () => true,
    get availableTags() { assert.fail('选择改变不应重读候选'); }
  };
  receive(selection);
  sheet.build();
  const props = sheet.props;
  assert.equal(props.viewState, ViewState.Success);
  assert.equal(props.available, availableTags);
  assert.equal(props.selected, selection.selectedTags);
  assert.equal(props.onAddNewTag('不 合法'), false);
  assert.equal(props.onAddNewTag('周末'), true);
  props.onRemoveNewTag('周末');
  props.onToggleTag('a');
  props.onSave();

  receive(Object.assign(Object.create(selection), { writing: true }));
  sheet.onWritingChanged();
  sheet.build();
  assert.equal(sheet.props.writing, true);
  assert.equal(sheet.reportedWriting, true);
  assert.equal(sheet.shown, true);
  assert.equal(typeof receive, 'function');

  receive(Object.assign(Object.create(selection), { error: { name: 'WriteFailed' } }));
  sheet.onWritingChanged();
  assert.equal(sheet.reportedWriting, false);
  sheet.build();
  assert.equal(sheet.props.error, TagError.WriteFailed);
  sheet.props.onDismiss();
  sheet.build();
  assert.equal(sheet.shown, false);
  sheet.aboutToDisappear();
  assert.equal(receive, undefined);
  assert.deepEqual(calls, ['note-1', 'retry', '不 合法', '周末', 'remove:周末', 'a', 'save', 'close']);
});

// 同一成功快照的两个监听可能按任意顺序执行，保存成功后应透传 saved=true 锁定退场期交互。
for (const savedFirst of [true, false]) {
  test(`先收到${savedFirst ? '保存成功' : '写入结束'}时只关闭一次，退场后先退订再关闭会话`, () => {
    const calls = [];
    let receive;
    kn.createNoteTagEditorStore = (account, id) => {
      assert.equal(account, null);
      calls.push(id);
      return { snapshot: INITIAL_EDITOR_SNAPSHOT, close() { calls.push('close'); } };
    };
    kn.observeNoteTagEditor = (_, observer) => {
      calls.push('observe');
      receive = observer;
      observer({ viewState: { name: 'Success' }, availableTags: [], tagLimit: 9, sharesAvailableTagsWith: () => false });
      return { cancel() { calls.push('cancel'); } };
    };

    const sheet = mount();
    assert.equal(sheet.props.limit, 9, '首次构建应使用同步到达的快照');
    assert.equal(sheet.props.viewState, ViewState.Success);
    sheet.build();
    sheet.onDismiss = () => { sheet.shown = false; calls.push('dismiss'); };
    sheet.onWritingChange = writing => calls.push(writing);
    receive({ viewState: { name: 'Success' }, writing: true, sharesAvailableTagsWith: () => true });
    sheet.onWritingChanged();
    receive({ viewState: { name: 'Success' }, saved: true, writing: false, sharesAvailableTagsWith: () => true });
    sheet.build();
    assert.equal(sheet.props.saved, true, '保存成功后应保持退场期锁定');
    assert.equal(sheet.props.writing, false);

    if (savedFirst) {
      sheet.onSaved();
      assert.equal(sheet.shown, false);
      sheet.onWritingChanged();
    } else {
      sheet.onWritingChanged();
      assert.equal(sheet.shown, true);
      sheet.onSaved();
    }
    assert.equal(sheet.shown, false);
    sheet.aboutToDisappear();
    const events = savedFirst ? ['dismiss', false] : [false, 'dismiss'];
    assert.deepEqual(calls, ['note-1', 'observe', true, ...events, 'cancel', 'close']);
  });
}

test('ViewModel 构造建会话，重复 startObserving 保持幂等，close 后退订、关闭会话并清空状态', () => {
  let created = 0;
  let observed = 0;
  let canceled = 0;
  let closed = 0;
  kn.createNoteTagEditorStore = () => {
    created++;
    return {
      snapshot: INITIAL_EDITOR_SNAPSHOT,
      retryRead() {},
      toggleTag() {},
      addTag() { return true; },
      removeNewTag() {},
      save() {},
      close() { closed++; }
    };
  };
  kn.observeNoteTagEditor = (_, observer) => {
    observed++;
    observer({
      viewState: { name: 'Success' },
      selectedTags: [{ id: '1', name: '灵感' }],
      availableTags: [{ id: '1', name: '灵感', count: 2 }],
      sharesAvailableTagsWith: () => false
    });
    return { cancel() { canceled++; } };
  };

  const vm = new NoteTagEditorViewModel('note-1');
  assert.equal(created, 1);
  assert.equal(vm.viewState, ViewState.Loading);
  vm.startObserving();
  vm.startObserving();
  assert.equal(observed, 1);
  assert.equal(vm.viewState, ViewState.Success);
  assert.equal(vm.available.length, 1);

  vm.close();
  assert.equal(canceled, 1);
  assert.equal(closed, 1);
  assert.deepEqual(vm.available, []);
});

test('展示组件在加载、失败、写入、保存完成与笔记缺失时锁定交互，并完整映射错误文案', () => {
  const normal = new NoteTagEditorContent({ viewState: ViewState.Success, limit: 9 });
  assert.equal(normal.locked, false);
  assert.equal(normal.canEdit, true);
  assert.equal(normal.canSave, true);

  // 保存完成后即使 writing=false，退场期间依然保持 locked，禁止编辑与重复保存。
  const saved = new NoteTagEditorContent({ viewState: ViewState.Success, limit: 9, writing: false, saved: true });
  assert.equal(saved.locked, true);
  assert.equal(saved.canEdit, false);
  assert.equal(saved.canSave, false);

  const writing = new NoteTagEditorContent({ viewState: ViewState.Success, limit: 9, writing: true });
  assert.equal(writing.locked, true);
  assert.equal(writing.canEdit, false);
  assert.equal(writing.canSave, false);

  const tooMany = new NoteTagEditorContent({ viewState: ViewState.Success, limit: 9, tooMany: true });
  assert.equal(tooMany.canEdit, true);
  assert.equal(tooMany.canSave, false);

  const loading = new NoteTagEditorContent({ viewState: ViewState.Loading, limit: 9 });
  assert.equal(loading.canEdit, false);
  assert.equal(loading.canSave, false);

  const failed = new NoteTagEditorContent({ viewState: ViewState.Failure, limit: 9 });
  assert.equal(failed.canEdit, false);
  assert.equal(failed.canSave, false);

  const missingNote = new NoteTagEditorContent({
    viewState: ViewState.Success,
    limit: 9,
    error: TagError.MissingNote
  });
  assert.equal(missingNote.canEdit, false);
  assert.equal(missingNote.canSave, false);

  assert.equal(new NoteTagEditorContent({ limit: 9, error: null }).errorText, '');
  assert.equal(
    new NoteTagEditorContent({ limit: 9, error: TagError.InvalidName }).errorText,
    '标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」'
  );
  assert.equal(
    new NoteTagEditorContent({ limit: 9, error: TagError.NameConflict }).errorText,
    '已存在同名标签，请重新保存'
  );
  assert.equal(
    new NoteTagEditorContent({ limit: 9, error: TagError.CountChanged }).errorText,
    '标签状态已变化，请重新保存'
  );
  assert.equal(
    new NoteTagEditorContent({ limit: 9, error: TagError.MissingTag }).errorText,
    '部分标签已不存在，已自动移除'
  );
  assert.equal(
    new NoteTagEditorContent({ limit: 9, error: TagError.MissingNote }).errorText,
    '该笔记已不存在'
  );
  assert.equal(
    new NoteTagEditorContent({ limit: 9, error: TagError.WriteFailed }).errorText,
    '保存失败，请重试'
  );
});

test('输入行仅在可编辑、非空白且共享层接受名称后清空输入，选择区正确拆分待新建与已选 ID', () => {
  const submitted = [];
  const row = new NoteTagInputRow({
    canEdit: true,
    onAddNewTag: name => {
      submitted.push(name);
      return name === '周末';
    }
  });

  // 纯空白不触发提交。
  row.name = '   ';
  row.submit();
  assert.deepEqual(submitted, []);
  assert.equal(row.name, '   ');

  // 共享层拒绝时保留原输入便于修改。
  row.name = '非法 名称';
  row.submit();
  assert.deepEqual(submitted, ['非法 名称']);
  assert.equal(row.name, '非法 名称');

  // 不可编辑时忽略提交。
  row.canEdit = false;
  row.name = '周末';
  row.submit();
  assert.deepEqual(submitted, ['非法 名称']);
  assert.equal(row.name, '周末');

  // 共享层接受后清空输入。
  row.canEdit = true;
  row.submit();
  assert.deepEqual(submitted, ['非法 名称', '周末']);
  assert.equal(row.name, '');

  const section = new NoteTagSelectionSection({
    viewState: ViewState.Success,
    selected: [
      { id: '1', name: '灵感' },
      { id: null, name: '周末' },
      { id: '2', name: '阅读' },
      { id: null, name: '读书会' }
    ],
    available: []
  });
  assert.deepEqual(section.pending, [{ id: null, name: '周末' }, { id: null, name: '读书会' }]);
  assert.deepEqual([...section.selectedIds], ['1', '2']);
});
