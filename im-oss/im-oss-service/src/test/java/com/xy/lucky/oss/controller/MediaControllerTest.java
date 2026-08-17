package com.xy.lucky.oss.controller;

import com.xy.lucky.oss.service.OssFileMediaService;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP 接口功能测试：im-oss 媒体文件入口 {@link MediaController}（servlet / MockMvc 范式）。
 * 服务层 mock，聚焦路由、必填参数与响应序列化契约；校验失败走 Spring 默认 400。
 */
class MediaControllerTest {

    private OssFileMediaService ossImageFileService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ossImageFileService = mock(OssFileMediaService.class);
        mvc = MockMvcBuilders.standaloneSetup(new MediaController(ossImageFileService)).build();
    }

    @Test
    void getImagePresignedPutUrlShouldReturnUrl() throws Exception {
        when(ossImageFileService.getImagePresignedPutUrl("abc"))
                .thenReturn(FileVo.builder().identifier("abc").path("https://s3.example.com/abc").build());

        mvc.perform(get("/api/v1/media/image-url").param("identifier", "abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identifier").value("abc"))
                .andExpect(jsonPath("$.path").value("https://s3.example.com/abc"));
    }

    @Test
    void getImagePresignedPutUrlShouldRejectMissingIdentifier() throws Exception {
        mvc.perform(get("/api/v1/media/image-url"))
                .andExpect(status().isBadRequest());
    }
}
