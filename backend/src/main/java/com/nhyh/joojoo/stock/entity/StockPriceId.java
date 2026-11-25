package com.nhyh.joojoo.stock.entity;

import java.io.Serializable;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** StockPrice 복합 키 (stock_id + minute_at). */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class StockPriceId implements Serializable {

    private Long stockId;

    private Instant minuteAt;
}
