package com.jiangtj.micro.demobackend.config

import com.jiangtj.micro.business.config.SystemItemOptionsProvider
import com.jiangtj.micro.demobackend.jooq.tables.SysRole
import org.jooq.DSLContext
import org.springframework.stereotype.Component

/**
 * 演示：把 `sys_role` 表作为配置项选项框的数据源。
 *
 * 配置项通过 `providerKey = [NAME]` 引用它，前端在打开编辑器时请求
 * `GET /system/configs/{key}/options` 拿到最新的角色列表。
 */
@Component
class DemoRoleOptionsProvider(
    private val dsl: DSLContext,
) : SystemItemOptionsProvider {

    override val name: String = NAME

    override fun options(): List<Pair<String, String>> =
        dsl.select(SysRole.SYS_ROLE.CODE, SysRole.SYS_ROLE.NAME)
            .from(SysRole.SYS_ROLE)
            .orderBy(SysRole.SYS_ROLE.ID)
            .fetch()
            .mapNotNull { record ->
                record.value1()?.let { code -> code to (record.value2() ?: code) }
            }

    companion object {
        const val NAME = "demo.roles"
    }
}
