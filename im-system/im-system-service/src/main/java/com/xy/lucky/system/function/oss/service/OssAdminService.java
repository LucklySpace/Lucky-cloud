package com.xy.lucky.system.function.oss.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.oss.domain.ImOssFileImagePo;
import com.xy.lucky.system.function.oss.domain.ImOssFilePo;
import com.xy.lucky.system.function.oss.dto.OssFileQuery;
import com.xy.lucky.system.function.oss.dto.OssImageQuery;
import com.xy.lucky.system.function.oss.dto.OssStorageStatVo;
import com.xy.lucky.system.function.oss.mapper.ImOssFileAdminMapper;
import com.xy.lucky.system.function.oss.mapper.ImOssFileImageAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OssAdminService {

    private final ImOssFileAdminMapper fileMapper;
    private final ImOssFileImageAdminMapper imageMapper;

    public Page<ImOssFilePo> pageFiles(OssFileQuery query) {
        QueryWrapper<ImOssFilePo> wrapper = new QueryWrapper<ImOssFilePo>()
                .eq(StringUtils.hasText(query.bucketName()), "bucket_name", query.bucketName())
                .eq(StringUtils.hasText(query.contentType()), "content_type", query.contentType())
                .eq(StringUtils.hasText(query.suffix()), "suffix", query.suffix())
                .eq(query.finish() != null, "is_finish", query.finish())
                .ge(query.startTime() != null, "create_time", query.startTime())
                .le(query.endTime() != null, "create_time", query.endTime())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "identifier", "file_name", "object_key");
        return AdminPageSupport.page(fileMapper, wrapper, query);
    }

    public Page<ImOssFilePo> pageUnfinishedUploads(OssFileQuery query) {
        QueryWrapper<ImOssFilePo> wrapper = new QueryWrapper<ImOssFilePo>()
                .eq("is_finish", 0)
                .isNotNull("upload_id")
                .eq(StringUtils.hasText(query.bucketName()), "bucket_name", query.bucketName())
                .ge(query.startTime() != null, "create_time", query.startTime())
                .le(query.endTime() != null, "create_time", query.endTime())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "identifier", "file_name", "object_key");
        return AdminPageSupport.page(fileMapper, wrapper, query);
    }

    public Page<ImOssFileImagePo> pageImages(OssImageQuery query) {
        QueryWrapper<ImOssFileImagePo> wrapper = new QueryWrapper<ImOssFileImagePo>()
                .eq(StringUtils.hasText(query.bucketName()), "bucket_name", query.bucketName())
                .eq(StringUtils.hasText(query.contentType()), "content_type", query.contentType())
                .eq(StringUtils.hasText(query.suffix()), "suffix", query.suffix())
                .eq(query.hasThumbnail() != null, "has_thumbnail", query.hasThumbnail())
                .ge(query.startTime() != null, "create_time", query.startTime())
                .le(query.endTime() != null, "create_time", query.endTime())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "identifier", "file_name", "object_key");
        return AdminPageSupport.page(imageMapper, wrapper, query);
    }

    public ImOssFilePo getFile(String id) {
        return fileMapper.selectById(id);
    }

    public ImOssFileImagePo getImage(String id) {
        return imageMapper.selectById(id);
    }

    public List<OssStorageStatVo> bucketStats() {
        QueryWrapper<ImOssFilePo> wrapper = new QueryWrapper<ImOssFilePo>()
                .select("bucket_name",
                        "COUNT(1) AS total_files",
                        "SUM(CASE WHEN is_finish = 1 THEN 1 ELSE 0 END) AS finished_files",
                        "SUM(CASE WHEN is_finish = 0 THEN 1 ELSE 0 END) AS unfinished_files",
                        "COALESCE(SUM(file_size), 0) AS total_bytes")
                .groupBy("bucket_name");
        List<Map<String, Object>> rows = fileMapper.selectMaps(wrapper);
        return rows.stream()
                .map(row -> {
                    String bucketName = String.valueOf(row.get("bucket_name"));
                    Long imageFiles = imageMapper.selectCount(new QueryWrapper<ImOssFileImagePo>().eq("bucket_name", bucketName));
                    return new OssStorageStatVo(
                            bucketName,
                            readLong(row, "total_files"),
                            readLong(row, "finished_files"),
                            readLong(row, "unfinished_files"),
                            imageFiles,
                            readLong(row, "total_bytes"));
                })
                .toList();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean markFinished(String id) {
        ImOssFilePo po = fileMapper.selectById(id);
        if (po == null) {
            throw new IllegalArgumentException("OSS 文件不存在");
        }
        po.setFinish(1);
        return fileMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteFileMetadata(String id) {
        return fileMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteFileMetadata(List<String> ids) {
        return fileMapper.deleteBatchIds(ids) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteImageMetadata(String id) {
        return imageMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteImageMetadata(List<String> ids) {
        return imageMapper.deleteBatchIds(ids) > 0;
    }

    private long readLong(Map<String, Object> row, String alias) {
        Object value = row.get(alias);
        if (value instanceof Number number) {
            return number.longValue();
        }
        return 0L;
    }
}
