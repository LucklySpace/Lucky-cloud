package com.xy.lucky.system.function.review.service;

import com.xy.lucky.system.function.review.domain.ImContentReviewTaskPo;
import com.xy.lucky.system.function.review.mapper.ImContentReviewTaskMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ContentReviewAdminServiceTest {
    private ImContentReviewTaskMapper taskMapper;
    private ContentReviewAdminService service;

    @BeforeEach
    void setUp() {
        taskMapper = mock(ImContentReviewTaskMapper.class);
        service = new ContentReviewAdminService(taskMapper);
    }

    @Test
    void saveTaskSetsReviewedAtWhenReviewCompleted() {
        ImContentReviewTaskPo task = new ImContentReviewTaskPo();
        task.setId(12L);
        task.setReviewType((short) 1);
        task.setContentType((short) 2);
        task.setRiskLevel((short) 3);
        task.setReviewStatus((short) 1);
        task.setActionType((short) 2);
        when(taskMapper.updateById(any(ImContentReviewTaskPo.class))).thenReturn(1);

        boolean saved = service.saveTask(task);

        assertThat(saved).isTrue();
        assertThat(task.getReviewedAt()).isNotNull();
        assertThat(task.getUpdateTime()).isNotNull();
    }

    @Test
    void saveTaskRejectsUnsupportedCodes() {
        ImContentReviewTaskPo task = new ImContentReviewTaskPo();
        task.setReviewType((short) 99);

        assertThatThrownBy(() -> service.saveTask(task))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("审核类型");
    }
}
