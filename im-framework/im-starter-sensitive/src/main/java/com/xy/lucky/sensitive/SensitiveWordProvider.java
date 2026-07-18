package com.xy.lucky.sensitive;

import java.util.Collection;

/**
 * 词源 SPI —— 由使用方提供敏感词的来源（数据库、Redis、配置、远程等），Starter 不关心存储，保证通用。
 * <p>
 * 可注册多个实现，Starter 在每次刷新时取并集构建词库。实现应快速返回、自行处理异常并尽量返回可用数据；
 * 加载抛异常时该次刷新回退保留旧词库。实现不要把读取异常伪装成空集合，否则会清空有效快照。
 */
public interface SensitiveWordProvider {

    /** 加载当前全量敏感词；返回 null 视为空，失败应抛出异常。 */
    Collection<String> loadWords();
}
