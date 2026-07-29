package com.xy.lucky.translation.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.translation.api.dto.TranslationPageQuery;
import com.xy.lucky.translation.api.dto.TranslationRequest;
import com.xy.lucky.translation.api.vo.TranslationVo;
import com.xy.lucky.translation.converter.TranslationConverter;
import com.xy.lucky.translation.service.TranslationFacadeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/translations", "/api/{version}/translations"})
@Tag(name = "translation", description = "消息翻译")
public class TranslationController {

    private final TranslationFacadeService translationFacadeService;
    private final TranslationConverter translationConverter;

    @PostMapping("/translate")
    @Operation(summary = "按需翻译", description = "原消息不膨胀，翻译结果按消息和目标语言缓存")
    public Result<TranslationResult> translate(@Valid @RequestBody TranslationRequest request) {
        return Result.success(translationFacadeService.translate(translationConverter.toCommand(request)));
    }

    @GetMapping
    @Operation(summary = "分页查询翻译记录", description = "用于后台审计翻译缓存、失败原因和供应商使用情况")
    public IPage<TranslationVo> page(@Valid @ModelAttribute TranslationPageQuery query) {
        return translationFacadeService.page(query);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除翻译记录")
    public Result<Void> delete(@PathVariable Long id) {
        translationFacadeService.delete(id);
        return Result.success();
    }

    @DeleteMapping("/batch")
    @Operation(summary = "批量删除翻译记录")
    public Result<Void> deleteBatch(@RequestBody List<Long> ids) {
        translationFacadeService.deleteBatch(ids);
        return Result.success();
    }
}
