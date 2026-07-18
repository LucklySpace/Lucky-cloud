package com.xy.lucky.rpc.api.database.call;

import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;

import java.util.List;

/**
 * 通话记录持久化 Dubbo 服务。im-live 在通话结束时调用：先存 CDR 拿到自增 id，
 * 再以该 id 批量存参与者明细（同一事务由实现方保证）。
 */
public interface ImCallRecordDubboService {

    /**
     * 存一条通话记录（CDR）并回填/返回自增主键 id。
     *
     * @return 生成的通话记录 id；失败返回 null
     */
    Long saveCallRecord(ImCallRecordPo record);

    /** 批量存参与者进出明细（call_record_id 由调用方用 saveCallRecord 的返回值填好）。 */
    Boolean saveParticipants(List<ImCallParticipantPo> participants);

    /**
     * 一次性存 CDR + 明细（同事务）。参与者的 callRecordId 由实现方在拿到 CDR id 后统一回填，
     * 调用方无需自己串联，避免部分成功。
     *
     * @return 生成的通话记录 id；失败返回 null
     */
    Long saveCallWithParticipants(ImCallRecordPo record, List<ImCallParticipantPo> participants);
}
