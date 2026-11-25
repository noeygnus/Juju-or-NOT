package com.nhyh.joojoo.stock.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Getter
@Entity
@Table(
        name = "daily_prices",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_daily_prices_stock_date",
                columnNames = {"stock_id", "trade_date"}
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyPrice extends CreatedOnlyBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "daily_price_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false)
    private Stock stock;

    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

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
    private DailyPrice(Stock stock, LocalDate tradeDate,
                       Long openPrice, Long highPrice, Long lowPrice, Long closePrice,
                       Long volume) {
        this.stock = stock;
        this.tradeDate = tradeDate;
        this.openPrice = openPrice;
        this.highPrice = highPrice;
        this.lowPrice = lowPrice;
        this.closePrice = closePrice;
        this.volume = volume;
    }
}
