package com.xy.lucky.rpc.api.translation;

import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;

import java.util.List;

public interface TranslationRpcService {

    TranslationResult translate(TranslationCommand command);

    List<TranslationProviderInfo> providers();
}
