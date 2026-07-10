package com.xy.lucky.core.utils;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResizableCapacityLinkedBlockingQueueTest {

    @Test
    void offerShouldRespectDynamicCapacity() {
        ResizableCapacityLinkedBlockingQueue<String> queue = new ResizableCapacityLinkedBlockingQueue<>(1);

        assertThat(queue.offer("a")).isTrue();
        assertThat(queue.offer("b")).isFalse();

        queue.setCapacity(2);
        assertThat(queue.offer("b")).isTrue();
        assertThat(queue.remainingCapacity()).isZero();
    }

    @Test
    void shrinkingBelowCurrentSizeShouldBlockNewOffersUntilDrained() throws Exception {
        ResizableCapacityLinkedBlockingQueue<String> queue = new ResizableCapacityLinkedBlockingQueue<>(3);
        assertThat(queue.offer("a")).isTrue();
        assertThat(queue.offer("b")).isTrue();
        assertThat(queue.offer("c")).isTrue();

        queue.setCapacity(2);
        assertThat(queue.offer("d", 5, TimeUnit.MILLISECONDS)).isFalse();

        assertThat(queue.poll()).isEqualTo("a");
        assertThat(queue.offer("d", 5, TimeUnit.MILLISECONDS)).isFalse();

        assertThat(queue.poll()).isEqualTo("b");
        assertThat(queue.offer("d", 5, TimeUnit.MILLISECONDS)).isTrue();
    }

    @Test
    void invalidCapacityShouldBeRejected() {
        assertThatThrownBy(() -> new ResizableCapacityLinkedBlockingQueue<>(0))
                .isInstanceOf(IllegalArgumentException.class);

        ResizableCapacityLinkedBlockingQueue<String> queue = new ResizableCapacityLinkedBlockingQueue<>(1);
        assertThatThrownBy(() -> queue.setCapacity(0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
