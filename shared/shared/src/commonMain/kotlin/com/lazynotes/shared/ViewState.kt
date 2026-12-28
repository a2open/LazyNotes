package com.lazynotes.shared

import org.cpf.kotlin.akinterop.annotation.KNExportClass

/** 页面或内容区的通用加载展示状态。 */
@KNExportClass(exportAll = true)
enum class ViewState {
    Loading,
    Failure,
    Empty,
    Success,
}
