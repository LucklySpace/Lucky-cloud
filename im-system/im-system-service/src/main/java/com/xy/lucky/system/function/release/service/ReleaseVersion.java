package com.xy.lucky.system.function.release.service;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 发布链路统一版本比较器。
 *
 * <p>兼容 {@code v1.2.3}、缺省补零的 {@code 1.2}、四段式版本和标准 SemVer
 * 预发布标识；构建元数据（{@code +build}）不参与优先级比较。桌面、移动与服务端
 * 都以这一语义为契约，避免字符串排序导致 {@code 1.10.0 < 1.9.0}。</p>
 */
final class ReleaseVersion implements Comparable<ReleaseVersion> {
    private static final Pattern PATTERN = Pattern.compile(
            "^[vV]?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:\\.(\\d+))?" +
                    "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z.-]+)?$");

    private final List<BigInteger> core;
    private final List<String> prerelease;

    private ReleaseVersion(List<BigInteger> core, List<String> prerelease) {
        this.core = core;
        this.prerelease = prerelease;
    }

    static ReleaseVersion parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("版本号不能为空");
        }
        Matcher matcher = PATTERN.matcher(raw.trim());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("版本号格式不正确: " + raw);
        }
        List<BigInteger> core = new ArrayList<>(4);
        for (int i = 1; i <= 4; i++) {
            core.add(new BigInteger(Objects.requireNonNullElse(matcher.group(i), "0")));
        }
        String pre = matcher.group(5);
        List<String> prerelease = pre == null
                ? List.of()
                : List.of(pre.toLowerCase(Locale.ROOT).split("\\."));
        return new ReleaseVersion(List.copyOf(core), prerelease);
    }

    @Override
    public int compareTo(ReleaseVersion other) {
        for (int i = 0; i < core.size(); i++) {
            int compared = core.get(i).compareTo(other.core.get(i));
            if (compared != 0) {
                return compared;
            }
        }
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) {
            return 0;
        }
        if (prerelease.isEmpty()) {
            return 1;
        }
        if (other.prerelease.isEmpty()) {
            return -1;
        }
        int length = Math.max(prerelease.size(), other.prerelease.size());
        for (int i = 0; i < length; i++) {
            if (i >= prerelease.size()) return -1;
            if (i >= other.prerelease.size()) return 1;
            String left = prerelease.get(i);
            String right = other.prerelease.get(i);
            boolean leftNumeric = left.chars().allMatch(Character::isDigit);
            boolean rightNumeric = right.chars().allMatch(Character::isDigit);
            int compared;
            if (leftNumeric && rightNumeric) {
                compared = new BigInteger(left).compareTo(new BigInteger(right));
            } else if (leftNumeric != rightNumeric) {
                compared = leftNumeric ? -1 : 1;
            } else {
                compared = left.compareTo(right);
            }
            if (compared != 0) return compared;
        }
        return 0;
    }
}
