package com.lazynotes.android.feature.search

/**
 * 组合检索页选中的笔记结果契约，由调用方按自身意图消费。
 *
 * @property noteId 选中笔记的稳定 ID。
 */
internal data class SelectedNoteResult(val noteId: String)
