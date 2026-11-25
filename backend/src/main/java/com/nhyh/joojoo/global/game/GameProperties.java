package com.nhyh.joojoo.global.game;

import java.time.LocalDate;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 게임 시간 설정. (application.yaml 의 game.* 바인딩)
 * epoch: 게임 1일차 09:00 (ISO-8601 offset). 배포마다 바뀌지 않는 고정 상수여야 한다.
 * weekendOpenSince: 이 날짜(포함)부터 토·일도 평일처럼 개장한다. 없으면(null) 주말은 휴장.
 * allDayOpenSince: 이 날짜(포함)에 시작하는 거래일부터 24시간 장(09:00~다음날 09:00)이다. 없으면(null) 09:00~18:00.
 *   리플레이 커서가 epoch 부터 개장 시간을 누적하므로, 두 기준일을 과거로 당기거나 지우면 그 사이 늘어난/줄어든
 *   개장 시간만큼 커서가 앞뒤로 튄다(가격 점프). 한 번 정하면 epoch 처럼 고정 상수로 다룬다.
 */
@ConfigurationProperties(prefix = "game")
public record GameProperties(
        String epoch,
        LocalDate weekendOpenSince,
        LocalDate allDayOpenSince
) {
}
