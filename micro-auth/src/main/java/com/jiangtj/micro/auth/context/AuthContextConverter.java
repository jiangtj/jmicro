package com.jiangtj.micro.auth.context;

import org.jspecify.annotations.Nullable;

/**
 * 授权上下文转换器接口
 */
public interface AuthContextConverter {

    /**
     * 将AuthRequest转换为AuthContext对象。
     *
     * <p>返回值语义：
     * <ul>
     *     <li>返回 {@code null}：请求不属于本转换器负责的账号体系，交给后续转换器继续处理；</li>
     *     <li>返回 {@link AuthContext#unLogin()}：请求明确属于本账号体系但认证失败，终止转换链并判定未登录；</li>
     *     <li>返回其他 {@link AuthContext}：认证成功。</li>
     * </ul>
     *
     * @param request 要转换的AuthRequest对象
     * @return 转换后的AuthContext对象；不适用于本转换器时返回null
     */
    @Nullable
    AuthContext convert(AuthRequest request);

}
