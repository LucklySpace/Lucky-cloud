/**
 * 数据访问层（Repository / Gateway）：对 RPC 型“数据库服务”的统一封装。
 *
 * <p>职责边界：
 * <ul>
 *   <li>仅包含 I/O 与远程调用，不包含业务流程判断（审批规则、权限推导等放在 {@code service}）。</li>
 *   <li>方法命名以业务语义为主（如 {@code findGroup}），避免泄漏底层 RPC 接口细节。</li>
 *   <li>返回值尽量使用 JDK 标准类型或领域 PO，由上层负责组装 VO/DTO。</li>
 * </ul>
 */
package com.xy.lucky.business.repository;
