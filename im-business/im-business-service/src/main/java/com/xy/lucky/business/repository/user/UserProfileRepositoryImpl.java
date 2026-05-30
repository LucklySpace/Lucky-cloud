package com.xy.lucky.business.repository.user;

import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * {@link UserProfileRepository} 的默认实现，委托 {@link ImUserDataDubboService}。
 */
@Repository
public class UserProfileRepositoryImpl implements UserProfileRepository {

    @DubboReference
    private ImUserDataDubboService userDataDubboService;

    @Override
    public ImUserDataPo findByUserId(Long userId) {
        return userDataDubboService.queryOne(userId);
    }

    @Override
    public List<ImUserDataPo> findByUserIds(List<Long> userIds) {
        return userDataDubboService.queryListByIds(userIds);
    }

    @Override
    public boolean create(ImUserDataPo po) {
        return Boolean.TRUE.equals(userDataDubboService.create(po));
    }

    @Override
    public boolean modify(ImUserDataPo po) {
        return Boolean.TRUE.equals(userDataDubboService.modify(po));
    }

    @Override
    public boolean removeByUserId(Long userId) {
        return Boolean.TRUE.equals(userDataDubboService.removeOne(userId));
    }
}
