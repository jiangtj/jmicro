package com.jiangtj.micro.auth.context;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 认证主体信息。
 *
 * 本包默认 {@code @NullMarked}，仅身份标识字段 `id` 与 `issuer` 视为非空；
 * `name`、`displayName`、`avatar`、`type` 属于可选资料，实际可能缺失，显式声明为 {@code @Nullable}。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Subject {
    String id;
    @Nullable
    String name;
    @Nullable
    String displayName;
    @Nullable
    String avatar;
    @Nullable
    String type;
    String issuer;

    public static Subject of(String id, @Nullable String name, @Nullable String displayName,
                             @Nullable String avatar, @Nullable String type, String issuer) {
        return new Subject(id, name, displayName, avatar, type, issuer);
    }
}
