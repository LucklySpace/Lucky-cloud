package com.xy.lucky.auth.utils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.xy.lucky.auth.security.config.QRCodeProperties;
import lombok.extern.slf4j.Slf4j;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Map;

/**
 * 二维码生成工具类
 *
 * <p>基于 ZXing 库实现二维码生成，支持嵌入 Logo、自定义纠错级别和尺寸。
 * 通过 {@link #setQRCodeConfig} 注入全局配置，未注入时使用默认参数。
 *
 * <p>对外暴露的核心方法：
 * <ul>
 *   <li>{@link #generateQRCodeBase64(String, String)} - 生成 Base64 图片（最常用）</li>
 *   <li>{@link #generateQRCodeBytes(String, int, int, String, String)} - 生成字节数组</li>
 *   <li>{@link #generateQRCode(String, int, int, String, String)} - 保存到文件</li>
 * </ul>
 */
@Slf4j
public class QRCodeUtil {

    private static volatile QRCodeProperties config = new QRCodeProperties();

    /**
     * 注入二维码全局配置（通常在 Spring 启动时调用一次）
     *
     * @param qrCodeConfig 二维码配置对象
     */
    public static void setQRCodeConfig(QRCodeProperties qrCodeConfig) {
        if (qrCodeConfig != null) {
            config = qrCodeConfig;
        }
    }

    // Private constructor to prevent instantiation
    private QRCodeUtil() {
    }

    // ==================== 文件输出 ====================

    /**
     * 生成二维码并保存到文件（使用默认尺寸和 Logo）
     *
     * @param text     二维码内容
     * @param filePath 输出文件路径（扩展名决定格式）
     */
    public static void generateQRCode(String text, String filePath) {
        generateQRCode(text, config.getDefaultWidth(), config.getDefaultHeight(),
                filePath, config.getLogo().getPath());
    }

    /**
     * 生成二维码并保存到文件
     *
     * @param text     二维码内容
     * @param width    图片宽度（像素）
     * @param height   图片高度（像素）
     * @param filePath 输出文件路径
     * @param logoPath Logo 路径（null 或空则不嵌入 Logo）
     */
    public static void generateQRCode(String text, int width, int height, String filePath, String logoPath) {
        try {
            BufferedImage image = buildImage(text, width, height, logoPath);
            String format = extractExtension(filePath);
            ImageIO.write(image, format, new File(filePath));
            log.info("二维码已保存: filePath={}", filePath);
        } catch (Exception e) {
            log.error("二维码保存失败: text={}, filePath={}", text, filePath, e);
        }
    }

    // ==================== Base64 输出 ====================

    /**
     * 生成二维码图片并返回 Base64 编码字符串（使用默认尺寸和 Logo）
     *
     * @param text   二维码内容
     * @param format 图片格式（如 {@code png}、{@code jpg}）
     * @return data URI 格式的 Base64 字符串（如 {@code data:image/png;base64,...}）
     */
    public static String generateQRCodeBase64(String text, String format) {
        return generateQRCodeBase64(text, config.getDefaultWidth(), config.getDefaultHeight(),
                format, config.getLogo().getPath());
    }

    /**
     * 生成带 Logo 的二维码图片并返回 Base64 编码字符串
     *
     * @param text     二维码内容
     * @param width    图片宽度（像素）
     * @param height   图片高度（像素）
     * @param format   图片格式
     * @param logoPath Logo 路径（null 或空则不嵌入 Logo）
     * @return data URI 格式的 Base64 字符串，生成失败时返回 null
     */
    public static String generateQRCodeBase64(String text, int width, int height, String format, String logoPath) {
        try {
            byte[] bytes = generateQRCodeBytes(text, width, height, format, logoPath);
            if (bytes != null) {
                return "data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(bytes);
            }
        } catch (Exception e) {
            log.error("二维码 Base64 生成失败: text={}, format={}", text, format, e);
        }
        return null;
    }

    // ==================== 字节数组输出 ====================

