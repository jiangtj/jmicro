package com.jiangtj.micro.business.config

/**
 * 服务端选项提供者：为 [SystemItemOptionsSource.SERVER] 的配置项动态提供候选值。
 *
 * 实现类注册为 Spring Bean 即可生效，配置项通过 [SystemItemInfo.providerKey] 引用其 [name]
 * （[SystemItemInfo.providerKey] 为空时使用配置项自身的 key 作为标识）。
 *
 * 典型场景：选项来自数据库或其它服务，无法在 [JMicroConfigLoader] 中静态声明。
 */
interface SystemItemOptionsProvider {

    /**
     * 提供者标识，需全局唯一（比较时忽略大小写与首尾空白）
     */
    val name: String

    /**
     * 返回候选值列表，元素含义为 `值 to 显示文本`
     */
    fun options(): List<Pair<String, String>>
}

/**
 * 用 Lambda 快速声明一个选项提供者
 *
 * ```kotlin
 * @Bean
 * fun themeOptions() = optionsProvider("demo.theme") {
 *     listOf("light" to "浅色", "dark" to "深色")
 * }
 * ```
 */
fun optionsProvider(
    name: String,
    options: () -> List<Pair<String, String>>,
): SystemItemOptionsProvider = object : SystemItemOptionsProvider {
    override val name: String = name
    override fun options(): List<Pair<String, String>> = options.invoke()
}
