package com.xy.lucky.rpc.api.database.sticker;

import com.xy.lucky.domain.po.StickerPo;

import java.util.Collection;
import java.util.List;

/**
 * 表情条目持久化 Dubbo 服务（im-database 提供，im-business 消费）。
 * 覆盖原 im-platform StickerRepository(JPA) 的全部查询/写入语义。
 */
public interface ImStickerDubboService {

    /** 按包 ID 查询表情，按 sort 升序 */
    List<StickerPo> findByPackIdOrderBySort(String packId);

    /** 按包 ID + 名称查询，不存在返回 null */
    StickerPo findByPackIdAndName(String packId, String name);

    /** 包内当前最大 sort（无则 0） */
    int findMaxSortByPackId(String packId);

    /** 按主键查询，不存在返回 null */
    StickerPo findById(String id);

    /** 按主键批量查询（高并发下合并多条表情消息的解析），入参为空返回空列表 */
    List<StickerPo> findByIds(Collection<String> ids);

    /** 新增或更新（id 为空则插入并生成 UUID），返回保存后的 PO。命名避开 MyBatis-Plus ServiceImpl.save(T) */
    StickerPo persist(StickerPo po);

    /** 按主键删除，返回是否删除成功 */
    boolean removeById(String id);
}
