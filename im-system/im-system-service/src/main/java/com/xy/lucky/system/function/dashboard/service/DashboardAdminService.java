package com.xy.lucky.system.function.dashboard.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.dashboard.dto.DashboardOverviewVo;
import com.xy.lucky.system.function.group.mapper.ImGroupAdminMapper;
import com.xy.lucky.system.function.leaf.mapper.IdMetaInfoAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImGroupMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImPrivateMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImSessionAdminMapper;
import com.xy.lucky.system.function.monitor.dto.MonitorOverviewVo;
import com.xy.lucky.system.function.monitor.service.MonitorAdminService;
import com.xy.lucky.system.function.notice.mapper.ImSystemNoticeAdminMapper;
import com.xy.lucky.system.function.oss.mapper.ImOssFileAdminMapper;
import com.xy.lucky.system.function.sticker.mapper.StickerAdminMapper;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DashboardAdminService {

    private final ImUserAdminMapper userMapper;
    private final ImGroupAdminMapper groupMapper;
    private final ImPrivateMessageAdminMapper privateMessageMapper;
    private final ImGroupMessageAdminMapper groupMessageMapper;
    private final ImSessionAdminMapper sessionMapper;
    private final ImOssFileAdminMapper ossFileMapper;
    private final StickerAdminMapper stickerMapper;
    private final ImSystemNoticeAdminMapper systemNoticeMapper;
    private final IdMetaInfoAdminMapper leafMetaInfoMapper;
    private final MonitorAdminService monitorAdminService;

    public DashboardOverviewVo overview() {
        long privateMessages = count(privateMessageMapper);
        long groupMessages = count(groupMessageMapper);
        MonitorOverviewVo monitor = monitorAdminService.overview();
        return new DashboardOverviewVo(
                count(userMapper),
                count(groupMapper),
                privateMessages,
                groupMessages,
                privateMessages + groupMessages,
                count(sessionMapper),
                count(ossFileMapper),
                count(stickerMapper),
                count(systemNoticeMapper),
                count(leafMetaInfoMapper),
                monitor.serviceCount(),
                monitor.instanceCount(),
                monitor.connectNodes(),
                monitor.connections()
        );
    }

    private long count(BaseMapper<?> mapper) {
        Long total = mapper.selectCount(null);
        return total == null ? 0L : total;
    }
}
