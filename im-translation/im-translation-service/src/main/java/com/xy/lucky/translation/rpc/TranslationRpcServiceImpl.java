package com.xy.lucky.translation.rpc;

import com.xy.lucky.rpc.api.translation.TranslationRpcService;
import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.translation.service.TranslationFacadeService;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
public class TranslationRpcServiceImpl implements TranslationRpcService {

    private final TranslationFacadeService translationFacadeService;

    public TranslationRpcServiceImpl(TranslationFacadeService translationFacadeService) {
        this.translationFacadeService = translationFacadeService;
    }

    @Override
    public TranslationResult translate(TranslationCommand command) {
        return translationFacadeService.translate(command);
    }

    @Override
    public List<TranslationProviderInfo> providers() {
        return translationFacadeService.providers();
    }
}
