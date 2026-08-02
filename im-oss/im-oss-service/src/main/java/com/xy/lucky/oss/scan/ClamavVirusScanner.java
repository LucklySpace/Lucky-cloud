package com.xy.lucky.oss.scan;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * 基于 ClamAV {@code clamd} 的病毒扫描实现，走 INSTREAM 协议直接把对象流投喂给扫描进程，
 * 不在本服务落地临时文件。
 * <p>
 * INSTREAM 线协议：发送 {@code zINSTREAM\0}，随后每个分块以 4 字节网络序（大端）长度前缀 + 分块数据，
 * 以一个长度为 0 的分块结束；clamd 返回以 NUL 结尾的应答：{@code stream: OK} 表示干净，
 * {@code stream: <签名> FOUND} 表示命中。
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "lucky.im.oss.virus-scan", name = "type", havingValue = "clamav", matchIfMissing = true)
@RequiredArgsConstructor
public class ClamavVirusScanner implements VirusScanner {

    static final String ENGINE = "clamav";
    private static final byte[] INSTREAM_CMD = "zINSTREAM\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] TERMINATOR = new byte[]{0, 0, 0, 0};

    private final VirusScanProperties properties;

    @Override
    public VirusScanResult scan(InputStream data, long size) {
        long maxScanSize = properties.getMaxScanSizeBytes();
        if (maxScanSize > 0 && size > maxScanSize) {
            return VirusScanResult.error(ENGINE, "文件大小 " + size + " 超过扫描上限 " + maxScanSize);
        }

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(properties.getHost(), properties.getPort()),
                    (int) properties.getConnectTimeout().toMillis());
            socket.setSoTimeout((int) properties.getReadTimeout().toMillis());

            try (OutputStream rawOut = socket.getOutputStream();
                 OutputStream out = new BufferedOutputStream(rawOut);
                 InputStream in = socket.getInputStream()) {
                out.write(INSTREAM_CMD);
                streamChunks(data, out);
                out.write(TERMINATOR);
                out.flush();
                return interpret(readResponse(in));
            }
        } catch (Exception e) {
            log.warn("ClamAV 扫描失败: event=oss.virus_scan action=scan status=failed engine={} host={} port={} size={} reason={}",
                    ENGINE, properties.getHost(), properties.getPort(), size, e.getMessage());
            return VirusScanResult.error(ENGINE, e.getMessage());
        }
    }

    private void streamChunks(InputStream data, OutputStream out) throws IOException {
        byte[] buffer = new byte[Math.max(1024, properties.getChunkSize())];
        int read;
        while ((read = data.read(buffer)) != -1) {
            if (read == 0) {
                continue;
            }
            out.write(ByteBuffer.allocate(4).putInt(read).array()); // 4 字节大端长度前缀
            out.write(buffer, 0, read);
        }
    }

    private String readResponse(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(64);
        int b;
        while ((b = in.read()) != -1) {
            if (b == 0) {
                break; // NUL 终止
            }
            bos.write(b);
            if (bos.size() > 4096) {
                break; // 防御异常长应答
            }
        }
        return bos.toString(StandardCharsets.US_ASCII).trim();
    }

    private VirusScanResult interpret(String response) {
        if (response == null || response.isBlank()) {
            return VirusScanResult.error(ENGINE, "clamd 空应答");
        }
        if (response.endsWith("OK")) {
            return VirusScanResult.clean(ENGINE);
        }
        if (response.endsWith("FOUND")) {
            int colon = response.indexOf(':');
            int foundAt = response.lastIndexOf("FOUND");
            String signature = colon >= 0 && foundAt > colon
                    ? response.substring(colon + 1, foundAt).trim()
                    : response;
            return VirusScanResult.infected(ENGINE, signature);
        }
        // 例如 "INSTREAM size limit exceeded" 等
        return VirusScanResult.error(ENGINE, response);
    }
}
