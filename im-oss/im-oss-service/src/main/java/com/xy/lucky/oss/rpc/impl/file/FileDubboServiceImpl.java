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
        log.debug("OSS RPC 获取分片上传进度: event=oss.rpc action=query-multipart-progress status=start identifier={}", identifier);
        return ossFileService.getMultipartUploadProgress(identifier, OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileChunkVo initMultiPartUpload(OssFileDto ossFileDto) {
        log.info("OSS RPC 初始化分片上传: event=oss.rpc action=init-multipart status=start identifier={} fileSize={} partNum={}",
                ossFileDto.getIdentifier(), ossFileDto.getFileSize(), ossFileDto.getPartNum());
        return ossFileService.initMultiPartUpload(toOssFilePo(ossFileDto), OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileVo mergeMultipartUpload(String identifier) {
        log.info("OSS RPC 合并分片上传: event=oss.rpc action=merge-multipart status=start identifier={}", identifier);
        return ossFileService.mergeMultipartUpload(identifier, OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileVo isExits(String identifier) {
        log.debug("OSS RPC 检查文件是否存在: event=oss.rpc action=exists status=start identifier={}", identifier);
        try {
            return ossFileService.isExits(identifier, OssFileService.SYSTEM_OWNER);
        } catch (Exception e) {
            log.debug("OSS RPC 文件不存在: event=oss.rpc action=exists status=not_found identifier={}", identifier);
            return null;
        }
    }

    @Override
    public FileVo uploadFile(String identifier, String fileName, String contentType, byte[] fileBytes) {
        log.info("OSS RPC 上传文件: event=oss.rpc action=upload status=start identifier={} fileName={} contentType={} payloadSize={}",
                identifier, fileName, contentType, fileBytes != null ? fileBytes.length : 0);
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IllegalArgumentException("文件字节数组不能为空");
        }
        MultipartFile multipartFile = new ByteArrayMultipartFile(fileName, contentType, fileBytes);
        return ossFileService.uploadFile(identifier, multipartFile, OssFileService.SYSTEM_OWNER);
    }

    @Override
    public FileDownloadRangeDto downloadFile(String identifier, String range) {
        log.info("OSS RPC 下载文件: event=oss.rpc action=download status=start identifier={} rangePresent={}",
                identifier, range != null && !range.isBlank());
        ResponseEntity<?> response = ossFileService.downloadFile(identifier, range, OssFileService.SYSTEM_OWNER);
        if (response.getStatusCode().is2xxSuccessful() && response.getBody() instanceof FileDownloadRangeDto body) {
            return body;
        }
        return FileDownloadRangeDto.builder().build();
    }

    @Override
    public FileVo getFileMd5(byte[] fileBytes, String fileName) {
        log.debug("OSS RPC 计算文件 MD5: event=oss.rpc action=md5 status=start fileName={} payloadSize={}",
                fileName, fileBytes != null ? fileBytes.length : 0);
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
