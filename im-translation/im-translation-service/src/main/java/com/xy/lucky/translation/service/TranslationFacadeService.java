package com.xy.lucky.translation.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.rpc.api.translation.dto.TranslationCommand;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.dto.TranslationResult;
import com.xy.lucky.translation.api.dto.TranslationPageQuery;
import com.xy.lucky.translation.api.vo.TranslationVo;

import java.util.List;

public interface TranslationFacadeService {

    TranslationResult translate(TranslationCommand command);

    IPage<TranslationVo> page(TranslationPageQuery query);

    List<TranslationProviderInfo> providers();

    void delete(Long id);

    void deleteBatch(List<Long> ids);
}
