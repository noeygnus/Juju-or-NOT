package com.nhyh.joojoo.order.messaging;

import com.nhyh.joojoo.order.entity.OrderSide;
import java.time.Instant;
import java.util.UUID;

/**
 * {@code order.filled} 메시지 본문(JSON). 체결 1건의 사실을 그대로 싣는다.
 *
 * <p>{@code order.accepted} 가 ID 만 싣고 DB 를 재조회하는 것과 달리, 체결은 한 번 일어나면 바뀌지 않는 사실이라
 * 내용을 실어도 낡지 않는다. 컨슈머(가격 임팩트 등)는 DB 조회 없이 이 값만으로 처리한다.
 * 필드를 추가하는 것은 괜찮지만, 이름을 바꾸거나 지우면 이미 발행된 메시지를 읽지 못하므로 주의한다.
 *
 * @param price      실제 체결가(원)
 * @param executedAt 체결 시각(게임 시각)
 */
public record OrderFilledMessage(
        UUID orderId,
        long stockId,
        OrderSide side,
        long quantity,
        long price,
        Instant executedAt
) {
}
