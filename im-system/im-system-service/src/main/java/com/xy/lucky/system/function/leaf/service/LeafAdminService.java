package com.xy.lucky.system.function.leaf.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.leaf.domain.IdMetaInfoPo;
import com.xy.lucky.system.function.leaf.dto.LeafBizKeyVo;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentQuery;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentResetRequest;
import com.xy.lucky.system.function.leaf.mapper.IdMetaInfoAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LeafAdminService {

    private final IdMetaInfoAdminMapper idMetaInfoMapper;

    public Page<IdMetaInfoPo> pageSegments(LeafSegmentQuery query) {
        QueryWrapper<IdMetaInfoPo> wrapper = new QueryWrapper<IdMetaInfoPo>().orderByAsc("id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "id");
        return AdminPageSupport.page(idMetaInfoMapper, wrapper, query);
    }

    public IdMetaInfoPo getSegment(String id) {
        return idMetaInfoMapper.selectById(id);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveSegment(IdMetaInfoPo request) {
        request.setUpdateTime(LocalDateTime.now());
        if (request.getVersion() == null) {
            request.setVersion(0);
        }
        return idMetaInfoMapper.selectById(request.getId()) == null
                ? idMetaInfoMapper.insert(request) > 0
                : idMetaInfoMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean resetSegment(LeafSegmentResetRequest request) {
        IdMetaInfoPo po = idMetaInfoMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("Leaf 号段不存在");
        }
        po.setMaxId(request.maxId());
        if (request.step() != null && request.step() > 0) {
            po.setStep(request.step());
        }
        po.setUpdateTime(LocalDateTime.now());
        return idMetaInfoMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteSegment(String id) {
        return idMetaInfoMapper.deleteById(id) > 0;
    }

    public List<LeafBizKeyVo> bizKeys() {
        return List.of(
                new LeafBizKeyVo("private:message:id", "私聊消息 ID", "snowflake", "message"),
                new LeafBizKeyVo("group:message:id", "群聊消息 ID", "snowflake", "message"),
                new LeafBizKeyVo("group:action:id", "群动作消息 ID", "snowflake", "message"),
                new LeafBizKeyVo("message:action:id", "消息动作 ID", "snowflake", "message"),
                new LeafBizKeyVo("video:message:id", "视频消息 ID", "snowflake", "message"),
                new LeafBizKeyVo("chat:id", "会话 Chat ID", "snowflake", "message"),
                new LeafBizKeyVo("session:id", "会话 Session ID", "snowflake", "message"),
                new LeafBizKeyVo("group:id", "群 ID", "snowflake", "group"),
                new LeafBizKeyVo("group:member:id", "群成员 ID", "snowflake", "group"),
                new LeafBizKeyVo("group:member:sort:id", "群成员排序 ID", "snowflake", "group"),
                new LeafBizKeyVo("group:invite:id", "入群邀请 ID", "snowflake", "group"),
                new LeafBizKeyVo("group:notice:id", "群公告 ID", "snowflake", "group"),
                new LeafBizKeyVo("friend:apply:id", "好友申请 ID", "snowflake", "relationship"),
                new LeafBizKeyVo("friend:request:id", "好友请求 ID", "snowflake", "relationship"),
                new LeafBizKeyVo("friendship:id", "好友关系 ID", "snowflake", "relationship"),
                new LeafBizKeyVo("offline:message:id", "离线消息 ID", "snowflake", "message"),
                new LeafBizKeyVo("outbox:id", "消息 Outbox ID", "snowflake", "message"),
                new LeafBizKeyVo("token:id", "登录令牌 ID", "snowflake", "auth"),
                new LeafBizKeyVo("correlation:id", "链路关联 ID", "snowflake", "trace"),
                new LeafBizKeyVo("oss:upload:id", "OSS 上传 ID", "uuid", "oss"),
                new LeafBizKeyVo("oss:object:id", "OSS 对象 Key Token", "uuid", "oss")
        );
    }
}
