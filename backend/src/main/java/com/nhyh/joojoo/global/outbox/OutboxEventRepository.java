package com.nhyh.joojoo.global.outbox;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * 미발행 행을 오래된 순(id)으로 최대 limit 개 가져오며 행 락을 건다. 트랜잭션 안에서 호출해야 한다.
     *
     * <p>{@code SKIP LOCKED}: 다른 인스턴스(Blue-Green 전환 중 신·구 컨테이너 등)의 relay 가 이미 잡은 행은
     * 기다리지 않고 건너뛴다. 인스턴스가 몇 대든 같은 행을 동시에 발행하지 않고, 서로를 막지도 않는다.
     * 미발행 부분 인덱스(idx_outbox_events_unpublished)를 타도록 조건·정렬을 인덱스와 맞춘다.
     */
    @Query(value = "SELECT * FROM outbox_events WHERE published_at IS NULL "
            + "ORDER BY outbox_event_id LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> findUnpublishedForUpdate(@Param("limit") int limit);

    /**
     * cutoff 이전에 발행 완료된 행을 최대 limit 개 삭제한다. 반환값은 삭제된 행 수(limit 과 같으면 더 남았을 수 있음).
     * 한 번에 지우지 않고 limit 단위로 끊어, 긴 트랜잭션·대량 락 없이 조금씩 정리한다. 미발행 행은 절대 지우지 않는다.
     */
    @Modifying
    @Transactional
    @Query(value = "DELETE FROM outbox_events WHERE outbox_event_id IN ("
            + "SELECT outbox_event_id FROM outbox_events WHERE published_at < :cutoff "
            + "ORDER BY outbox_event_id LIMIT :limit)", nativeQuery = true)
    int deletePublishedBefore(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
