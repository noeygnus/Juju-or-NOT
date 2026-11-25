package com.nhyh.joojoo.domain.portfolio.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 일별 손익 캘린더 조회 응답. 선택한 월의 날짜별 "주식 투자 손익"만 담는다(게임 보상 제외).
 * 스냅샷이 있는(=거래일이 지난) 날만 포함하며, 데이터가 없으면 days 는 빈 배열이다.
 *
 * @param month 조회한 년/월 (YYYY-MM)
 * @param days  날짜별 손익 목록(날짜 오름차순)
 */
public record CalendarResponse(
        String month,
        List<DailyPnlResponse> days
) {

    /**
     * 하루치 손익. dailyPnl 은 해당 거래일의 주식 투자 손익 변화만 의미하며 게임 보상은 제외된다.
     *
     * @param date     거래일
     * @param dailyPnl 해당 거래일의 주식 투자 손익 금액
     */
    public record DailyPnlResponse(
            LocalDate date,
            long dailyPnl
    ) {
    }
}
