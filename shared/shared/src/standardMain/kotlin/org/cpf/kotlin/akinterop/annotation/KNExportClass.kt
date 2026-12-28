package org.cpf.kotlin.akinterop.annotation

/** Android 和 iOS 编译时忽略鸿蒙导出标记。鸿蒙单独加载 AKInterop 提供的同名注解。 */
@OptIn(ExperimentalMultiplatform::class)
@OptionalExpectation
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
internal expect annotation class KNExportClass(val name: String = "", val exportAll: Boolean = false)
