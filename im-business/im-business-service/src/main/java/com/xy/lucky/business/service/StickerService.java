package com.xy.lucky.business.service;

import com.xy.lucky.business.api.vo.sticker.StickerPackVo;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.business.api.vo.sticker.StickerRespVo;
import com.xy.lucky.business.api.vo.sticker.StickerVo;
import com.xy.lucky.business.domain.mapper.StickerVoMapper;
import com.xy.lucky.business.exception.StickerException;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import com.xy.lucky.rpc.api.database.sticker.ImStickerDubboService;
import com.xy.lucky.rpc.api.database.sticker.ImStickerPackDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 表情包「使用端」服务（用户侧只读）。
 * <p>职责拆分：表情包「管理端」（创建/上传/封面/启用/删除等运营 CRUD）保留在 im-platform（JPA 直连 + 本地 OSS）；
 * im-business 仅提供用户查询/浏览/下载，持久化经 im-database Dubbo 读取同一批表情表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StickerService {

    @DubboReference
    private ImStickerPackDubboService stickerPackDubboService;

    @DubboReference
    private ImStickerDubboService stickerDubboService;

    private final StickerVoMapper stickerVoMapper;

    /**
     * 列出所有表情包（按热度）
     */
    public List<StickerPackVo> listPacks() {
        return stickerPackDubboService.findAllOrderByHeatDesc().stream()
                .map(stickerVoMapper::toVo)
                .collect(Collectors.toList());
    }

    /**
     * 列出指定表情包中的所有表情
     */
    public List<StickerVo> listStickers(String packId) {
        return stickerDubboService.findByPackIdOrderBySort(packId).stream()
                .map(stickerVoMapper::toVo)
                .collect(Collectors.toList());
    }

    /**
     * 查询表情包详情（含表情列表）
     */
    public StickerRespVo getPackId(String packId) {
        StickerPackPo pack = stickerPackDubboService.findById(packId);
        if (pack == null) {
            throw new StickerException(ResultCode.STICKER_NOT_FOUND, "表情包不存在");
        }
        StickerRespVo vo = stickerVoMapper.toRespVo(pack);
        List<StickerVo> list = stickerDubboService.findByPackIdOrderBySort(packId)
                .stream().map(stickerVoMapper::toVo).toList();
        if (!list.isEmpty()) {
            vo.setStickers(list);
        }
        return vo;
    }

    /**
     * 查询单个表情详情（含 url）
     */
    public StickerVo getSticker(String emojiId) {
        StickerPo emo = stickerDubboService.findById(emojiId);
        if (emo == null) {
            throw new StickerException(ResultCode.STICKER_ITEM_NOT_FOUND, "表情不存在");
        }
        return stickerVoMapper.toVo(emo);
    }

    /**
     * 获取表情：热度自增并 302 重定向到对象 URL（用户使用统计）。
     */
    public ResponseEntity<Void> downloadSticker(String emojiId) {
        StickerPo emo = stickerDubboService.findById(emojiId);
        if (emo == null) {
            throw new StickerException(ResultCode.STICKER_ITEM_NOT_FOUND, "表情不存在");
        }
        try {
            stickerPackDubboService.incrementHeat(emo.getPackId(), 1L);
        } catch (Exception e) {
            log.warn("热度更新失败 packId={} err={}", emo.getPackId(), e.getMessage());
        }
        if (!StringUtils.hasText(emo.getUrl())) {
            throw new StickerException(ResultCode.STICKER_ITEM_NOT_FOUND, "表情 URL 不存在");
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(emo.getUrl())).build();
    }
}
