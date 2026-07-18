package com.xy.lucky.rpc.api.database.sticker;

import com.xy.lucky.domain.po.ImUserStickerPo;

import java.util.List;

/**
 * 用户收藏表情持久化 Dubbo 服务（im-database 提供，im-business 消费）。
 */
public interface ImUserStickerDubboService {

    /** 按用户查询收藏，sort 升序、其次时间倒序 */
    List<ImUserStickerPo> listByUser(Long userId);

    /** 用户当前收藏数（用于上限校验） */
    long countByUser(Long userId);

    /** 用户收藏当前最大 sort（无则 0） */
    int findMaxSortByUser(Long userId);

    /** 新增或更新（id 为空则插入并生成 UUID），返回保存后的 PO */
    ImUserStickerPo persist(ImUserStickerPo po);

    /** 按主键 + 归属用户删除（防越权删他人收藏），返回是否删除 */
    boolean removeByIdAndUser(String id, Long userId);
}
