package com.nhyh.joojoo.domain.portfolio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.domain.portfolio.dto.CalendarResponse;
import com.nhyh.joojoo.domain.portfolio.dto.CalendarResponse.DailyPnlResponse;
import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.ranking.repository.PortfolioDailySnapshotRepository;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PortfolioCalendarServiceTest {

    static final Long USER_ID = 7L;

    @Mock
    ActiveUserGuard activeUserGuard;
    @Mock
    PortfolioDailySnapshotRepository snapshotRepository;

    @InjectMocks
    PortfolioCalendarService portfolioCalendarService;

    @Test
    @DisplayName("해당 월의 일별 스냅샷을 (date, dailyPnl)로 매핑하고 월을 그대로 에코한다")
    void getCalendar_mapsMonthlySnapshots() {
        given(snapshotRepository.findByUserIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                eq(USER_ID), eq(LocalDate.of(2026, 9, 1)), eq(LocalDate.of(2026, 9, 30))))
                .willReturn(List.of(
                        snapshot(LocalDate.of(2026, 9, 1), 12_400L),
                        snapshot(LocalDate.of(2026, 9, 2), -8_300L),   // 손실
                        snapshot(LocalDate.of(2026, 9, 3), 0L),        // 거래 없던 날도 스냅샷이 있으면 0으로 포함
                        snapshot(LocalDate.of(2026, 9, 4), 25_600L)));

        CalendarResponse result = portfolioCalendarService.getCalendar(USER_ID, YearMonth.of(2026, 9));

        assertThat(result.month()).isEqualTo("2026-09");
        assertThat(result.days()).extracting(DailyPnlResponse::date)
                .containsExactly(
                        LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 2),
                        LocalDate.of(2026, 9, 3), LocalDate.of(2026, 9, 4));
        assertThat(result.days()).extracting(DailyPnlResponse::dailyPnl)
                .containsExactly(12_400L, -8_300L, 0L, 25_600L);
    }

    @Test
    @DisplayName("월 경계로 조회한다 (atDay(1) ~ atEndOfMonth)")
    void getCalendar_usesMonthBoundaries() {
        // 2월(윤년 아님)은 28일까지 → atEndOfMonth 가 말일을 정확히 계산하는지
        portfolioCalendarService.getCalendar(USER_ID, YearMonth.of(2026, 2));

        then(snapshotRepository).should().findByUserIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                eq(USER_ID), eq(LocalDate.of(2026, 2, 1)), eq(LocalDate.of(2026, 2, 28)));
    }

    @Test
    @DisplayName("스냅샷이 없으면 빈 배열을 반환하되 month는 에코한다")
    void getCalendar_empty() {
        given(snapshotRepository.findByUserIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                eq(USER_ID), eq(LocalDate.of(2026, 9, 1)), eq(LocalDate.of(2026, 9, 30))))
                .willReturn(List.of());

        CalendarResponse result = portfolioCalendarService.getCalendar(USER_ID, YearMonth.of(2026, 9));

        assertThat(result.month()).isEqualTo("2026-09");
        assertThat(result.days()).isEmpty();
    }

    @Test
    @DisplayName("비활성 사용자면 조회 전에 USER_NOT_ACTIVE 예외를 던진다")
    void getCalendar_userNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> portfolioCalendarService.getCalendar(USER_ID, YearMonth.of(2026, 9)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(snapshotRepository).shouldHaveNoInteractions();
    }

    // ----- helpers -----

    private PortfolioDailySnapshot snapshot(LocalDate date, long dailyPnl) {
        return PortfolioDailySnapshot.of(date, USER_ID, 0L, dailyPnl, BigDecimal.ZERO);
    }
}
