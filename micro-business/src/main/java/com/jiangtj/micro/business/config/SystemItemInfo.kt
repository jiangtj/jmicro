package com.jiangtj.micro.business.config

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonProperty
import com.jiangtj.micro.common.schema.JsonSchema
import java.lang.reflect.Type
import java.util.function.Function

data class SystemItemInfo(
    var key: String = "",
    var name: String = "",
    var description: String = "",
    var value: String = "",
    var formatedValue: String? = null,
    var secret: Boolean = false,
    var needRefresh: Boolean = false,
    var group: SystemGroup = SystemGroup("default"),
    var type: String = SystemItemType.TEXT.name,
    var provider: List<Pair<String, String>> = listOf(),

    /**
     * 选项框的数据来源，取值见 [SystemItemOptionsSource]：
     *
     * - `LOCAL`（默认）：使用 [provider] 中的静态选项
     * - `SERVER`：选项由服务端动态提供，前端在打开编辑器时按需加载
     */
    var providerSource: String = SystemItemOptionsSource.LOCAL.name,

    /**
     * 服务端选项提供者标识，对应 [SystemItemOptionsProvider.name]；
     * 为空时使用配置项自身的 [key] 作为标识。
     */
    var providerKey: String? = null,

    /**
     * 服务端获取选项的地址，支持相对路径，供前端直接请求；
     * 为空时使用配置管理接口的默认端点（`GET /system/configs/{key}/options`）。
     */
    var providerUrl: String? = null,

    var order: Int = 999,

    /**
     * 仅用于生成展示值的格式化函数，不参与 JSON 序列化
     */
    @get:JsonIgnore
    var formatter: Function<String, String>? = null,

    /**
     * 仅用于写入值校验/规范化的函数，不参与 JSON 序列化
     */
    @get:JsonIgnore
    var valueFormatter: Function<String, String>? = null,

    /**
     * 是否存在持久化的覆盖值（前端据此展示「已修改」标记与「恢复默认」按钮）
     */
    @get:JsonProperty("isModified")
    var isModified: Boolean = false,
    var tag: List<String> = listOf(),

    /**
     * [SystemItemType.JSON] 类型的目标类型，支持 `Map<String, X>`、`List<X>` 等泛型类型。
     *
     * - 写入时用于校验值能否反序列化为该类型
     * - 读取时可通过 [schema] 拿到前端渲染所需的结构描述
     */
    @get:JsonIgnore
    var jsonType: Type? = null,

    /**
     * [SystemItemType.JSON] 类型下需要脱敏的字段路径，如 `a.b.c` 或 `/a/b/c`。
     *
     * 非空时只脱敏指定路径（[secret] 的整体脱敏不再生效），并且写入时会把值等于
     * `******` 的字段回填为旧值，避免把掩码写回持久化存储。
     */
    var secretPaths: List<String> = listOf(),

    /**
     * 前端渲染用的 JSON Schema，由 [jsonType] 自动生成，无需手动设置。
     */
    var schema: JsonSchema? = null,
)
