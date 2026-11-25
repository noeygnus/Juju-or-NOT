package com.nhyh.joojoo.stock.engine;

/** 한 틱의 결과. price=현재 체결가, noise=다음 틱으로 넘길 노이즈 상태. */
public record PriceTick(long price, double noise) {
}
