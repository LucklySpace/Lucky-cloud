package com.xy.lucky.oss.controller;

import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.service.OssFileService;
import com.xy.lucky.rpc.api.oss.vo.FileChunkVo;
import com.xy.lucky.rpc.api.oss.vo.FileUploadProgressVo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Validated
@RestController
@RequestMapping("/api/{version}/file")
@Tag(name = "file", description = "文件管理（S3）")
public class FileController {

    /**
     * 网关鉴权后注入的当前用户id头（对齐 im-gateway 的 GatewayAuthProperties.userHeader 默认值）。
     * 文件的所有 by-identifier 操作都以此作为属主，实现对象级授权。
     */
    private static final String USER_ID_HEADER = "X-User-Id";

    @Resource
    private OssFileService ossFileService;

    @GetMapping("/multipart/check")
    @Operation(summary = "校验文件是否存在", tags = {"file"})
    @Parameters({
            @Parameter(name = "identifier", description = "文件md5值", required = true, in = ParameterIn.QUERY)
    })
    public FileUploadProgressVo getMultipartUploadProgress(@NotBlank(message = "请输入文件md5值") @RequestParam("identifier") String identifier,
                                                           @RequestHeader(USER_ID_HEADER) String ownerId) {
        return ossFileService.getMultipartUploadProgress(identifier, ownerId);
    }

    @PostMapping("/multipart/init")
    @Operation(summary = "分片初始化", tags = {"file"})
    @Parameters({
            @Parameter(name = "ossFile", description = "文件信息", required = true, in = ParameterIn.DEFAULT)
    })
    public FileChunkVo initMultiPartUpload(@RequestBody OssFilePo ossFilePo,
                                           @RequestHeader(USER_ID_HEADER) String ownerId) {
        // 入参复用实体类：主键与扫描状态属服务端权威字段，客户端不得指定
        // （id 可覆盖他人记录、scanStatus 可伪造 PASSED 绕过隔离），入口即清空
        ossFilePo.setId(null);
        ossFilePo.setScanStatus(null);
        return ossFileService.initMultiPartUpload(ossFilePo, ownerId);
    }

    @PostMapping("/multipart/merge")
    @Operation(summary = "完成上传", tags = {"file"})
    @Parameters({
            @Parameter(name = "identifier", description = "文件md5值", required = true, in = ParameterIn.QUERY)
    })
    public FileVo mergeMultiPartUpload(@NotBlank(message = "请输入文件md5值") @RequestParam("identifier") String identifier,
                                       @RequestHeader(USER_ID_HEADER) String ownerId) {
        return ossFileService.mergeMultipartUpload(identifier, ownerId);
    }

    @GetMapping("/multipart/isExits")
    @Operation(summary = "判断文件是否存在", tags = {"file"})
    @Parameters({
            @Parameter(name = "identifier", description = "文件md5值", required = true, in = ParameterIn.QUERY)
    })
    public FileVo checkFileExists(@NotBlank(message = "请输入文件md5值") @RequestParam("identifier") String identifier,
                                  @RequestHeader(USER_ID_HEADER) String ownerId) {
        return ossFileService.isExits(identifier, ownerId);
    }

    @PostMapping("/upload")
    @Operation(summary = "上传", tags = {"file"})
    @Parameters({
            @Parameter(name = "identifier", description = "文件md5值", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "file", description = "文件", required = true, in = ParameterIn.DEFAULT)
    })
    public FileVo uploadFile(@NotBlank(message = "请输入文件md5值") @RequestParam("identifier") String identifier,
                             @RequestParam("file") MultipartFile file,
                             @RequestHeader(USER_ID_HEADER) String ownerId) {
        return ossFileService.uploadFile(identifier, file, ownerId);
    }

    @GetMapping("/download")
    @Operation(summary = "文件下载", tags = {"file"})
    @Parameters({
            @Parameter(name = "identifier", description = "文件md5值", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "range", description = "下载范围", required = false, in = ParameterIn.HEADER)
    })
    public ResponseEntity<?> downloadFile(@NotBlank(message = "请输入文件md5值") @RequestParam("identifier") String identifier,
                                          @RequestHeader(value = "Range", required = false) String range,
                                          @RequestHeader(USER_ID_HEADER) String ownerId) {
        return ossFileService.downloadFile(identifier, range, ownerId);
    }

    @GetMapping("/md5")
    @Operation(summary = "获取文件md5值", tags = {"file"})
    @Parameters({
            @Parameter(name = "file", description = "文件", required = true, in = ParameterIn.DEFAULT)
    })
    public FileVo getFileMd5(@RequestParam("file") MultipartFile file) {
        return ossFileService.getFileMd5(file);
    }

}
