package com.xy.lucky.system.function.call.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.call.convert.CallAdminConvert;
import com.xy.lucky.system.function.call.dto.CallAdminRequest;
import com.xy.lucky.system.function.call.dto.CallAdminVo;
import com.xy.lucky.system.function.call.dto.CallRecordQuery;
import com.xy.lucky.system.function.call.service.ImCallAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/calls")
@Tag(name = "ImCallAdmin", description = "音视频通话记录后台管理")
@RequirePermission("im:call")
public class ImCallAdminController {

    private final ImCallAdminService callAdminService;
    private final CallAdminConvert callAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询通话记录")
    public Page<CallAdminVo.Record> pageCalls(@Valid @RequestBody CallRecordQuery query) {
        log.debug("分页查询通话记录: event=system.call action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return callAdminConvert.toRecordPage(callAdminService.pageCalls(query));
    }

    @PostMapping("/participants/page")
    @Operation(summary = "分页查询通话参与者明细")
    public Page<CallAdminVo.Participant> pageParticipants(@Valid @RequestBody CallRecordQuery query) {
        log.debug("分页查询通话参与者明细: event=system.call action=list-participant status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return callAdminConvert.toParticipantPage(callAdminService.pageParticipants(query));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除通话记录")
    public Boolean deleteCall(@PathVariable @NotNull @Positive Long id) {
        log.info("删除通话记录: event=system.call action=delete status=received id={}", id);
        return callAdminService.deleteCall(id);
    }

    @PostMapping("/batch-delete")
    @Operation(summary = "批量删除通话记录")
    public Boolean batchDeleteCalls(@Valid @RequestBody CallAdminRequest.BatchDelete request) {
        log.info("批量删除通话记录: event=system.call action=delete status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return callAdminService.deleteCalls(request.ids());
    }

    @DeleteMapping("/participants/{id}")
    @Operation(summary = "删除通话参与人明细")
    public Boolean deleteParticipant(@PathVariable @NotNull @Positive Long id) {
        log.info("删除通话参与人明细: event=system.call action=delete-participant status=received id={}", id);
        return callAdminService.deleteParticipant(id);
    }

    @PostMapping("/participants/batch-delete")
    @Operation(summary = "批量删除通话参与人明细")
    public Boolean batchDeleteParticipants(@Valid @RequestBody CallAdminRequest.BatchDelete request) {
        log.info("批量删除通话参与人明细: event=system.call action=delete-participant status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return callAdminService.deleteParticipants(request.ids());
    }
}
