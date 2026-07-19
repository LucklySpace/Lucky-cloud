package com.xy.lucky.sensitive;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 敏感词过滤配置（前缀 {@code lucky.im.sensitive}）。
 */
@Data
@ConfigurationProperties(prefix = "lucky.im.sensitive")
public class SensitiveWordProperties {

    /** 是否启用（缺省启用）。关闭时装配空操作过滤器。 */
    private boolean enabled = true;

    /** 脱敏掩码字符。 */
    private char maskChar = '*';

    /** 匹配是否忽略大小写。 */
    private boolean ignoreCase = true;

    /**
     * 匹配时可跳过的「干扰字符」，用于反规避（如 "傻 瓜"、"傻-瓜" 命中 "傻瓜"）。
     * 仅在一次匹配进行中生效，不影响词库构建。缺省不跳过。
     */
    private String skipChars = " \t\r\n-_.*·•";

    /**
     * 定时刷新词库间隔；{@code <=0} 关闭定时刷新（仅启动时加载 + 手动 refresh）。
     */
    private Duration refreshInterval = Duration.ofMinutes(5);

    /**
     * 纯拉丁/数字短词的词边界保护：长度不超过该值的纯 ASCII 字母数字词（如 "SM"、"QQ"、"3P"）
     * 命中时要求两侧不是 ASCII 字母数字，避免 "smoke" 被 "SM" 子串误杀。
     * 较长的拉丁词（如 "fuck"）仍按子串匹配以覆盖 "fucking" 类变体。{@code <=0} 关闭该保护。
     */
    private int latinBoundaryMaxLength = 3;
}
