package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImUserDataMapper;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImUserDataService extends ServiceImpl<ImUserDataMapper, ImUserDataPo>
        implements ImUserDataDubboService {

    public List<ImUserDataPo> queryList() {
        return super.list();
    }

    @Override
    public ImUserDataPo queryOne(Long userId) {
        return super.getById(userId);
    }

    @Override
    public List<ImUserDataPo> queryByKeyword(String keyword) {
        var wrapper = Wrappers.<ImUserDataPo>lambdaQuery()
                .select(ImUserDataPo::getUserId, ImUserDataPo::getNickname, ImUserDataPo::getAvatar, ImUserDataPo::getGender,
                        ImUserDataPo::getBirthday, ImUserDataPo::getLocation, ImUserDataPo::getUserExtra);
        try {
            Long userId = Long.parseLong(keyword);
            wrapper.eq(ImUserDataPo::getUserId, userId);
        } catch (NumberFormatException ignored) {
            wrapper.like(ImUserDataPo::getNickname, keyword);
        }
        return super.list(wrapper);
    }

    @Override
    public List<ImUserDataPo> queryListByIds(List<Long> userIdList) {
        return super.listByIds(userIdList);
    }


    @Override
    public Boolean create(ImUserDataPo userDataPo) {
        return super.save(userDataPo);
    }


    @Override
    public Boolean createBatch(List<ImUserDataPo> userDataPoList) {
        return super.saveBatch(userDataPoList);
    }

    @Override
    public Boolean modify(ImUserDataPo userDataPo) {
        return super.updateById(userDataPo);
    }

    @Override
    public Boolean removeOne(Long userId) {
        return super.removeById(userId);
    }
}
