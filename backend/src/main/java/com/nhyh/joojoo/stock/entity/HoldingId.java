package com.nhyh.joojoo.stock.entity;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Holding 복합 키 (user_id + stock_id). */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class HoldingId implements Serializable {

    private Long userId;

    private Long stockId;
}