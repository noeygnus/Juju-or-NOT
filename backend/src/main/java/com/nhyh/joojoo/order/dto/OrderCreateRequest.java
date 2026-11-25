package com.nhyh.joojoo.order.dto;

/**
 * 매수/매도 주문 접수 요청.
 *
 * <p>형식 검증(UUID·방향·수량·주문유형)을 각각의 에러코드로 구분하기 위해 원시 문자열/숫자로 받고,
 * 서비스 계층에서 파싱·검증한다. userId 는 요청에 포함하지 않고 인증 정보에서 식별한다.
 *
 * <p>{@code orderType}: "MARKET"(시장가) 또는 "LIMIT"(지정가 예약). 하위호환을 위해 생략(null/blank)하면
 * MARKET 으로 간주한다. {@code limitPrice}: LIMIT 일 때 필수인 사용자 지정가(원). MARKET 이면 무시된다.
 */
public record OrderCreateRequest(
        String orderId,
        Long stockId,
        String orderType,
        String side,
        Long quantity,
        Long limitPrice
) {
}
