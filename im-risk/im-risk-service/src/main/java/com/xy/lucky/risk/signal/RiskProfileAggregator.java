package com.xy.lucky.risk.signal;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 将关系边聚合为有时效的设备/IP 风险画像，避免在决策热路径执行关系查询。 */
@Component
@RequiredArgsConstructor
public class RiskProfileAggregator {

    private final JdbcTemplate jdbcTemplate;

    @Scheduled(fixedDelayString = "${lucky.im.risk.profile-aggregate-interval:5m}")
    @Transactional
    public void aggregate() {
        aggregateDevices();
        aggregateSharedIps();
    }

    private void aggregateDevices() {
        jdbcTemplate.update("""
                INSERT INTO im_risk_profile
                    (subject_type, subject_key, risk_score, risk_tags, feature_data, expire_at,
                     status, create_time, update_time)
                SELECT 'DEVICE', source_key,
                       LEAST(70, 20 + COUNT(*) * 2)::smallint,
                       ARRAY['DEVICE_CLUSTER']::text[],
                       jsonb_build_object('accountCount30d', COUNT(*)),
                       CURRENT_TIMESTAMP + INTERVAL '10 minutes', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                FROM im_risk_association
                WHERE source_type = 'DEVICE' AND target_type = 'USER'
                  AND last_seen >= CURRENT_TIMESTAMP - INTERVAL '30 days'
                GROUP BY source_key HAVING COUNT(*) >= 5
                ON CONFLICT (subject_type, subject_key)
                DO UPDATE SET risk_score = GREATEST(im_risk_profile.risk_score, EXCLUDED.risk_score),
                              risk_tags = ARRAY(SELECT DISTINCT unnest(
                                  im_risk_profile.risk_tags || EXCLUDED.risk_tags)),
                              feature_data = im_risk_profile.feature_data || EXCLUDED.feature_data,
                              expire_at = CASE WHEN im_risk_profile.expire_at IS NULL THEN NULL
                                               ELSE EXCLUDED.expire_at END,
                              update_time = CURRENT_TIMESTAMP
                """);
    }

    private void aggregateSharedIps() {
        jdbcTemplate.update("""
                INSERT INTO im_risk_profile
                    (subject_type, subject_key, risk_score, risk_tags, feature_data, expire_at,
                     status, create_time, update_time)
                SELECT 'IP', source_key,
                       LEAST(45, 10 + COUNT(*) / 5)::smallint,
                       ARRAY['SHARED_IP_CLUSTER']::text[],
                       jsonb_build_object('accountCount24h', COUNT(*)),
                       CURRENT_TIMESTAMP + INTERVAL '10 minutes', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                FROM im_risk_association
                WHERE source_type = 'IP' AND target_type = 'USER'
                  AND last_seen >= CURRENT_TIMESTAMP - INTERVAL '24 hours'
                GROUP BY source_key HAVING COUNT(*) >= 20
                ON CONFLICT (subject_type, subject_key)
                DO UPDATE SET risk_score = GREATEST(im_risk_profile.risk_score, EXCLUDED.risk_score),
                              risk_tags = ARRAY(SELECT DISTINCT unnest(
                                  im_risk_profile.risk_tags || EXCLUDED.risk_tags)),
                              feature_data = im_risk_profile.feature_data || EXCLUDED.feature_data,
                              expire_at = CASE WHEN im_risk_profile.expire_at IS NULL THEN NULL
                                               ELSE EXCLUDED.expire_at END,
                              update_time = CURRENT_TIMESTAMP
                """);
    }
}
