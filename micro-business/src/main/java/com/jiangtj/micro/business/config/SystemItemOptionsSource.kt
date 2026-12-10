package com.jiangtj.micro.business.config

/**
 * 配置项选项框（[SystemItemType.SELECT]、[SystemItemType.MULTI_SELECT]）的数据来源
 */
enum class SystemItemOptionsSource {

    /**
     * 静态选项，直接使用 [SystemItemInfo.provider] 中声明的列表
     */
    LOCAL,

    /**
     * 选项由服务端动态提供，前端在打开编辑器时按需加载。
     *
     * 加载地址见 [SystemItemInfo.providerUrl]，为空时调用配置管理接口的默认端点；
     * 具体数据由 [SystemItemInfo.providerKey] 指定的 [SystemItemOptionsProvider] 生成。
     */
    SERVER,
}
