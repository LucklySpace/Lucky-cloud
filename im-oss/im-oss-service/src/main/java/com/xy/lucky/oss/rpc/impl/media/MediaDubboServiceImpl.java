package com.xy.lucky.oss.rpc.impl.media;

import com.xy.lucky.oss.service.OssFileMediaService;
import com.xy.lucky.oss.util.ByteArrayMultipartFile;
import com.xy.lucky.rpc.api.oss.media.MediaDubboService;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.web.multipart.MultipartFile;

/**
 * 媒体服务 Dubbo 实现
 */
@Slf4j
@DubboService
public class MediaDubboServiceImpl implements MediaDubboService {

    @Resource
    private OssFileMediaService ossFileMediaService;

    @Override
    public FileVo uploadImage(String fileName, String contentType, byte[] fileBytes) {
        log.info("OSS RPC 上传图片: event=oss.rpc action=upload-image status=start fileName={} contentType={} payloadSize={}",
                fileName, contentType, fileBytes != null ? fileBytes.length : 0);
        return upload(fileName, contentType, fileBytes, ossFileMediaService::uploadImage);
    }

    @Override
    public FileVo uploadAvatar(String fileName, String contentType, byte[] fileBytes) {
        log.info("OSS RPC 上传头像: event=oss.rpc action=upload-avatar status=start fileName={} contentType={} payloadSize={}",
                fileName, contentType, fileBytes != null ? fileBytes.length : 0);
        return upload(fileName, contentType, fileBytes, ossFileMediaService::uploadAvatar);
    }

    @Override
    public FileVo uploadAudio(String fileName, String contentType, byte[] fileBytes) {
        log.info("OSS RPC 上传音频: event=oss.rpc action=upload-audio status=start fileName={} contentType={} payloadSize={}",
                fileName, contentType, fileBytes != null ? fileBytes.length : 0);
        return upload(fileName, contentType, fileBytes, ossFileMediaService::uploadAudio);
    }

    private FileVo upload(String fileName, String contentType, byte[] fileBytes, MediaUpload upload) {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IllegalArgumentException("文件字节数组不能为空");
        }
        MultipartFile multipartFile = new ByteArrayMultipartFile(fileName, contentType, fileBytes);
        String identifier = DigestUtils.md5Hex(fileBytes);
        return upload.apply(identifier, multipartFile);
    }

    @FunctionalInterface
    private interface MediaUpload {
        FileVo apply(String identifier, MultipartFile file);
    }
}
