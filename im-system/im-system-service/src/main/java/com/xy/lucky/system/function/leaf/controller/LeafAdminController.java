package com.xy.lucky.system.function.leaf.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.leaf.convert.LeafAdminConvert;
import com.xy.lucky.system.function.leaf.dto.LeafBizKeyVo;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentQuery;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentResetRequest;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentSaveRequest;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentVo;
import com.xy.lucky.system.function.leaf.service.LeafAdminService;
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
@RequestMapping("/api/{version}/im-admin/leaf")
@Tag(name = "LeafAdmin", description = "Leaf 发号、号段与业务 Key 管理")
@RequirePermission("im:leaf")
public class LeafAdminController {

    private final LeafAdminService leafAdminService;
    private final LeafAdminConvert leafAdminConvert;

    @PostMapping("/segments/page")
    @Operation(summary = "分页查询 Redis Segment 号段")
    public Page<LeafSegmentVo> pageSegments(@Valid @RequestBody LeafSegmentQuery query) {
        return leafAdminConvert.toPage(leafAdminService.pageSegments(query));
    }

    @GetMapping("/segments/{id}")
    @Operation(summary = "查询号段详情")
    public LeafSegmentVo getSegment(@PathVariable @NotBlank String id) {
        return leafAdminConvert.toVo(leafAdminService.getSegment(id));
    }

    @PutMapping("/segments")
    @Operation(summary = "创建或更新号段配置")
    public Boolean saveSegment(@Valid @RequestBody LeafSegmentSaveRequest request) {
        return leafAdminService.saveSegment(leafAdminConvert.toPo(request));
    }

    @PutMapping("/segments/reset")
    @Operation(summary = "重置号段 maxId 或 step")
    public Boolean resetSegment(@Valid @RequestBody LeafSegmentResetRequest request) {
        return leafAdminService.resetSegment(request);
    }

    @DeleteMapping("/segments/{id}")
    @Operation(summary = "删除号段配置")
    public Boolean deleteSegment(@PathVariable @NotBlank String id) {
        return leafAdminService.deleteSegment(id);
    }

    @GetMapping("/biz-keys")
    @Operation(summary = "查询系统内置业务发号 Key")
    public List<LeafBizKeyVo> bizKeys() {
        return leafAdminService.bizKeys();
    }
}
