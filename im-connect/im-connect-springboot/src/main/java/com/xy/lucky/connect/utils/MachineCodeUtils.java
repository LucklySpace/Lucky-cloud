package com.xy.lucky.connect.utils;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 生成当前 im-connect 进程的 broker 标识。
 *
 * <p>brokerId 表示进程实例而不是物理机器：同一机器可以启动多个 connect 实例，容器也可能
 * 没有 BIOS、磁盘序列号或稳定 MAC。若部署系统需要固定实例名，应显式设置
 * {@code IM_CONNECT_BROKER_ID}；否则使用进程启动时生成的 UUID。</p>
 */
public final class MachineCodeUtils {

    static final String BROKER_ID_ENV = "IM_CONNECT_BROKER_ID";
    private static final int MAX_LENGTH = 64;
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");
    private static final String PROCESS_BROKER_ID = resolveBrokerId(System.getenv(BROKER_ID_ENV));

    private MachineCodeUtils() {
    }

    public static String getMachineCode() {
        return PROCESS_BROKER_ID;
    }

    static String resolveBrokerId(String configured) {
        if (configured == null || configured.isBlank()) {
            return UUID.randomUUID().toString();
        }

        String candidate = configured.trim();
        if (candidate.length() > MAX_LENGTH || !VALID_ID.matcher(candidate).matches()) {
            throw new IllegalArgumentException(BROKER_ID_ENV
                    + " 只能包含字母、数字、点、下划线和连字符，且长度不能超过 " + MAX_LENGTH);
        }
        return candidate;
    }
}
