package com.xy.lucky.oss.rpc.impl.file;

import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.oss.service.OssFileService;
import com.xy.lucky.oss.util.ByteArrayMultipartFile;
import com.xy.lucky.oss.util.OssUtils;
import com.xy.lucky.rpc.api.oss.dto.FileDownloadRangeDto;
import com.xy.lucky.rpc.api.oss.dto.OssFileDto;
import com.xy.lucky.rpc.api.oss.file.FileDubboService;
import com.xy.lucky.rpc.api.oss.vo.FileChunkVo;
import com.xy.lucky.rpc.api.oss.vo.FileUploadProgressVo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件服务 Dubbo 实现
 */
@Slf4j
@DubboService
public class FileDubboServiceImpl implements FileDubboService {

    @Resource
    private OssFileService ossFileService;

    @Resource
    private OssUtils ossUtils;

    @Override
    public FileUploadProgressVo getMultipartUploadProgress(String identifier) {
        log.info("Dubbo调用 - 获取分片上传进度: {}", identifier);
        return ossFileService.getMultipartUploadProgress(identifier, OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileChunkVo initMultiPartUpload(OssFileDto ossFileDto) {
        log.info("Dubbo调用 - 初始化分片上传: {}", ossFileDto.getIdentifier());
        return ossFileService.initMultiPartUpload(toOssFilePo(ossFileDto), OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileVo mergeMultipartUpload(String identifier) {
        log.info("Dubbo调用 - 合并分片上传: {}", identifier);
        return ossFileService.mergeMultipartUpload(identifier, OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileVo isExits(String identifier) {
        log.info("Dubbo调用 - 检查文件是否存在: {}", identifier);
        try {
            return ossFileService.isExits(identifier, OssFileService.SYSTEM_OWNER);
        } catch (Exception e) {
            log.warn("文件不存在: {}", identifier);
            return null;
        }
    }

    @Override
    public FileVo uploadFile(String identifier, String fileName, String contentType, byte[] fileBytes) {
        log.info("Dubbo调用 - 上传文件: identifier={}, fileName={}, size={}", identifier, fileName, fileBytes != null ? fileBytes.length : 0);
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IllegalArgumentException("文件字节数组不能为空");
        }
        MultipartFile multipartFile = new ByteArrayMultipartFile(fileName, contentType, fileBytes);
        return ossFileService.uploadFile(identifier, multipartFile, OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileDownloadRangeDto downloadFile(String identifier, String range) {
        log.info("Dubbo调用 - 下载文件: identifier={}, range={}", identifier, range);
        ResponseEntity<?> response = ossFileService.downloadFile(identifier, range, OssFileService.SYSTEM_OWNER);
        if (response.getStatusCode().is2xxSuccessful() && response.getBody() instanceof FileDownloadRangeDto body) {
            return body;
        }
        return FileDownloadRangeDto.builder().build();
    }

    @Override
    public FileVo getFileMd5(byte[] fileBytes, String fileName) {
        log.info("Dubbo调用 - 获取文件MD5: fileName={}", fileName);
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IllegalArgumentException("文件字节数组不能为空");
        }
        MultipartFile multipartFile = new ByteArrayMultipartFile(fileName, null, fileBytes);
        return ossFileService.getFileMd5(multipartFile);
    }

    @Override
    public String getPresignedPutUrl(String bucketName, String objectName, int expires) {
        return ossUtils.getPresignedUrl(bucketName, objectName, expires);
    }

    private OssFilePo toOssFilePo(OssFileDto dto) {
        return OssFilePo.builder()
                .uploadId(dto.getUploadId())
                .bucketName(dto.getBucketName())
                .identifier(dto.getIdentifier())
                .fileName(dto.getFileName())
                .fileType(dto.getFileType())
                .objectKey(dto.getObjectKey())
                .contentType(dto.getContentType())
                .fileSize(dto.getFileSize())
                .partSize(dto.getPartSize())
                .partNum(dto.getPartNum())
                .build();
    }
}
