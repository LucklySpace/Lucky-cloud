package com.xy.lucky.platform.exception.handler;

import com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.platform.exception.AddressException;
import com.xy.lucky.platform.exception.LanguagePackException;
import com.xy.lucky.platform.exception.NotifyException;
import com.xy.lucky.platform.exception.ShortLinkException;
import com.xy.lucky.platform.exception.StickerException;
import com.xy.lucky.platform.exception.UpdateException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ServerWebExchange;

/**
 * im-platform 全局异常处理:通用异常(业务/校验/权限/兜底)复用
 * {@link AbstractGlobalExceptionHandler}(reactive 共享基类,基于 {@link ServerWebExchange}),
 * 本类只保留平台专属业务异常的<b>细化 scope</b>,便于按域 grep 定位。
 *
 * <p>专属异常均为 {@code GlobalException} 子类(承载业务码、属预期结果),按约定记 WARN 不打栈。
 * 不再细化的专属异常(如 {@code FileException}/{@code ReleaseException})会由基类的
 * {@code GlobalException} 处理器兜底为 {@code scope=global}。
 *
 * @author dense
 */
@RestControllerAdvice(basePackages = "com.xy.lucky")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler {

    /** 地址/IP 查询异常:预期内,细化 scope=address。 */
    @ExceptionHandler(AddressException.class)
    public Result<?> handle(AddressException ex, ServerWebExchange exchange) {
        warnExpected("address", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 应用更新异常:预期内,细化 scope=update。 */
    @ExceptionHandler(UpdateException.class)
    public Result<?> handle(UpdateException ex, ServerWebExchange exchange) {
        warnExpected("update", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 通知发送异常:预期内,细化 scope=notify。 */
    @ExceptionHandler(NotifyException.class)
    public Result<?> handle(NotifyException ex, ServerWebExchange exchange) {
        warnExpected("notify", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 短链异常:预期内,细化 scope=short-link。 */
    @ExceptionHandler(ShortLinkException.class)
    public Result<?> handle(ShortLinkException ex, ServerWebExchange exchange) {
        warnExpected("short-link", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 表情包异常:预期内,细化 scope=sticker。 */
    @ExceptionHandler(StickerException.class)
    public Result<?> handle(StickerException ex, ServerWebExchange exchange) {
        warnExpected("sticker", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }

    /** 语言包异常:预期内,细化 scope=language-pack。 */
    @ExceptionHandler(LanguagePackException.class)
    public Result<?> handle(LanguagePackException ex, ServerWebExchange exchange) {
        warnExpected("language-pack", ex.getCode(), ex.getMessage(), exchange);
        return Result.failed(ex.getCode(), ex.getMessage());
    }
}
