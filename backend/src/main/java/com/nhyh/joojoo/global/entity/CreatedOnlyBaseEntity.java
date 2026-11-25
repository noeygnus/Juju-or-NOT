package com.nhyh.joojoo.global.entity;

import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/**
 * 생성 시각만 필요한(수정되지 않는) append-only 엔티티용 공통 상위.
 * 일봉·시세 스냅샷처럼 한 번 기록되면 변경되지 않는 데이터에 사용한다.
 */
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class CreatedOnlyBaseEntity {

    @CreatedDate
    private Instant createdAt;
}
