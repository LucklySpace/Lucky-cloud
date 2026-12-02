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

    /** 关键词搜索单页上限：找人场景无分页参数，硬性截断防全表扫描/超大响应。 */
    static final int SEARCH_LIMIT = 20;

    @Override
    public List<ImUserDataPo> queryByKeyword(String keyword) {
        // 只投影公开资料列：user_extra 是私有扩展信息，搜索结果不下发
        var wrapper = Wrappers.<ImUserDataPo>lambdaQuery()
                .select(ImUserDataPo::getUserId, ImUserDataPo::getNickname, ImUserDataPo::getAvatar, ImUserDataPo::getGender,
                        ImUserDataPo::getBirthday, ImUserDataPo::getLocation);
        try {
            Long userId = Long.parseLong(keyword);
            wrapper.eq(ImUserDataPo::getUserId, userId);
        } catch (NumberFormatException ignored) {
            wrapper.like(ImUserDataPo::getNickname, escapeLike(keyword));
        }
        return super.list(wrapper.last("limit " + SEARCH_LIMIT));
    }

    /**
     * LIKE 通配符转义：用户输入的 {@code %}/{@code _} 应按字面匹配，否则「_」会命中任意单字符、「%」全表命中。
     * PostgreSQL LIKE 默认转义符即反斜杠，无需再显式 ESCAPE。
     */
    static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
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
