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
import lombok.extern.slf4j.Slf4j;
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

@Slf4j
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
        // 热路径:逐条消息翻译高频触发,入口用 DEBUG;原文正文敏感只记长度,绝不落明文
        log.debug("按需翻译请求: event=translation.translate action=translate status=received textLen={} sourceLang={} targetLang={} provider={} refresh={}",
                request.getText() == null ? 0 : request.getText().length(),
                request.getSourceLang(), request.getTargetLang(), request.getProvider(), request.getRefresh());
        return Result.success(translationFacadeService.translate(translationConverter.toCommand(request)));
    }

    @GetMapping
    @Operation(summary = "分页查询翻译记录", description = "用于后台审计翻译缓存、失败原因和供应商使用情况")
    public IPage<TranslationVo> page(@Valid @ModelAttribute TranslationPageQuery query) {
        log.info("分页查询翻译记录: event=translation.record action=page status=received messageId={} targetLang={} provider={} filterStatus={} current={} size={}",
                query.getMessageId(), query.getTargetLang(), query.getProvider(), query.getStatus(), query.getCurrent(), query.getSize());
        return translationFacadeService.page(query);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除翻译记录")
    public Result<Void> delete(@PathVariable Long id) {
        log.info("删除翻译记录: event=translation.record action=delete status=received id={}", id);
        translationFacadeService.delete(id);
        return Result.success();
    }

    @DeleteMapping("/batch")
    @Operation(summary = "批量删除翻译记录")
    public Result<Void> deleteBatch(@RequestBody List<Long> ids) {
        log.info("批量删除翻译记录: event=translation.record action=delete-batch status=received count={}",
                ids == null ? 0 : ids.size());
        translationFacadeService.deleteBatch(ids);
        return Result.success();
    }
}
