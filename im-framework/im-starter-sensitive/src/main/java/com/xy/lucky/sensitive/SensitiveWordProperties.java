package com.xy.lucky.sensitive;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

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
     * 仅在一次匹配进行中生效，不影响词库构建。默认含全角空格(3000)与零宽字符(200B–200D、FEFF)——
     * 这些是最常见的插入式规避。
     */
    private String skipChars = " \t\r\n-_.*·•　​‌‍﻿";

    /**
     * 归一化「全角→半角」（含全角空格），默认开启，对抗全角规避（如 "ｆｕｃｋ"、"赌　博"）。
     * 词库构建与文本匹配统一折叠，口径一致。
     */
    private boolean normalizeWidth = true;

    /**
     * 附加「等价字符映射」资源（classpath），用于形近字 / 繁简 / 变体归一化：每行 {@code from=to}
     * （各取首字符，映射键须用全角折叠+小写后的规范形），{@code #} 注释。缺省加载内置
     * {@code sensitive-char-mappings.properties}（常见跨字表形近字）。置空则不加载任何资源。
     */
    private String charMappingResource = "sensitive-char-mappings.properties";

    /**
     * 直接在配置里追加的等价字符映射（优先级高于资源文件）：键、值均取首字符。
     * 如 {@code lucky.im.sensitive.char-mappings: { 威: 微 }}。大表建议走 {@link #charMappingResource}。
     */
    private Map<String, String> charMappings = new LinkedHashMap<>();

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
