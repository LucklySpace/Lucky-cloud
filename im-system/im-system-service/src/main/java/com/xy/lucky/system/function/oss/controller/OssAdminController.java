package com.xy.lucky.system.function.oss.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.oss.convert.OssAdminConvert;
import com.xy.lucky.system.function.oss.dto.OssAdminRequest;
import com.xy.lucky.system.function.oss.dto.OssAdminVo;
import com.xy.lucky.system.function.oss.dto.OssFileQuery;
import com.xy.lucky.system.function.oss.dto.OssImageQuery;
import com.xy.lucky.system.function.oss.dto.OssStorageStatVo;
import com.xy.lucky.system.function.oss.service.OssAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/oss")
@Tag(name = "OssAdmin", description = "OSS 文件、媒体与上传任务后台管理")
@RequirePermission("im:oss")
public class OssAdminController {

    private final OssAdminService ossAdminService;
    private final OssAdminConvert ossAdminConvert;

    @PostMapping("/files/page")
    @Operation(summary = "分页查询 OSS 文件")
    public Page<OssAdminVo.File> pageFiles(@Valid @RequestBody OssFileQuery query) {
        return ossAdminConvert.toFilePage(ossAdminService.pageFiles(query));
    }

    @PostMapping("/uploads/unfinished/page")
    @Operation(summary = "分页查询未完成上传任务")
    public Page<OssAdminVo.File> pageUnfinishedUploads(@Valid @RequestBody OssFileQuery query) {
        return ossAdminConvert.toFilePage(ossAdminService.pageUnfinishedUploads(query));
    }

    @PostMapping("/images/page")
    @Operation(summary = "分页查询图片/媒体文件")
    public Page<OssAdminVo.Image> pageImages(@Valid @RequestBody OssImageQuery query) {
        return ossAdminConvert.toImagePage(ossAdminService.pageImages(query));
    }

    @GetMapping("/files/{id}")
    @Operation(summary = "查询 OSS 文件详情")
    public OssAdminVo.File getFile(@PathVariable @NotBlank String id) {
        return ossAdminConvert.toVo(ossAdminService.getFile(id));
    }

    @GetMapping("/images/{id}")
    @Operation(summary = "查询 OSS 图片详情")
    public OssAdminVo.Image getImage(@PathVariable @NotBlank String id) {
        return ossAdminConvert.toVo(ossAdminService.getImage(id));
    }

    @GetMapping("/stats/buckets")
    @Operation(summary = "查询桶级文件统计")
    public List<OssStorageStatVo> bucketStats() {
        return ossAdminService.bucketStats();
    }

    @PutMapping("/files/{id}/finish")
    @Operation(summary = "标记上传任务为完成")
    public Boolean markFinished(@PathVariable @NotBlank String id) {
        return ossAdminService.markFinished(id);
    }

    @DeleteMapping("/files/{id}")
    @Operation(summary = "删除 OSS 文件元数据")
    public Boolean deleteFileMetadata(@PathVariable @NotBlank String id) {
        return ossAdminService.deleteFileMetadata(id);
    }

    @PostMapping("/files/batch-delete")
    @Operation(summary = "批量删除 OSS 文件元数据")
    public Boolean batchDeleteFileMetadata(@Valid @RequestBody OssAdminRequest.BatchDelete request) {
        return ossAdminService.deleteFileMetadata(request.ids());
    }

    @DeleteMapping("/images/{id}")
    @Operation(summary = "删除 OSS 图片元数据")
    public Boolean deleteImageMetadata(@PathVariable @NotBlank String id) {
        return ossAdminService.deleteImageMetadata(id);
    }

    @PostMapping("/images/batch-delete")
    @Operation(summary = "批量删除 OSS 图片元数据")
    public Boolean batchDeleteImageMetadata(@Valid @RequestBody OssAdminRequest.BatchDelete request) {
        return ossAdminService.deleteImageMetadata(request.ids());
    }
}
