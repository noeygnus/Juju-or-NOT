package com.nhyh.joojoo.global.outbox;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OutboxCleanupSchedulerTest {

    private static final Instant NOW = Instant.parse("2026-09-25T19:30:00Z");
    private static final Instant CUTOFF = Instant.parse("2026-09-18T19:30:00Z");   // NOW - 7일
    private static final int BATCH_SIZE = 1000;

    private OutboxEventRepository outboxEventRepository;
    private OutboxCleanupScheduler scheduler;

    @BeforeEach
    void setUp() {
        outboxEventRepository = mock(OutboxEventRepository.class);
        scheduler = new OutboxCleanupScheduler(outboxEventRepository,
                new OutboxCleanupProperties(Duration.ofDays(7), BATCH_SIZE),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("보관 기간(7일) 이전에 발행된 행을, 배치가 가득 찬 동안 이어서 삭제한다")
    void 가득_찬_배치면_이어서_삭제() {
        given(outboxEventRepository.deletePublishedBefore(CUTOFF, BATCH_SIZE))
                .willReturn(BATCH_SIZE, BATCH_SIZE, 3);

        scheduler.cleanup();

        then(outboxEventRepository).should(times(3)).deletePublishedBefore(CUTOFF, BATCH_SIZE);
    }

    @Test
    @DisplayName("지울 행이 없으면 한 번만 조회하고 끝낸다")
    void 지울_행_없음() {
        given(outboxEventRepository.deletePublishedBefore(eq(CUTOFF), anyInt())).willReturn(0);

        scheduler.cleanup();

        then(outboxEventRepository).should(times(1)).deletePublishedBefore(CUTOFF, BATCH_SIZE);
    }
}
