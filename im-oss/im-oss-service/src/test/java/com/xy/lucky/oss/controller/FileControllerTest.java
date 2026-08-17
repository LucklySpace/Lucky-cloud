package com.xy.lucky.oss.controller;

import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.service.OssFileService;
import com.xy.lucky.rpc.api.oss.vo.FileChunkVo;
import com.xy.lucky.rpc.api.oss.vo.FileUploadProgressVo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-oss 文件管理入口 {@link FileController}（servlet / MockMvc 范式）。
 *
 * <p>属主身份取网关注入的 {@code X-User-Id} 头（对象级授权）；服务层 mock，聚焦
 * URL 路由、参数绑定、必填头与响应序列化契约。校验失败走 Spring 默认 400（不注册 @ControllerAdvice）。
 */
class FileControllerTest {

    private static final String USER_ID_HEADER = "X-User-Id";

    private OssFileService ossFileService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ossFileService = mock(OssFileService.class);
        FileController controller = new FileController();
        ReflectionTestUtils.setField(controller, "ossFileService", ossFileService);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void checkMultipartUploadProgressShouldReturnProgress() throws Exception {
        when(ossFileService.getMultipartUploadProgress("abc", "user1"))
                .thenReturn(FileUploadProgressVo.builder().isNew(1).isFinish(0).build());

        mvc.perform(get("/api/v1/file/multipart/check")
                        .param("identifier", "abc")
                        .header(USER_ID_HEADER, "user1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNew").value(1))
                .andExpect(jsonPath("$.isFinish").value(0));
    }

    @Test
    void checkMultipartUploadProgressShouldRejectMissingIdentifier() throws Exception {
        mvc.perform(get("/api/v1/file/multipart/check")
                        .header(USER_ID_HEADER, "user1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void initMultipartShouldStripClientSuppliedIdAndScanStatus() throws Exception {
        when(ossFileService.initMultiPartUpload(any(), eq("user1")))
                .thenReturn(FileChunkVo.builder().uploadId("U1").build());

        mvc.perform(post("/api/v1/file/multipart/init")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"victim-row\",\"scanStatus\":\"PASSED\",\"identifier\":\"abc\","
                                + "\"fileName\":\"a.gif\",\"fileSize\":10,\"partNum\":1}")
                        .header(USER_ID_HEADER, "user1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadId").value("U1"));

        ArgumentCaptor<OssFilePo> captor = ArgumentCaptor.forClass(OssFilePo.class);
        verify(ossFileService).initMultiPartUpload(captor.capture(), eq("user1"));
        // 主键与扫描状态属服务端权威字段：入口即清空，防止覆盖他人记录 / 伪造 PASSED 绕过隔离
        assertThat(captor.getValue().getId()).isNull();
        assertThat(captor.getValue().getScanStatus()).isNull();
        assertThat(captor.getValue().getIdentifier()).isEqualTo("abc");
    }

    @Test
    void uploadFileShouldReturnFileVo() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "test.txt", "text/plain", "hello".getBytes());
        when(ossFileService.uploadFile(eq("abc"), any(), eq("user1")))
                .thenReturn(FileVo.builder().identifier("abc").name("test.txt").build());

        mvc.perform(multipart("/api/v1/file/upload")
                        .file(file)
                        .param("identifier", "abc")
                        .header(USER_ID_HEADER, "user1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identifier").value("abc"))
                .andExpect(jsonPath("$.name").value("test.txt"));
    }
}
