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
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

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
        if (!response.getStatusCode().is2xxSuccessful() || !(response.getBody() instanceof InputStreamResource resource)) {
            log.warn("OSS RPC 下载未命中: event=oss.rpc action=download status={} identifier={}",
                    response.getStatusCode().value(), identifier);
            return FileDownloadRangeDto.builder().build();
        }
        // 真正读取区间字节回填 DTO：Range 命中时按 Content-Range 还原 start/end/total，否则整文件
        HttpHeaders headers = response.getHeaders();
        try (InputStream is = resource.getInputStream()) {
            byte[] data = is.readAllBytes();
            long[] contentRange = parseContentRange(headers.getFirst(HttpHeaders.CONTENT_RANGE), data.length);
            return FileDownloadRangeDto.builder()
                    .start(contentRange[0])
                    .end(contentRange[1])
                    .fileSize(contentRange[2])
                    .contentType(headers.getFirst(HttpHeaders.CONTENT_TYPE))
                    .data(data)
                    .build();
        } catch (IOException e) {
            log.warn("OSS RPC 读取下载内容失败: event=oss.rpc action=download status=failed identifier={} reason={}",
                    identifier, e.getMessage());
            return FileDownloadRangeDto.builder().build();
        }
    }

    /**
     * 解析 {@code Content-Range: bytes start-end/total}；缺失（200 整文件）时按读到的长度推导。
     *
     * @return [start, end, total]
     */
    private static long[] parseContentRange(String contentRange, int length) {
        if (contentRange != null && contentRange.startsWith("bytes ")) {
            String[] rangeAndTotal = contentRange.substring("bytes ".length()).split("/");
            String[] bounds = rangeAndTotal[0].split("-");
            if (bounds.length == 2 && rangeAndTotal.length == 2) {
                try {
                    return new long[]{Long.parseLong(bounds[0].trim()), Long.parseLong(bounds[1].trim()),
                            Long.parseLong(rangeAndTotal[1].trim())};
                } catch (NumberFormatException ignore) {
                    // 回退按整文件处理
                }
            }
        }
        return new long[]{0L, Math.max(0L, length - 1L), length};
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
        // 语义为「上传签名」：必须签 PUT，此前误签成 GET 直链
        return ossUtils.getPresignedPutUrl(bucketName, objectName, expires);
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