    /**
     * 生成带 Logo 的二维码图片并返回字节数组
     *
     * @param text     二维码内容
     * @param width    图片宽度（像素）
     * @param height   图片高度（像素）
     * @param format   图片格式
     * @param logoPath Logo 路径（null 或空则不嵌入 Logo）
     * @return 图片字节数组，生成失败时返回 null
     */
    public static byte[] generateQRCodeBytes(String text, int width, int height, String format, String logoPath) {
        try {
            BufferedImage image = buildImage(text, width, height, logoPath);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("二维码字节生成失败: text={}, width={}, height={}, format={}", text, width, height, format, e);
            return null;
        }
    }

    // ==================== 内部实现 ====================

    /**
     * 构建二维码图片（含可选 Logo）
     */
    private static BufferedImage buildImage(String text, int width, int height, String logoPath) throws Exception {
        BitMatrix bitMatrix = generateBitMatrix(text, width, height);
        BufferedImage image = renderBitMatrix(bitMatrix);
        if (logoPath != null && !logoPath.isEmpty()) {
            image = embedLogo(image, logoPath,
                    config.getLogo().getWidth(),
                    config.getLogo().getHeight(),
                    config.getLogo().getOpacity());
        }
        return image;
    }

    /**
     * 生成二维码位矩阵
     */
    private static BitMatrix generateBitMatrix(String text, int width, int height) throws Exception {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, config.getCharset());
        hints.put(EncodeHintType.ERROR_CORRECTION, parseErrorCorrectionLevel(config.getErrorCorrectionLevel()));
        hints.put(EncodeHintType.MARGIN, config.getMargin());
        return new MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, width, height, hints);
    }

    /**
     * 将位矩阵渲染为黑白图片
     */
    private static BufferedImage renderBitMatrix(BitMatrix matrix) {
        int width = matrix.getWidth();
        int height = matrix.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                image.setRGB(x, y, matrix.get(x, y) ? Color.BLACK.getRGB() : Color.WHITE.getRGB());
            }
        }
        return image;
    }

    /**
     * 将 Logo 嵌入二维码中央
     *
     * <p>Logo 优先从 classpath 加载，其次从文件系统加载；不存在时返回原图。
     */
    private static BufferedImage embedLogo(BufferedImage qrImage, String logoPath,
                                           int logoWidth, int logoHeight, float opacity) throws IOException {
        BufferedImage logo = loadLogoImage(logoPath);
        if (logo == null) {
            log.warn("Logo 文件不存在，跳过嵌入: logoPath={}", logoPath);
            return qrImage;
        }

        int x = (qrImage.getWidth() - logoWidth) / 2;
        int y = (qrImage.getHeight() - logoHeight) / 2;
        Graphics2D g = qrImage.createGraphics();
        try {
            if (opacity >= 0 && opacity <= 1) {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
            }
            g.drawImage(logo, x, y, logoWidth, logoHeight, null);
        } finally {
            g.dispose();
        }
        return qrImage;
    }

    /**
     * 加载 Logo 图片：优先 classpath，其次文件系统
     */
    private static BufferedImage loadLogoImage(String logoPath) throws IOException {
        try (InputStream stream = QRCodeUtil.class.getClassLoader().getResourceAsStream(logoPath)) {
            if (stream != null) {
                return ImageIO.read(stream);
            }
        }
        File file = new File(logoPath);
        return file.exists() ? ImageIO.read(file) : null;
    }

    /**
     * 将纠错级别字符串转换为枚举
     *
     * @param level 纠错级别（L/M/Q/H，大小写不敏感），未知值默认返回 H
     */
    private static ErrorCorrectionLevel parseErrorCorrectionLevel(String level) {
        return switch (level.toUpperCase()) {
            case "L" -> ErrorCorrectionLevel.L;
            case "M" -> ErrorCorrectionLevel.M;
            case "Q" -> ErrorCorrectionLevel.Q;
            default -> ErrorCorrectionLevel.H;
        };
    }

    /**
     * 从文件路径提取扩展名作为图片格式，无扩展名时使用配置中的默认格式
     */
    private static String extractExtension(String filePath) {
        if (filePath != null) {
            int dot = filePath.lastIndexOf('.');
            if (dot >= 0) {
                return filePath.substring(dot + 1);
            }
        }
        return config.getFormat();
    }
}
