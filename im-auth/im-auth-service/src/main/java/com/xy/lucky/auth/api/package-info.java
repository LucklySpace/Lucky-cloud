/**
 * 认证服务 HTTP 协议层。
 *
 * <ul>
 *   <li>{@link com.xy.lucky.auth.api.dto} — 入参 DTO（含 OAuth2 {@code *Dto} record）；</li>
 *   <li>{@link com.xy.lucky.auth.api.vo} — 出参 VO；</li>
 *   <li>{@link com.xy.lucky.auth.domain.dto} — 服务内部传输对象（如令牌对、授权码缓存结构）；</li>
 *   <li>{@link com.xy.lucky.auth.domain.model} — 领域模型；</li>
 *   <li>{@link com.xy.lucky.auth.domain.dataobject} — 与持久化对齐的 DO（如有）。</li>
 * </ul>
 */
package com.xy.lucky.auth.api;
