package com.nhyh.joojoo.global.outbox;

import java.time.Clock;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 보관 기간이 지난 발행 완료 Outbox 행을 하루 한 번 정리한다. 정리하지 않으면 주문마다 한 행씩 끝없이 쌓인다.
 *
 * <p>미발행 행은 지우지 않으므로(조건이 published_at &lt; cutoff) 유실 위험이 없다. 여러 인스턴스가 동시에 돌아도
 * 같은 조건의 DELETE 라 결과가 같아 리더 선출이 필요 없다. 새벽(04:30)에 돌아 장중 부하와 겹치지 않는다.
 */
@Slf4j
@Component
public class OutboxCleanupScheduler {

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxCleanupProperties properties;
    private final Clock clock;

    @Autowired
    public OutboxCleanupScheduler(OutboxEventRepository outboxEventRepository,
                                  OutboxCleanupProperties properties) {
        this(outboxEventRepository, properties, Clock.systemUTC());
    }

    OutboxCleanupScheduler(OutboxEventRepository outboxEventRepository,
                           OutboxCleanupProperties properties, Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${messaging.outbox.cleanup.cron:0 30 4 * * *}", zone = "Asia/Seoul")
    void cleanup() {
        Instant cutoff = clock.instant().minus(properties.retention());
        int total = 0;
        int deleted;
        do {
            deleted = outboxEventRepository.deletePublishedBefore(cutoff, properties.batchSize());
            total += deleted;
        } while (deleted == properties.batchSize());   // 가득 찼으면 더 남았을 수 있으니 이어서 지운다.
        if (total > 0) {
            log.info("Outbox cleanup: deleted {} published events before {}", total, cutoff);
        }
    }
}
