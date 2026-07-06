/**
 * HTTP 协议层（对齐 im-auth）：
 *
 * <ul>
 *   <li>{@link com.xy.lucky.business.api.dto} — 入参 DTO；</li>
 *   <li>{@link com.xy.lucky.business.api.vo} — 出参 VO；</li>
 *   <li>{@link com.xy.lucky.business.api.validation} — 校验分组。</li>
 * </ul>
 *
 * <p>PO ↔ API 映射仅在 {@link com.xy.lucky.business.domain.mapper}；Controller 直调 Service，无 api.mapper 装配层。
 */
package com.xy.lucky.business.api;
