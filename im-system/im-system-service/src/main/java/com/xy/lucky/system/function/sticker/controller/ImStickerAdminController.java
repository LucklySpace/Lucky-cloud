package com.xy.lucky.system.function.sticker.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.sticker.convert.StickerAdminConvert;
import com.xy.lucky.system.function.sticker.dto.StickerAdminRequest;
import com.xy.lucky.system.function.sticker.dto.StickerAdminVo;
import com.xy.lucky.system.function.sticker.dto.StickerQuery;
import com.xy.lucky.system.function.sticker.service.ImStickerAdminService;
import com.xy.lucky.system.framework.common.dto.LookupOption;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/stickers")
@Tag(name = "ImStickerAdmin", description = "表情包和表情资源后台管理")
@RequirePermission("im:sticker")
public class ImStickerAdminController {

    private final ImStickerAdminService stickerAdminService;
    private final StickerAdminConvert stickerAdminConvert;

    @PostMapping("/packs/page")
    @Operation(summary = "分页查询表情包")
    public Page<StickerAdminVo.Pack> pagePacks(@Valid @RequestBody StickerQuery query) {
        return stickerAdminConvert.toPackPage(stickerAdminService.pagePacks(query));
    }

    @GetMapping("/packs/options")
    @Operation(summary = "表情包搜索选项")
    public List<LookupOption> packOptions(@RequestParam(required = false) String keyword) {
        return stickerAdminService.lookupPacks(keyword);
    }

    @PutMapping("/packs")
    @Operation(summary = "创建或更新表情包")
    public Boolean savePack(@Valid @RequestBody StickerAdminRequest.SavePack request) {
        return stickerAdminService.savePack(stickerAdminConvert.toPo(request));
    }

    @DeleteMapping("/packs/{id}")
    @Operation(summary = "删除表情包（级联删除包内表情）")
    public Boolean deletePack(@PathVariable @NotBlank String id) {
        return stickerAdminService.deletePack(id);
    }

    @PostMapping("/packs/batch-delete")
    @Operation(summary = "批量删除表情包（级联删除包内表情）")
    public Boolean batchDeletePacks(@Valid @RequestBody StickerAdminRequest.BatchDelete request) {
        return stickerAdminService.deletePacks(request.ids());
    }

    @PostMapping("/items/page")
    @Operation(summary = "分页查询表情")
    public Page<StickerAdminVo.Item> pageStickers(@Valid @RequestBody StickerQuery query) {
        return stickerAdminConvert.toItemPage(stickerAdminService.pageStickers(query));
    }

    @PutMapping("/items")
    @Operation(summary = "创建或更新表情")
    public Boolean saveSticker(@Valid @RequestBody StickerAdminRequest.SaveItem request) {
        return stickerAdminService.saveSticker(stickerAdminConvert.toPo(request));
    }

    @DeleteMapping("/items/{id}")
    @Operation(summary = "删除表情")
    public Boolean deleteSticker(@PathVariable @NotBlank String id) {
        return stickerAdminService.deleteSticker(id);
    }

    @PostMapping("/items/batch-delete")
    @Operation(summary = "批量删除表情")
    public Boolean batchDeleteStickers(@Valid @RequestBody StickerAdminRequest.BatchDelete request) {
        return stickerAdminService.deleteStickers(request.ids());
    }

    @PostMapping("/user/items/page")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "分页查询用户收藏表情")
    public Page<StickerAdminVo.UserSticker> pageUserStickers(@Valid @RequestBody StickerQuery query) {
        return stickerAdminService.pageUserStickers(query);
    }

    @PutMapping("/user/items")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "创建或更新用户收藏表情")
    public Boolean saveUserSticker(@Valid @RequestBody StickerAdminRequest.SaveUserSticker request) {
        return stickerAdminService.saveUserSticker(stickerAdminConvert.toPo(request));
    }

    @DeleteMapping("/user/items/{id}")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "删除用户收藏表情")
    public Boolean deleteUserSticker(@PathVariable @NotBlank String id) {
        return stickerAdminService.deleteUserSticker(id);
    }

    @PostMapping("/user/items/batch-delete")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "批量删除用户收藏表情")
    public Boolean batchDeleteUserStickers(@Valid @RequestBody StickerAdminRequest.BatchDelete request) {
        return stickerAdminService.deleteUserStickers(request.ids());
    }

    @PostMapping("/user/packs/page")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "分页查询用户收藏表情包")
    public Page<StickerAdminVo.UserStickerPack> pageUserStickerPacks(@Valid @RequestBody StickerQuery query) {
        return stickerAdminService.pageUserStickerPacks(query);
    }

    @PutMapping("/user/packs")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "创建或更新用户收藏表情包")
    public Boolean saveUserStickerPack(@Valid @RequestBody StickerAdminRequest.SaveUserStickerPack request) {
        return stickerAdminService.saveUserStickerPack(stickerAdminConvert.toPo(request));
    }

    @DeleteMapping("/user/packs/{id}")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "删除用户收藏表情包")
    public Boolean deleteUserStickerPack(@PathVariable @NotBlank String id) {
        return stickerAdminService.deleteUserStickerPack(id);
    }

    @PostMapping("/user/packs/batch-delete")
    @RequirePermission("im:user-sticker")
    @Operation(summary = "批量删除用户收藏表情包")
    public Boolean batchDeleteUserStickerPacks(@Valid @RequestBody StickerAdminRequest.BatchDelete request) {
        return stickerAdminService.deleteUserStickerPacks(request.ids());
    }
}
