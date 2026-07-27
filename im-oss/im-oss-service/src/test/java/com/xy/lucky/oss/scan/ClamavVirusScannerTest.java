package com.xy.lucky.oss.scan;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 用一个最小 clamd 假服务器验证 {@link ClamavVirusScanner} 的 INSTREAM 线协议实现
 * （4 字节大端分块长度前缀 + 零长度分块结束 + NUL 结尾应答的解析）。
 */
class ClamavVirusScannerTest {

    private FakeClamd server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.close();
        }
    }

    @Test
    void detectsCleanStream() throws IOException {
        server = FakeClamd.start("stream: OK");
        VirusScanResult result = new ClamavVirusScanner(props(server.port()))
                .scan(new ByteArrayInputStream("harmless payload".getBytes(StandardCharsets.UTF_8)), 16);
        assertThat(result.clean()).isTrue();
        assertThat(result.engine()).isEqualTo(ClamavVirusScanner.ENGINE);
    }

    @Test
    void detectsInfectedStreamAndExtractsSignature() throws IOException {
        server = FakeClamd.start("stream: Win.Test.EICAR_HDB-1 FOUND");
        VirusScanResult result = new ClamavVirusScanner(props(server.port()))
                .scan(new ByteArrayInputStream("eicar-like payload".getBytes(StandardCharsets.UTF_8)), 18);
        assertThat(result.infected()).isTrue();
        assertThat(result.signature()).isEqualTo("Win.Test.EICAR_HDB-1");
    }

    @Test
    void returnsErrorWhenExceedingMaxScanSize() {
        VirusScanProperties props = props(1);
        props.setMaxScanSizeBytes(4);
        VirusScanResult result = new ClamavVirusScanner(props)
                .scan(new ByteArrayInputStream("bigger than four".getBytes(StandardCharsets.UTF_8)), 16);
        assertThat(result.error()).isTrue();
    }

    @Test
    void returnsErrorWhenClamdUnreachable() throws IOException {
        int deadPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            deadPort = probe.getLocalPort();
        } // 关闭后该端口无人监听
        VirusScanProperties props = props(deadPort);
        props.setConnectTimeout(Duration.ofMillis(500));
        VirusScanResult result = new ClamavVirusScanner(props)
                .scan(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), 1);
        assertThat(result.error()).isTrue();
    }

    private VirusScanProperties props(int port) {
        VirusScanProperties p = new VirusScanProperties();
        p.setHost("127.0.0.1");
        p.setPort(port);
        p.setConnectTimeout(Duration.ofSeconds(2));
        p.setReadTimeout(Duration.ofSeconds(5));
        p.setChunkSize(8); // 小分块，强制多帧，覆盖 INSTREAM 分帧逻辑
        return p;
    }

    /** 最小 clamd 假服务器：读掉 zINSTREAM 命令与分块，回一个固定应答。 */
    private static final class FakeClamd implements Closeable {
        private final ServerSocket serverSocket;

        private FakeClamd(ServerSocket serverSocket, String response) {
            this.serverSocket = serverSocket;
            Thread thread = new Thread(() -> serve(response), "fake-clamd");
            thread.setDaemon(true);
            thread.start();
        }

        static FakeClamd start(String response) throws IOException {
            return new FakeClamd(new ServerSocket(0), response);
        }

        int port() {
            return serverSocket.getLocalPort();
        }

        private void serve(String response) {
            try (Socket socket = serverSocket.accept()) {
                InputStream in = socket.getInputStream();
                int b;
                while ((b = in.read()) != -1 && b != 0) {
                    // 丢弃 "zINSTREAM" 命令，直到 NUL 终止符
                }
                DataInputStream din = new DataInputStream(in);
                int len;
                while ((len = din.readInt()) != 0) {
                    din.readFully(new byte[len]);
                }
                OutputStream out = socket.getOutputStream();
                out.write(response.getBytes(StandardCharsets.US_ASCII));
                out.write(0);
                out.flush();
            } catch (IOException ignored) {
                // 连接关闭/测试结束
            }
        }

        @Override
        public void close() {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // ignore
            }
        }
    }
}
