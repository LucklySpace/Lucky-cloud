package com.xy.lucky.system.function.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordTypePo;
import com.xy.lucky.system.function.content.dto.SensitiveWordImportRequest;
import com.xy.lucky.system.function.content.dto.SensitiveWordQuery;
import com.xy.lucky.system.function.content.dto.SensitiveWordTypeQuery;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordAdminMapper;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordTypeAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SensitiveWordAdminService {

    private static final short STATUS_DISABLED = 0;
    private static final short STATUS_ENABLED = 1;
    private static final short MATCH_EXACT = 1;
    private static final short MATCH_FUZZY = 2;
    private static final short ACTION_INTERCEPT = 1;
    private static final short ACTION_REPLACE = 2;
    private static final short ACTION_REVIEW = 3;
    private static final int MAX_WORD_LENGTH = 128;
    private static final int MAX_IMPORT_WORDS = 10_000;

    private final ImSensitiveWordAdminMapper wordMapper;
    private final ImSensitiveWordTypeAdminMapper typeMapper;
    private final SensitiveWordPublisher sensitiveWordPublisher;
    private final SensitiveWordHitStats sensitiveWordHitStats;

    public Page<ImSensitiveWordPo> pageWords(SensitiveWordQuery query) {
        QueryWrapper<ImSensitiveWordPo> wrapper = new QueryWrapper<ImSensitiveWordPo>()
                .eq(query.typeId() != null, "type_id", query.typeId())
                .eq(query.status() != null, "status", query.status())
                .eq(query.matchType() != null, "match_type", query.matchType())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "word", "replace_word");
        Page<ImSensitiveWordPo> page = AdminPageSupport.page(wordMapper, wrapper, query);
        sensitiveWordHitStats.apply(page.getRecords());
        return page;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveWord(ImSensitiveWordPo request) {
        if (request == null) {
            throw new IllegalArgumentException("敏感词请求不能为空");
        }
        boolean creating = request.getId() == null;
        ImSensitiveWordPo previous = !creating && StringUtils.hasText(request.getWord())
                ? wordMapper.selectById(request.getId()) : null;
        if (creating && !StringUtils.hasText(request.getWord())) {
            throw new IllegalArgumentException("敏感词不能为空");
        }
        if (creating && request.getTypeId() == null) {
            throw new IllegalArgumentException("敏感词分类不能为空");
        }
        if (StringUtils.hasText(request.getWord())) {
            request.setWord(normalizeWord(request.getWord()));
            QueryWrapper<ImSensitiveWordPo> duplicate = new QueryWrapper<ImSensitiveWordPo>()
                    .eq("word", request.getWord())
                    .ne(!creating, "id", request.getId());
            Long exists = wordMapper.selectCount(duplicate);
            if (exists != null && exists > 0) {
                throw new IllegalStateException("敏感词已存在：" + request.getWord());
            }
        }
        if (request.getReplaceWord() != null && request.getReplaceWord().length() > MAX_WORD_LENGTH) {
            throw new IllegalArgumentException("替换词长度不能超过 " + MAX_WORD_LENGTH + " 个字符");
        }
        if (request.getTypeId() != null) {
            requireType(request.getTypeId());
        }
        if (request.getMatchType() != null) {
            requireRange(request.getMatchType(), MATCH_EXACT, MATCH_FUZZY, "匹配方式");
        }
        if (request.getStatus() != null) {
            requireRange(request.getStatus(), STATUS_DISABLED, STATUS_ENABLED, "词条状态");
        }
        if (creating) {
            request.setMatchType(request.getMatchType() == null ? MATCH_EXACT : request.getMatchType());
            request.setStatus(request.getStatus() == null ? STATUS_ENABLED : request.getStatus());
            request.setHitCount(0L);
        } else {
            // 命中次数只能由运行时统计链路维护，禁止普通编辑接口覆盖。
            request.setHitCount(null);
        }
        boolean ok = creating ? wordMapper.insert(request) > 0 : wordMapper.updateById(request) > 0;
        if (ok && previous != null && !Objects.equals(previous.getWord(), request.getWord())) {
            // 改词后旧规范词不会再产生命中，清理旧统计避免 Redis hash 泄漏。
            sensitiveWordHitStats.remove(previous.getWord());
        }
        sensitiveWordPublisher.publishAfterCommit();
        return ok;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteWord(Long id) {
        ImSensitiveWordPo existing = wordMapper.selectById(id);
        boolean ok = wordMapper.deleteById(id) > 0;
        if (ok && existing != null) {
            sensitiveWordHitStats.remove(existing.getWord());
        }
        sensitiveWordPublisher.publishAfterCommit();
        return ok;
    }

    /** 批量导入敏感词：去空、去重、跳过库中已存在（同分类同词），返回实际新增条数。 */
    @Transactional(transactionManager = "imTransactionManager")
    public int importWords(SensitiveWordImportRequest request) {
        if (request.words() == null || request.words().isEmpty()) {
            return 0;
        }
        requireType(request.typeId());
        short matchType = request.matchType() == null ? MATCH_EXACT : request.matchType();
        short status = request.status() == null ? STATUS_ENABLED : request.status();
        requireRange(matchType, MATCH_EXACT, MATCH_FUZZY, "匹配方式");
        requireRange(status, STATUS_DISABLED, STATUS_ENABLED, "词条状态");
        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : request.words()) {
            if (StringUtils.hasText(raw)) {
                normalized.add(normalizeWord(raw));
                if (normalized.size() > MAX_IMPORT_WORDS) {
                    throw new IllegalArgumentException("单次最多导入 " + MAX_IMPORT_WORDS + " 个敏感词");
                }
            }
        }
        if (normalized.isEmpty()) {
            return 0;
        }
        Set<String> existing = new HashSet<>();
        List<String> candidates = List.copyOf(normalized);
        for (int from = 0; from < candidates.size(); from += 500) {
            List<String> batch = candidates.subList(from, Math.min(from + 500, candidates.size()));
            wordMapper.selectList(new QueryWrapper<ImSensitiveWordPo>().select("word").in("word", batch))
                    .stream().map(ImSensitiveWordPo::getWord).filter(StringUtils::hasText).forEach(existing::add);
        }
        int inserted = 0;
        for (String word : candidates) {
            if (existing.contains(word)) {
                continue;
            }
            ImSensitiveWordPo po = new ImSensitiveWordPo()
                    .setWord(word)
                    .setTypeId(request.typeId())
                    .setMatchType(matchType)
                    .setStatus(status)
                    .setHitCount(0L);
            wordMapper.insert(po);
            inserted++;
        }
        if (inserted > 0) {
            sensitiveWordPublisher.publishAfterCommit();
        }
        return inserted;
    }

    public Page<ImSensitiveWordTypePo> pageTypes(SensitiveWordTypeQuery query) {
        QueryWrapper<ImSensitiveWordTypePo> wrapper = new QueryWrapper<ImSensitiveWordTypePo>()
                .eq(query.actionType() != null, "action_type", query.actionType())
                .eq(query.level() != null, "level", query.level())
                .eq(query.status() != null, "status", query.status())
                .orderByAsc("level")
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "type_code", "type_name", "description");
        return AdminPageSupport.page(typeMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveType(ImSensitiveWordTypePo request) {
        if (request == null) {
            throw new IllegalArgumentException("敏感词分类请求不能为空");
        }
        if (StringUtils.hasText(request.getTypeCode())) {
            request.setTypeCode(request.getTypeCode().trim().toUpperCase(java.util.Locale.ROOT));
            requireMaxLength(request.getTypeCode(), 32, "分类编码");
        }
        if (StringUtils.hasText(request.getTypeName())) {
            request.setTypeName(request.getTypeName().trim());
            requireMaxLength(request.getTypeName(), 64, "分类名称");
        }
        if (request.getDescription() != null) {
            requireMaxLength(request.getDescription(), 255, "分类说明");
        }
        if (request.getActionType() != null) {
            requireRange(request.getActionType(), ACTION_INTERCEPT, ACTION_REVIEW, "处置动作");
        }
        if (request.getStatus() != null) {
            requireRange(request.getStatus(), STATUS_DISABLED, STATUS_ENABLED, "分类状态");
        }
        if (request.getId() == null) {
            if (!StringUtils.hasText(request.getTypeName())) {
                throw new IllegalArgumentException("分类名称不能为空");
            }
            if (!StringUtils.hasText(request.getTypeCode())) {
                request.setTypeCode(UUID.randomUUID().toString().replace("-", ""));
            }
            request.setActionType(request.getActionType() == null ? ACTION_INTERCEPT : request.getActionType());
            request.setLevel(request.getLevel() == null ? 1 : request.getLevel());
            request.setStatus(request.getStatus() == null ? STATUS_ENABLED : request.getStatus());
            boolean created = typeMapper.insert(request) > 0;
            sensitiveWordPublisher.publishAfterCommit();
            return created;
        }
        boolean updated = typeMapper.updateById(request) > 0;
        // 类型处置(action_type)变化会改变拦截库归属，需重新发布
        sensitiveWordPublisher.publishAfterCommit();
        return updated;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteType(Long id) {
        Long words = wordMapper.selectCount(new QueryWrapper<ImSensitiveWordPo>().eq("type_id", id));
        if (words != null && words > 0) {
            throw new IllegalStateException("该分类下仍有敏感词，请先迁移或删除词条");
        }
        boolean ok = typeMapper.deleteById(id) > 0;
        sensitiveWordPublisher.publishAfterCommit();
        return ok;
    }

    private ImSensitiveWordTypePo requireType(Long typeId) {
        ImSensitiveWordTypePo type = typeMapper.selectById(typeId);
        if (type == null) {
            throw new IllegalArgumentException("敏感词分类不存在：" + typeId);
        }
        return type;
    }

    private static String normalizeWord(String raw) {
        String word = raw.trim();
        if (word.isEmpty()) {
            throw new IllegalArgumentException("敏感词不能为空");
        }
        if (word.length() > MAX_WORD_LENGTH) {
            throw new IllegalArgumentException("敏感词长度不能超过 " + MAX_WORD_LENGTH + " 个字符");
        }
        return word;
    }

    private static void requireRange(short value, short min, short max, String field) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(field + "取值非法：" + value);
        }
    }

    private static void requireMaxLength(String value, int max, String field) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(field + "长度不能超过 " + max + " 个字符");
        }
    }
}
