package com.xy.lucky.system.function.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordTypePo;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordAdminMapper;
import com.xy.lucky.system.function.content.mapper.ImSensitiveWordTypeAdminMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 敏感词库发布器：把敏感词快照写入 Redis，供 im-message 等消费端过滤读取。发布三套集合：
 * <ul>
 *   <li>{@link #WORDS_KEY} 替换库：处置=替换的启用词；</li>
 *   <li>{@link #BLOCK_KEY} 拦截库：处置=拦截或审核的启用词；审核闭环完成前按 fail-closed 拒发。</li>
 *   <li>{@link #REVIEW_KEY} 审核库：保留给内容审核链路消费。</li>
 * </ul>
 * 词条量小、变更低频：每套用临时键 + rename 原子替换，避免读到中间态。发布失败仅告警，不影响管理端 CRUD。
 * 键名须与消费端（im-message RedisSetSensitiveWordProvider / SensitiveWordFilterConfig）一致。
 * <p>
 * {@code action_type} 统一为 1=拦截 / 2=替换 / 3=审核。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SensitiveWordPublisher {

    /** 替换库键（处置=替换的词）。 */
    public static final String WORDS_KEY = "im:sensitive:words";
    /** 拦截库键（处置=拦截的词）。 */
    public static final String BLOCK_KEY = "im:sensitive:words:block";
    /** 审核词库键。 */
    public static final String REVIEW_KEY = "im:sensitive:words:review";
    public static final String RULES_WORDS_KEY = "im:sensitive:rules:mask";
    public static final String RULES_BLOCK_KEY = "im:sensitive:rules:block";
    public static final String RULES_REVIEW_KEY = "im:sensitive:rules:review";

    private static final short STATUS_ENABLED = 1;
    /** 处置=拦截（以管理端 UI 取值为准）。 */
    private static final short ACTION_INTERCEPT = 1;
    private static final short ACTION_REPLACE = 2;
    private static final short ACTION_REVIEW = 3;

    private final ImSensitiveWordAdminMapper wordMapper;
    private final ImSensitiveWordTypeAdminMapper typeMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    /** 启动就绪后发布一次，保证消费端能拿到当前词库。 */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        publish();
    }

    /** 在当前事务提交后发布；无事务则立即发布——避免回滚后发布出脏词库。 */
    public void publishAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish();
                }
            });
        } else {
            publish();
        }
    }

    public void publish() {
        try {
            Map<Short, Set<String>> rules = loadEnabledRules();
            Set<String> replacements = rules.getOrDefault(ACTION_REPLACE, Set.of());
            // 审核闭环尚未返回异步放行结果前按 fail-closed 处理，避免“审核”分类实际直接放行。
            Set<String> blocked = new HashSet<>(rules.getOrDefault(ACTION_INTERCEPT, Set.of()));
            Set<String> reviews = rules.getOrDefault(ACTION_REVIEW, Set.of());
            blocked.addAll(reviews);

            // v2 保存完整规则；旧键继续发布纯文本，确保旧消息节点滚动升级期间仍能过滤。
            writeSet(RULES_WORDS_KEY, replacements);
            writeSet(RULES_BLOCK_KEY, blocked);
            writeSet(RULES_REVIEW_KEY, reviews);
            writeSet(WORDS_KEY, extractWords(replacements));
            writeSet(BLOCK_KEY, extractWords(blocked));
            writeSet(REVIEW_KEY, extractWords(reviews));
        } catch (Exception e) {
            log.warn("发布敏感词库到 Redis 失败", e);
        }
    }

    /** 只发布“分类启用 + 词条启用 + 合法处置”的规则，并保留匹配方式和自定义替换词。 */
    private Map<Short, Set<String>> loadEnabledRules() {
        Map<Long, Short> actionByType = new HashMap<>();
        for (ImSensitiveWordTypePo type : typeMapper.selectList(new QueryWrapper<ImSensitiveWordTypePo>()
                .select("id", "action_type").eq("status", STATUS_ENABLED))) {
            if (type.getId() != null && isSupportedAction(type.getActionType())) {
                actionByType.put(type.getId(), type.getActionType());
            }
        }
        Map<Short, Set<String>> result = new HashMap<>();
        if (actionByType.isEmpty()) {
            return result;
        }
        QueryWrapper<ImSensitiveWordPo> wordsQuery = new QueryWrapper<ImSensitiveWordPo>()
                .select("word", "type_id", "match_type", "replace_word")
                .eq("status", STATUS_ENABLED)
                .in("type_id", actionByType.keySet());
        for (ImSensitiveWordPo word : wordMapper.selectList(wordsQuery)) {
            if (!StringUtils.hasText(word.getWord())) {
                continue;
            }
            Short action = actionByType.get(word.getTypeId());
            if (action == null) {
                continue;
            }
            short matchType = word.getMatchType() != null && word.getMatchType() == 2 ? (short) 2 : (short) 1;
            String replaceWord = action == ACTION_REPLACE && StringUtils.hasLength(word.getReplaceWord())
                    ? word.getReplaceWord() : null;
            result.computeIfAbsent(action, ignored -> new HashSet<>())
                    .add(serializeRule(new PublishedRule(word.getWord().trim(), matchType, replaceWord)));
        }
        return result;
    }

    private boolean isSupportedAction(Short action) {
        return action != null && (action == ACTION_INTERCEPT || action == ACTION_REPLACE || action == ACTION_REVIEW);
    }

    private String serializeRule(PublishedRule rule) {
        try {
            return objectMapper.writeValueAsString(rule);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化敏感词规则失败", e);
        }
    }

    private Set<String> extractWords(Set<String> serializedRules) {
        Set<String> words = new HashSet<>();
        for (String serialized : serializedRules) {
            try {
                String word = objectMapper.readTree(serialized).path("word").asText();
                if (StringUtils.hasText(word)) {
                    words.add(word);
                }
            } catch (JsonProcessingException malformed) {
                throw new IllegalStateException("解析已序列化敏感词规则失败", malformed);
            }
        }
        return words;
    }

    /** 原子重建集合：非空则临时键 + rename 替换，空则删除。 */
    private void writeSet(String key, Set<String> words) {
        if (words.isEmpty()) {
            stringRedisTemplate.delete(key);
        } else {
            String tmpKey = key + ":tmp:" + UUID.randomUUID().toString().replace("-", "");
            stringRedisTemplate.opsForSet().add(tmpKey, words.toArray(String[]::new));
            stringRedisTemplate.rename(tmpKey, key);
        }
        log.info("发布敏感词库到 Redis[{}]: {} 条", key, words.size());
    }

    private record PublishedRule(String word, short matchType, String replaceWord) {
    }
}
