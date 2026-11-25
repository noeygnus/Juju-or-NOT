package com.nhyh.joojoo.stock.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

/**
 * 시세 엔진이 생성한 게임 1분봉(OHLCV). (stock_id, minute_at) 복합 키, append-only.
 * minute_at은 게임 시각 기준 해당 1분봉의 시작 시각이며, volume은 그 1분 동안 발생한 거래량(증분)이다.
 */
@Entity
@Table(name = "stock_prices")
@IdClass(StockPriceId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockPrice extends CreatedOnlyBaseEntity implements Persistable<StockPriceId> {

    @Id
    @Column(name = "stock_id")
    private Long stockId;

    @Id
    @Column(name = "minute_at")
    private Instant minuteAt;

    @Column(name = "open_price", nullable = false)
    private Long openPrice;

    @Column(name = "high_price", nullable = false)
    private Long highPrice;

    @Column(name = "low_price", nullable = false)
    private Long lowPrice;

    @Column(name = "close_price", nullable = false)
    private Long closePrice;

    @Column(name = "volume", nullable = false)
    private Long volume;

    @Builder
    private StockPrice(Long stockId, Instant minuteAt,
                       Long openPrice, Long highPrice, Long lowPrice, Long closePrice,
                       Long volume) {
        this.stockId = stockId;
        this.minuteAt = minuteAt;
        this.openPrice = openPrice;
        this.highPrice = highPrice;
        this.lowPrice = lowPrice;
        this.closePrice = closePrice;
        this.volume = volume;
    }

    // append-only 자연 복합키: id가 항상 채워져 있어 기본 규칙으론 save()가 merge를 타므로,
    // Persistable로 "항상 새 행"임을 알려 persist(INSERT)를 강제한다. (중복 PK는 예외로 걸러짐)
    @Override
    public StockPriceId getId() {
        return new StockPriceId(stockId, minuteAt);
    }

    @Override
    public boolean isNew() {
        return getCreatedAt() == null; // 저장 전(감사시각 미할당) = 새 행
    }
}
