package com.xy.lucky.push.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * im-push 全局异常处理:通用异常(业务/校验/权限/兜底)逻辑全部复用
 * {@link AbstractGlobalExceptionHandler}(servlet 共享基类)。
 *
 * <p>本模块目前无推送专属自定义异常(厂商通道失败在 provider 层内消化为结果状态,
 * 不抛业务异常),故为空壳;后续如新增专属异常,在此补 {@code @ExceptionHandler}
 * 并调用基类 {@code warnExpected}/{@code errorUnexpected} 即可。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler {
}
