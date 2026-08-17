package com.xy.lucky.lbs.service;

import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.lbs.converter.LocationConverter;
import com.xy.lucky.lbs.domain.dto.NearbySearchDto;
import com.xy.lucky.lbs.domain.po.LocationHistoryPo;
import com.xy.lucky.lbs.mapper.LocationHistoryMapper;
import com.xy.lucky.lbs.service.impl.LocationServiceImpl;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 附近的人两条路径的一致性回归:
 * <ul>
 *   <li>LBS-007 半径单位:Redis GEOSEARCH 与 DB 兜底(ST_DWithin geography)必须同为「米」;</li>
 *   <li>LBS-104 表名:PO {@code @TableName} 与原生 SQL 必须指向同一张表。</li>
 * </ul>
 * 两者历史上各有一处不一致 bug,此测试将不变量钉死,防回归。
 */
class LocationServiceImplTest {

    private static final String USER_ID = "10001";

    @SuppressWarnings("unchecked")
    private static NearbySearchDto dto(double radius, int limit) {
        NearbySearchDto dto = new NearbySearchDto();
        dto.setRadius(radius);
        dto.setLimit(limit);
        return dto;
    }

    /**
     * LBS-007:Redis 路径把 radius 当「米」传入 GEOSEARCH——单位为 METERS、数值原样透传。
     * 修复前该路径按 {@code Metrics.KILOMETERS},本断言会失败。
     */
    @Test
    @SuppressWarnings("unchecked")
    void redisPathPassesRadiusInMeters() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        GeoOperations<String, String> geo = mock(GeoOperations.class);
        HashOperations<String, Object, Object> hash = mock(HashOperations.class);
        LocationHistoryMapper mapper = mock(LocationHistoryMapper.class);
        LocationConverter converter = mock(LocationConverter.class);

        when(redis.opsForHash()).thenReturn(hash);
        when(redis.opsForGeo()).thenReturn(geo);
        when(hash.get(anyString(), eq(USER_ID))).thenReturn("im:lbs:geo:wtw3");
        when(geo.position(anyString(), eq(USER_ID))).thenReturn(List.of(new Point(121.0, 31.0)));
        when(geo.search(anyString(), any(GeoReference.class), any(Distance.class), any()))
                .thenReturn(new GeoResults<>(List.of()));

        LocationServiceImpl service = new LocationServiceImpl(redis, mapper, converter, mock(com.xy.lucky.lbs.service.impl.LocationHistoryWriter.class));
        service.searchNearby(USER_ID, dto(5000.0, 20));

        ArgumentCaptor<Distance> captor = ArgumentCaptor.forClass(Distance.class);
        verify(geo, atLeastOnce()).search(anyString(), any(GeoReference.class), captor.capture(), any());
        Distance used = captor.getValue();
        assertThat(used.getMetric()).isEqualTo(RedisGeoCommands.DistanceUnit.METERS);
        assertThat(used.getValue()).isEqualTo(5000.0);
    }

    /**
     * LBS-007:DB 兜底路径把同一个 radius 原样作为 {@code radiusMeters}(米)喂给 PostGIS。
     * 与上一个测试合看:同一 radius 入参在两条路径都被当作「米」,口径一致。
     */
    @Test
    void fallbackPathPassesRadiusInMeters() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        LocationHistoryMapper mapper = mock(LocationHistoryMapper.class);
        LocationConverter converter = mock(LocationConverter.class);

        LocationHistoryPo last = new LocationHistoryPo();
        last.setLongitude(121.0);
        last.setLatitude(31.0);
        when(mapper.selectOne(any())).thenReturn(last);
        when(mapper.searchNearbyHistory(anyDouble(), anyDouble(), anyDouble(), anyInt())).thenReturn(List.of());

        LocationServiceImpl service = new LocationServiceImpl(redis, mapper, converter, mock(com.xy.lucky.lbs.service.impl.LocationHistoryWriter.class));
        service.searchNearbyFallback(USER_ID, dto(5000.0, 20), new RuntimeException("redis down"));

        // radiusMeters 收到的正是 dto.radius(5000)——与 Redis 路径的 METERS 数值一致
        verify(mapper).searchNearbyHistory(eq(121.0), eq(31.0), eq(5000.0), eq(20));
    }

    /**
     * LBS-104:PO 的 {@code @TableName} 与原生 {@code searchNearbyHistory} 的 FROM 表名必须是同一张表,
     * 且不得再出现历史误写的 {@code t_user_location_history}。
     */
    @Test
    void poTableNameAndNativeSqlReferenceSameTable() throws Exception {
        String poTable = LocationHistoryPo.class.getAnnotation(TableName.class).value();
        assertThat(poTable).isEqualTo("im_lbs_location_history");

        Select select = LocationHistoryMapper.class
                .getMethod("searchNearbyHistory", double.class, double.class, double.class, int.class)
                .getAnnotation(Select.class);
        String sql = String.join(" ", select.value());
        assertThat(sql).contains(poTable);
        assertThat(sql).doesNotContain("t_user_location_history");
    }
}
