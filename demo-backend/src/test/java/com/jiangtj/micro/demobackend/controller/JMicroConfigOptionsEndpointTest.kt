package com.jiangtj.micro.demobackend.controller

import com.jiangtj.micro.test.JMicroMvcTest
import com.jiangtj.micro.test.WithMockUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * 配置项选项框接口测试：`GET /system/configs/{key}/options`
 *
 * `demo.site.default-role` 的 `providerSource=SERVER`，选项由 `DemoRoleOptionsProvider`
 * 从 `sys_role` 表读取（初始化为 admin、reader）；静态选项的配置项直接返回 `provider`。
 */
@JMicroMvcTest
class JMicroConfigOptionsEndpointTest {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Test
    @WithMockUser(roles = ["admin"])
    fun `server options are loaded from provider`() {
        mockMvc.perform(get("/system/configs/demo.site.default-role/options"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].first").value("admin"))
            .andExpect(jsonPath("$[0].second").value("管理员"))
            .andExpect(jsonPath("$[1].first").value("reader"))
    }

    @Test
    @WithMockUser(roles = ["admin"])
    fun `config item exposes server options source`() {
        mockMvc.perform(get("/system/configs/demo.site.default-role"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.providerSource").value("SERVER"))
            .andExpect(jsonPath("$.providerKey").value("demo.roles"))
            .andExpect(jsonPath("$.provider.length()").value(0))
    }

    @Test
    @WithMockUser(roles = ["admin"])
    fun `local options are returned as is`() {
        mockMvc.perform(get("/system/configs/demo.site.name/options"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(0))
    }

    @Test
    @WithMockUser(roles = ["admin"])
    fun `unknown key returns not found`() {
        mockMvc.perform(get("/system/configs/not.exists/options"))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `options require admin role`() {
        mockMvc.perform(get("/system/configs/demo.site.default-role/options"))
            .andExpect(status().isUnauthorized)
    }
}
