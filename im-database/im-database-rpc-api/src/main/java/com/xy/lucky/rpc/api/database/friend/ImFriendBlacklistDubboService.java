package com.xy.lucky.rpc.api.database.friend;

import com.xy.lucky.domain.po.ImFriendBlacklistPo;

import java.util.List;

/**
 * 好友黑名单 Dubbo 服务接口。
 * <p>
 * 拉黑单向：所有查询都以 userId（拉黑人，亦为分片键）为维度。
 */
public interface ImFriendBlacklistDubboService {

    /**
     * 查询某人的黑名单列表。
     *
     * @param userId 拉黑人
     * @return 黑名单记录（不含已过期的临时拉黑）
     */
    List<ImFriendBlacklistPo> queryList(Long userId);

    /**
     * 查询单条拉黑记录。
     *
     * @param userId   拉黑人
     * @param targetId 被拉黑人
     * @return 记录，不存在或已过期返回 null
     */
    ImFriendBlacklistPo queryOne(Long userId, Long targetId);

    /**
     * 批量判断是否被拉黑（用于联系人列表一次性过滤，避免 N 次查询）。
     *
     * @param userId    拉黑人
     * @param targetIds 待判定的对象
     * @return 其中已被拉黑的 id
     */
    List<Long> queryBlockedIds(Long userId, List<Long> targetIds);

    /**
     * 新增拉黑。
     *
     * @param po 记录
     * @return 是否成功
     */
    Boolean create(ImFriendBlacklistPo po);

    /**
     * 解除拉黑（软删）。
     *
     * @param userId   拉黑人
     * @param targetId 被拉黑人
     * @return 是否成功
     */
    Boolean removeOne(Long userId, Long targetId);
}
