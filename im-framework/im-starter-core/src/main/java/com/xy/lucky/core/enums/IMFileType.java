package com.xy.lucky.core.enums;

import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 文件类型枚举：每个类型绑定一组后缀
 */
@Getter
public enum IMFileType {
    VIDEO("mp4", "mov", "avi", "wmv", "mkv", "mpeg", "flv", "webm"),
    MARKDOWN("md"),
    IMAGE("jpg", "jpeg", "png", "gif", "bmp", "svg", "webp"),
    PDF("pdf"),
    WORD("doc", "docx", "odt", "rtf"),
    EXCEL("xls", "xlsx"),
    POWERPOINT("ppt", "pptx"),
    OTHER();  // 默认类型，无需后缀

    private static final Map<String, IMFileType> BY_EXTENSION =
            Stream.of(values())
                    .flatMap(type -> type.extensions.stream().map(ext -> Map.entry(ext, type)))
                    .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    private final Set<String> extensions;

    IMFileType() {
        this.extensions = Collections.emptySet();
    }

    IMFileType(String... exts) {
        this.extensions = new HashSet<>();
        // 存储为小写，方便匹配
        Arrays.stream(exts).map(String::toLowerCase).forEach(this.extensions::add);
    }

    /**
     * 根据文件名后缀返回对应的 FileType
     *
     * @param fileName 文件名，例如 "example.MP4"
     * @return 匹配到的 FileType，未匹配到则返回 OTHER
     */
    public static IMFileType fromFileName(String fileName) {
        if (fileName == null) {
            return OTHER;
        }
        String ext = getExtension(fileName);
        return fromExtension(ext);
    }

    /**
     * 根据扩展名（不含点）返回对应的 FileType
     *
     * @param extension 扩展名，如 "pdf"
     * @return 匹配到的 FileType，未匹配到则返回 OTHER
     */
    public static IMFileType fromExtension(String extension) {
        if (extension == null || extension.isEmpty()) {
            return OTHER;
        }
        String ext = extension.trim().toLowerCase(Locale.ROOT);
        return ext.isEmpty() ? OTHER : BY_EXTENSION.getOrDefault(ext, OTHER);
    }

    /**
     * 从文件名中提取扩展名（不含点），小写返回
     */
    private static String getExtension(String fileName) {
        int idx = fileName.lastIndexOf('.');
        if (idx == -1 || idx == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 获取此枚举类型对应的字符串标识
     */
    public String getType() {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
