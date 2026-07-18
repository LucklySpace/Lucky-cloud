package com.xy.lucky.rpc.api.database.sticker;

import com.xy.lucky.domain.po.StickerPackPo;

import java.util.Collection;
import java.util.List;

/**
 * 表情包持久化 Dubbo 服务（im-database 提供，im-business 消费）。
 * 覆盖原 im-platform StickerPackRepository(JPA) 的全部查询/写入语义。
 */
public interface ImStickerPackDubboService {

    /** 按 code 查询表情包，不存在返回 null */
    StickerPackPo findByCode(String code);

    /** 按主键查询，不存在返回 null */
    StickerPackPo findById(String id);

    /** code 是否已存在 */
    boolean existsByCode(String code);

    /** 全部表情包，按热度降序 */
    List<StickerPackPo> findAllOrderByHeatDesc();

    /** 按主键批量查询（用户收藏包的批量取详情），空入参返回空列表 */
    List<StickerPackPo> findByIds(Collection<String> ids);

    /** 热度自增 delta，返回受影响行数 */
    int incrementHeat(String id, long delta);

    /** 新增或更新（id 为空则插入并生成 UUID），返回保存后的 PO。命名避开 MyBatis-Plus ServiceImpl.save(T) */
    StickerPackPo persist(StickerPackPo po);
}
