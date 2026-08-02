package com.xy.lucky.system.function.livekit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.livekit.convert.LivekitAdminConvert;
import com.xy.lucky.system.function.livekit.dto.LivekitAdminRequest;
import com.xy.lucky.system.function.livekit.dto.LivekitAdminVo;
import com.xy.lucky.system.function.livekit.dto.LivekitRoomQuery;
import com.xy.lucky.system.function.livekit.service.LivekitAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/livekit")
@Tag(name = "LivekitAdmin", description = "LiveKit 房间后台管理")
@RequirePermission("im:livekit")
public class LivekitAdminController {
    private final LivekitAdminService livekitAdminService;
    private final LivekitAdminConvert livekitAdminConvert;

    @PostMapping("/rooms/page")
    public Page<LivekitAdminVo.Room> pageRooms(@Valid @RequestBody LivekitRoomQuery query) {
        log.debug("分页查询 LiveKit 房间: event=system.livekit action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return livekitAdminConvert.toRoomPage(livekitAdminService.pageRooms(query));
    }

    @PutMapping("/rooms")
    public Boolean saveRoom(@RequestBody LivekitAdminRequest.SaveRoom request) {
        log.info("保存 LiveKit 房间: event=system.livekit action=save status=received id={} roomStatus={}", request.id(), request.roomStatus());
        return livekitAdminService.saveRoom(livekitAdminConvert.toPo(request));
    }

    @DeleteMapping("/rooms/{id}")
    @Operation(summary = "删除 LiveKit 房间记录")
    public Boolean deleteRoom(@PathVariable @NotNull Long id) {
        log.info("删除 LiveKit 房间记录: event=system.livekit action=delete status=received id={}", id);
        return livekitAdminService.deleteRoom(id);
    }

    @PostMapping("/rooms/batch-delete")
    @Operation(summary = "批量删除 LiveKit 房间记录")
    public Boolean batchDeleteRooms(@Valid @RequestBody LivekitAdminRequest.BatchDelete request) {
        log.info("批量删除 LiveKit 房间记录: event=system.livekit action=delete status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return livekitAdminService.deleteRooms(request.ids());
    }
}
