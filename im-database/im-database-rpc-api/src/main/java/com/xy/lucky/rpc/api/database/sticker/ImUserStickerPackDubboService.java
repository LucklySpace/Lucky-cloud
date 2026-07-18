package com.xy.lucky.rpc.api.database.sticker;

import java.util.List;

/**
 * 用户收藏表情包（用户↔平台包 关联）持久化 Dubbo 服务（im-database 提供，im-business 消费）。
 */
public interface ImUserStickerPackDubboService {

    /** 用户收藏的表情包 ID，按收藏 sort 升序 */
    List<String> listPackIds(Long userId);

    /** 是否已收藏 */
    boolean isCollected(Long userId, String packId);

    /** 收藏数（用于上限校验） */
    long countByUser(Long userId);

    /** 收藏一个包：已存在则幂等返回 false；否则按 max(sort)+1 插入并返回 true */
    boolean collect(Long userId, String packId);

    /** 取消收藏，返回是否删除 */
    boolean uncollect(Long userId, String packId);
}
