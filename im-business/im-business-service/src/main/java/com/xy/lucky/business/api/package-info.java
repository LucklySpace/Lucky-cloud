/**
 * HTTP 网关协议层：与 {@link com.xy.lucky.business.domain} 领域模型分离。
 *
 * <ul>
 *   <li>{@link com.xy.lucky.business.api.dto} — 入参（Request Body / Query），类名以 {@code Dto} 结尾；</li>
 *   <li>{@link com.xy.lucky.business.api.vo} — 出参（Response Body），类名以 {@code Vo} 结尾；</li>
 *   <li>{@link com.xy.lucky.business.api.mapper} — API 与领域 DTO/VO 的装配。</li>
 * </ul>
 *
 * <p>持久化实体见 {@code im-database-domain} 中的 {@code *Po}；本模块领域层使用
 * {@link com.xy.lucky.business.domain.dto} / {@link com.xy.lucky.business.domain.vo}。
 */
package com.xy.lucky.business.api;
