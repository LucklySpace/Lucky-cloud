package com.xy.lucky.push.service;

import com.xy.lucky.push.api.vo.PushProviderVo;

import java.util.List;

/**
 * 汇总各厂商推送通道的运行状态。
 *
 * <p>这里只暴露配置完整性和运行状态，不暴露任何密钥、Token、p8 或
 * service-account 内容。</p>
 */
public interface PushProviderService {

    List<PushProviderVo> listProviders();
}
