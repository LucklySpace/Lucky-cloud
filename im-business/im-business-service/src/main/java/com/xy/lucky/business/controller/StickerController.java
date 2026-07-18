package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.sticker.FavoriteStickerDto;
import com.xy.lucky.business.api.dto.sticker.StickerBatchDto;
import com.xy.lucky.business.api.vo.sticker.StickerPackVo;
import com.xy.lucky.business.api.vo.sticker.StickerRespVo;
import com.xy.lucky.business.api.vo.sticker.StickerVo;
import com.xy.lucky.business.api.vo.sticker.UserStickerVo;
import com.xy.lucky.business.service.StickerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

/**
 * 表情包「使用端」接口（用户侧只读）。
 * <p>管理端（创建/上传/封面/启用/删除等）保留在 im-platform；此处仅提供查询/浏览/下载。
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/{version}/sticker")
@RequiredArgsConstructor
@Tag(name = "sticker", description = "表情包（用户使用）")
public class StickerController {

    private final StickerService stickerService;

    @Operation(summary = "查询表情包详情", description = "按 packId 查询表情包（含表情列表）")
    @GetMapping("/pack/{packId}")
    public Mono<StickerRespVo> getPackId(@Parameter(description = "包编码", required = true) @PathVariable("packId") String packId) {
        return Mono.fromCallable(() -> stickerService.getPackId(packId)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "列出所有表情包", description = "返回所有可用表情包列表")
    @GetMapping("/pack/list")
    public Mono<List<StickerPackVo>> listPacks() {
        return Mono.fromCallable(stickerService::listPacks).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "列出表情包内的所有表情", description = "按 packId 返回表情列表")
    @GetMapping("/pack/{packId}/items")
    public Mono<List<StickerVo>> listByPack(@NotBlank(message = "packId 不能为空") @PathVariable("packId") String packId) {
        return Mono.fromCallable(() -> stickerService.listStickers(packId)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "查询表情详情", description = "按 emojiId 返回单个表情（含 url）")
    @GetMapping("/item/{emojiId}")
    public Mono<StickerVo> getSticker(@NotBlank(message = "emojiId 不能为空") @PathVariable("emojiId") String emojiId) {
        return Mono.fromCallable(() -> stickerService.getSticker(emojiId)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "批量查询表情详情", description = "一次解析多条表情消息的 id，降低高并发下的请求数")
    @PostMapping("/items/batch")
    public Mono<List<StickerVo>> listItemsBatch(@RequestBody StickerBatchDto request) {
        return Mono.fromCallable(() -> stickerService.getStickers(request.getIds())).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "获取表情文件", description = "302 重定向到对象存储 URL（并计使用热度）")
    @GetMapping("/item/{emojiId}/download")
    public Mono<ResponseEntity<Void>> download(@NotBlank(message = "emojiId 不能为空") @PathVariable("emojiId") String emojiId) {
        return Mono.fromCallable(() -> stickerService.downloadSticker(emojiId)).subscribeOn(Schedulers.boundedElastic());
    }

    // ==================== 收藏表情 ====================

    @Operation(summary = "列出我的收藏表情")
    @GetMapping("/favorite/list")
    public Mono<List<UserStickerVo>> listFavorites(
            @NotNull(message = "userId 不能为空") @RequestParam("userId") Long userId) {
        return Mono.fromCallable(() -> stickerService.listFavorites(userId)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "收藏表情", description = "收藏用户自己的图片（上传或消息转储的 url）；与平台表情包无关")
    @PostMapping("/favorite")
    public Mono<UserStickerVo> addFavorite(@Valid @RequestBody FavoriteStickerDto request) {
        return Mono.fromCallable(() -> stickerService.addFavorite(request)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "取消收藏")
    @DeleteMapping("/favorite/{id}")
    public Mono<Boolean> removeFavorite(
            @NotBlank(message = "id 不能为空") @PathVariable("id") String id,
            @NotNull(message = "userId 不能为空") @RequestParam("userId") Long userId) {
        return Mono.fromCallable(() -> stickerService.removeFavorite(id, userId)).subscribeOn(Schedulers.boundedElastic());
    }

    // ==================== 收藏平台表情包 ====================

    @Operation(summary = "列出我收藏的表情包", description = "用户从平台众多表情包里挑选收藏的那些")
    @GetMapping("/pack/collected")
    public Mono<List<StickerPackVo>> listCollectedPacks(
            @NotNull(message = "userId 不能为空") @RequestParam("userId") Long userId) {
        return Mono.fromCallable(() -> stickerService.listCollectedPacks(userId)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "收藏表情包")
    @PostMapping("/pack/{packId}/collect")
    public Mono<Boolean> collectPack(
            @NotBlank(message = "packId 不能为空") @PathVariable("packId") String packId,
            @NotNull(message = "userId 不能为空") @RequestParam("userId") Long userId) {
        return Mono.fromCallable(() -> stickerService.collectPack(userId, packId)).subscribeOn(Schedulers.boundedElastic());
    }

    @Operation(summary = "取消收藏表情包")
    @DeleteMapping("/pack/{packId}/collect")
    public Mono<Boolean> uncollectPack(
            @NotBlank(message = "packId 不能为空") @PathVariable("packId") String packId,
            @NotNull(message = "userId 不能为空") @RequestParam("userId") Long userId) {
        return Mono.fromCallable(() -> stickerService.uncollectPack(userId, packId)).subscribeOn(Schedulers.boundedElastic());
    }
}
