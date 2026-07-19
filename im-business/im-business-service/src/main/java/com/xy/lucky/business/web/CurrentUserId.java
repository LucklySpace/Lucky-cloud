package com.xy.lucky.business.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注入网关注入的<b>可信当前用户 ID</b>（来自 {@code X-User-Id} 头，由 im-gateway 鉴权后写入、覆盖客户端伪造值）。
 *
 * <p>用于杜绝 IDOR：所有「操作自己资源 / 以本人身份操作」的端点，acting-user 必须取自本注解而非请求体，
 * 否则任意登录用户传他人 userId 即可越权读改他人数据、或冒充管理员提权。参数类型为 {@code Long}。
 * 缺头（未经网关）一律 fail-closed 拒绝。见 {@link CurrentUserIdArgumentResolver}。
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUserId {
}
