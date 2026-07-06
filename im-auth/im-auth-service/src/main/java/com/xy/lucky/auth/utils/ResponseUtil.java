package com.xy.lucky.auth.utils;

import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * HTTP 响应输出工具类
 *
 * <p>用于在过滤器或无 Spring MVC 上下文的场景（如 Security 过滤链）中直接向响应写出 JSON 或文件。
 * 常规 Controller 应优先使用 Spring MVC 的返回值机制，而非直接调用此类。
 */
@Slf4j
public class ResponseUtil {

    /**
     * 向响应输出 JSON 序列化结果
     *
     * <p>若响应已提交（{@link HttpServletResponse#isCommitted()}），则不做任何操作并记录错误日志。
     *
     * @param response 响应对象（必须是 {@link HttpServletResponse} 实例）
     * @param result   待序列化输出的对象
     */
    public static void out(ServletResponse response, Object result) {
        if (!(response instanceof HttpServletResponse httpResponse)) {
            log.error("response 不是 HttpServletResponse 实例，无法输出 JSON");
            return;
        }
        if (httpResponse.isCommitted()) {
            log.error("响应已提交，无法再写出 JSON");
            return;
        }

        httpResponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
        httpResponse.setContentType("application/json");

        try (PrintWriter writer = httpResponse.getWriter()) {
            writer.println(JacksonUtils.toJSONString(result));
            writer.flush();
        } catch (IOException e) {
            log.error("输出 JSON 时发生错误", e);
        }
    }

    /**
     * 向响应直接写出字符串（不做 JSON 序列化）
     *
     * @param response 响应对象
     * @param content  待输出的字符串内容
     */
    public static void renderString(HttpServletResponse response, String content) {
        if (response.isCommitted()) {
            log.error("响应已提交，无法再写出字符串");
            return;
        }
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        try {
            response.getWriter().print(content);
        } catch (IOException e) {
            log.error("渲染字符串时发生错误", e);
        }
    }

    /**
     * 向响应输出文件下载流
     *
     * <p>自动对文件名进行 URL 编码（UTF-8），以兼容中文文件名。
     * 输入流在方法返回后会被安全关闭。
     *
     * @param response 响应对象
     * @param is       文件输入流
     * @param fileName 下载时显示的文件名
     */
    public static void outFile(HttpServletResponse response, InputStream is, String fileName) {
        if (response.isCommitted()) {
            log.error("响应已提交，无法输出文件");
            return;
        }
        response.setContentType("application/force-download");
        try {
            String encodedName = URLEncoder.encode(fileName, StandardCharsets.UTF_8);
            response.addHeader("Content-Disposition", "attachment; filename=\"" + encodedName + "\"");

            try (BufferedInputStream bis = new BufferedInputStream(is);
                 OutputStream out = response.getOutputStream()) {
                IOUtils.copy(bis, out);
                out.flush();
            }
        } catch (IOException e) {
            log.error("输出文件时发生错误: fileName={}", fileName, e);
        } finally {
            IOUtils.closeQuietly(is);
        }
    }
}
