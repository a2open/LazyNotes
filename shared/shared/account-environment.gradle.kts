import groovy.json.JsonSlurper

// 只把国内站的有效 envId 写入 Kotlin 常量，不打包原始配置。
// 缺少配置、ID 无效或仍是示例值时，生成空字符串，让未配置 CloudBase 的开发者也能编译。
val localBinding =
    providers.fileContents(rootProject.layout.projectDirectory.file("../.cloudbase/project.json"))
val developmentId = localBinding.asText.orElse("").map { text ->
    val config = runCatching { JsonSlurper().parseText(text) as? Map<*, *> }.getOrNull()
    val id = config?.get("envId") as? String
    id?.takeIf {
        config["site"] == "domestic" && it != "your-env-id" &&
            it.matches(Regex("[a-z0-9][a-z0-9-]{0,62}"))
    }.orEmpty()
}

tasks.register("generateAccountEnvironment") {
    description = "根据本地 CloudBase 配置生成共享层的开发环境 ID 常量。"
    val output = layout.buildDirectory.dir("generated/accountEnvironment")
    inputs.property("developmentId", developmentId)
    outputs.dir(output)
    doLast {
        output.get().file("AccountEnvironment.kt").asFile.writeText(
            "package com.lazynotes.shared.account\n\n" +
                "internal const val DEVELOPMENT_ENVIRONMENT = \"${developmentId.get()}\"\n"
        )
    }
}
