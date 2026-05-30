/**
 * im-business-service：IM 业务编排层（用户资料、会话、关系链、群组等）。
 *
 * <p>分层约定：
 * <ul>
 *   <li>{@code controller}：仅负责协议适配、参数校验与线程调度，不直接访问 RPC/DB。</li>
 *   <li>{@code api.dto}：面向 HTTP 的请求/响应 DTO，与领域 {@code domain.dto} 解耦，便于演进与文档化。</li>
 *   <li>{@code service}：业务流程、分布式锁、幂等与跨领域编排。</li>
 *   <li>{@code repository}：数据访问网关，封装 Dubbo 持久化服务调用，供 Service 复用与单测替换。</li>
 * </ul>
 *
 * <p>即时通讯场景注意：会话与关系链接口需考虑增量同步（sequence/cursor）、并发写与最终一致性。
 */
package com.xy.lucky.business;
