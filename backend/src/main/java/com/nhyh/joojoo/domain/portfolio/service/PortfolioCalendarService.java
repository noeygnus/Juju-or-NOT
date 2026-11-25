package com.nhyh.joojoo.domain.portfolio.service;

import com.nhyh.joojoo.domain.portfolio.dto.CalendarResponse;
import com.nhyh.joojoo.domain.portfolio.dto.CalendarResponse.DailyPnlResponse;
import com.nhyh.joojoo.domain.ranking.repository.PortfolioDailySnapshotRepository;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 일별 손익 캘린더 조회. 랭킹 스케줄러가 하루 한 행씩 적재하는 일별 성과 스냅샷(PortfolioDailySnapshot)의
 * dailyPnl(= 당일 순수 주식 손익, 코인 유입 제외)을 그대로 날짜별로 내려준다.
 *
 * <p>손익을 이 API에서 재계산하지 않고 이미 확정된 스냅샷을 읽기만 하므로, 게임 보상 제외 규칙이
 * 스냅샷 계산과 자동으로 일치한다. 진행 중인 "오늘" 행은 스케줄러가 15분 주기로 갱신하므로
 * 장중 손익은 마지막 실행 시점 기준의 근사값이다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PortfolioCalendarService {

    private final ActiveUserGuard activeUserGuard;
    private final PortfolioDailySnapshotRepository snapshotRepository;

    /**
     * 로그인 사용자의 지정 월 날짜별 주식 투자 손익을 조회한다.
     * 스냅샷이 있는 날(= 지나간 거래일)만 날짜 오름차순으로 반환하며, 없으면 빈 목록이다.
     */
    public CalendarResponse getCalendar(Long userId, YearMonth month) {
        activeUserGuard.requireActive(userId);

        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        List<DailyPnlResponse> days = snapshotRepository
                .findByUserIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(userId, from, to).stream()
                .map(snapshot -> new DailyPnlResponse(snapshot.getSnapshotDate(), snapshot.getDailyPnl()))
                .toList();

        return new CalendarResponse(month.toString(), days);
    }
}
