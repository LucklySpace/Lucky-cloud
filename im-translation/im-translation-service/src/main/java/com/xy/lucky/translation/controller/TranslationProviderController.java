package com.xy.lucky.translation.controller;

import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.translation.service.TranslationFacadeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/translation-providers", "/api/{version}/translation-providers"})
@Tag(name = "translation-provider", description = "翻译供应商")
public class TranslationProviderController {

    private final TranslationFacadeService translationFacadeService;

    @GetMapping
    @Operation(summary = "查询翻译供应商", description = "包含 OpenAI-compatible 与多套自定义 HTTP 翻译中间件")
    public List<TranslationProviderInfo> providers() {
        // 供应商 key 只在服务端配置,此处仅列举可用供应商元信息,不涉及密钥
        log.info("查询翻译供应商: event=translation.provider action=list status=received");
        return translationFacadeService.providers();
    }
}
