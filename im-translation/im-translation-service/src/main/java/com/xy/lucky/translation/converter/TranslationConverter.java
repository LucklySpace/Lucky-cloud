package com.xy.lucky.translation.converter;

import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.translation.api.dto.TranslationRequest;
import com.xy.lucky.translation.api.vo.TranslationVo;
import com.xy.lucky.translation.domain.MessageTranslationPo;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface TranslationConverter {

    TranslationCommand toCommand(TranslationRequest request);

    TranslationVo toVo(MessageTranslationPo po);
}
