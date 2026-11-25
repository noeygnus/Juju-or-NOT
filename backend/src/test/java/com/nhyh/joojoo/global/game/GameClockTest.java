package com.nhyh.joojoo.global.game;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class GameClockTest {

    private static final ZoneId ZONE = GameClock.ZONE;

    /** 지정한 Asia/Seoul 시각으로 고정된 GameClock. */
    private GameClock clockAt(int y, int mo, int d, int h, int mi, int s) {
        ZonedDateTime zdt = ZonedDateTime.of(y, mo, d, h, mi, s, 0, ZONE);
        return new GameClock(Clock.fixed(zdt.toInstant(), ZONE));
    }

    @Test
    @DisplayName("장중(09:00~17:59)에는 isOpen이 true이고 기준 거래일은 당일이다")
    void open_duringMarketHours() {
        assertThat(clockAt(2026, 9, 10, 9, 0, 0).isOpen()).isTrue();      // 개장 정각
        assertThat(clockAt(2026, 9, 10, 13, 30, 0).isOpen()).isTrue();
        assertThat(clockAt(2026, 9, 10, 17, 59, 59).isOpen()).isTrue();   // 폐장 직전

        assertThat(clockAt(2026, 9, 10, 13, 30, 0).currentTradingDay())
                .isEqualTo(LocalDate.of(2026, 9, 10));
    }

    @Test
    @DisplayName("18:00 정각은 폐장이며 기준 거래일은 당일이다")
    void closed_atCloseTime() {
        GameClock clock = clockAt(2026, 9, 10, 18, 0, 0);
        assertThat(clock.isOpen()).isFalse();
        assertThat(clock.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 10));
    }

    @Test
    @DisplayName("폐장 후 자정 전(18:00~23:59)에는 기준 거래일이 당일이다")
    void afterClose_beforeMidnight() {
        GameClock clock = clockAt(2026, 9, 10, 23, 30, 0);
        assertThat(clock.isOpen()).isFalse();
        assertThat(clock.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 10));
    }

    @Test
    @DisplayName("자정~09:00 개장 전에는 폐장이며 기준 거래일은 직전 거래일(어제)이다")
    void beforeOpen_afterMidnight() {
        GameClock earlyMorning = clockAt(2026, 9, 10, 3, 0, 0);
        assertThat(earlyMorning.isOpen()).isFalse();
        assertThat(earlyMorning.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 9));

        GameClock justBeforeOpen = clockAt(2026, 9, 10, 8, 59, 59);
        assertThat(justBeforeOpen.isOpen()).isFalse();
        assertThat(justBeforeOpen.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 9));
    }

    @Test
    @DisplayName("주말(토·일)은 장중 시각이어도 휴장이며, 기준 거래일은 직전 금요일이다")
    void weekend_isClosed_tradingDayRollsBackToFriday() {
        // 2026-09-11=금, 09-12=토, 09-13=일
        GameClock saturday = clockAt(2026, 9, 12, 10, 0, 0);   // 토요일 장중 시각
        assertThat(saturday.isOpen()).isFalse();
        assertThat(saturday.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 11));

        GameClock sunday = clockAt(2026, 9, 13, 13, 30, 0);    // 일요일 장중 시각
        assertThat(sunday.isOpen()).isFalse();
        assertThat(sunday.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 11));
    }

    @Test
    @DisplayName("월요일 개장 전(자정~09:00)에는 기준 거래일이 직전 금요일이다")
    void mondayBeforeOpen_tradingDayIsPrevFriday() {
        // 2026-09-14 = 월요일, 직전 금요일 = 09-11
        GameClock mondayEarly = clockAt(2026, 9, 14, 3, 0, 0);
        assertThat(mondayEarly.isOpen()).isFalse();
        assertThat(mondayEarly.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 11));
    }

    @Test
    @DisplayName("주말에는 currentMarketTime이 직전 금요일 18:00이다")
    void weekend_currentMarketTime_isPrevFridayClose() {
        GameClock saturday = clockAt(2026, 9, 12, 10, 0, 0);
        assertThat(saturday.currentMarketTime())
                .isEqualTo(ZonedDateTime.of(2026, 9, 11, 18, 0, 0, 0, ZONE));
    }

    @Test
    @DisplayName("currentMinuteStart는 현재 게임 시각의 초를 버린 분 시작 시각을 반환한다")
    void currentMinuteStart_truncatesToMinute() {
        GameClock clock = clockAt(2026, 9, 10, 9, 8, 30);
        assertThat(clock.currentMinuteStart())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 9, 8, 0, 0, ZONE));
    }

    @Test
    @DisplayName("장중이면 currentMarketTime은 진행 중 분 시작 시각이다")
    void currentMarketTime_open_returnsMinuteStart() {
        GameClock clock = clockAt(2026, 9, 10, 14, 32, 45);
        assertThat(clock.currentMarketTime())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 14, 32, 0, 0, ZONE));
    }

    @Test
    @DisplayName("폐장 후에는 currentMarketTime이 당일 18:00이다")
    void currentMarketTime_afterClose_returnsCloseOfDay() {
        GameClock clock = clockAt(2026, 9, 10, 19, 0, 0);
        assertThat(clock.currentMarketTime())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 18, 0, 0, 0, ZONE));
    }

    @Test
    @DisplayName("개장 전(자정~09:00)에는 currentMarketTime이 직전 거래일 18:00이다")
    void currentMarketTime_beforeOpen_returnsPrevDayClose() {
        GameClock clock = clockAt(2026, 9, 10, 3, 0, 0);
        assertThat(clock.currentMarketTime())
                .isEqualTo(ZonedDateTime.of(2026, 9, 9, 18, 0, 0, 0, ZONE));
    }

    @Test
    @DisplayName("장중이면 currentBaselineMark는 현재 시각을 15분 그리드로 내린 값이다")
    void currentBaselineMark_open_floorsToQuarterHour() {
        assertThat(clockAt(2026, 9, 10, 9, 37, 12).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 9, 30, 0, 0, ZONE));   // 09:37 → 09:30
        assertThat(clockAt(2026, 9, 10, 9, 15, 0).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 9, 15, 0, 0, ZONE));   // 경계 정각은 그대로
        assertThat(clockAt(2026, 9, 10, 17, 59, 59).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 17, 45, 0, 0, ZONE));  // 폐장 직전 → 17:45
    }

    @Test
    @DisplayName("장 첫 15분(09:00~09:14)에는 currentBaselineMark가 09:00이라 전일 종가가 기준이 된다")
    void currentBaselineMark_firstQuarter_isOpenTime() {
        assertThat(clockAt(2026, 9, 10, 9, 0, 0).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 9, 0, 0, 0, ZONE));
        assertThat(clockAt(2026, 9, 10, 9, 14, 59).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 9, 0, 0, 0, ZONE));
    }

    @Test
    @DisplayName("폐장 후에는 currentBaselineMark가 당일 마지막 15분 구간 시작(17:45)이다")
    void currentBaselineMark_afterClose_isLastQuarterOfDay() {
        assertThat(clockAt(2026, 9, 10, 19, 0, 0).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 10, 17, 45, 0, 0, ZONE));
    }

    @Test
    @DisplayName("개장 전(자정~09:00)에는 currentBaselineMark가 직전 거래일 17:45이다")
    void currentBaselineMark_beforeOpen_isPrevDayLastQuarter() {
        assertThat(clockAt(2026, 9, 10, 3, 0, 0).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 9, 9, 17, 45, 0, 0, ZONE));
    }

    // ----- 주말 개장(weekend-open-since) -----

    private static final LocalDate WEEKEND_OPEN_SINCE = LocalDate.of(2026, 9, 26);   // 토요일

    private GameClock weekendOpenClockAt(int y, int mo, int d, int h, int mi) {
        ZonedDateTime zdt = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZONE);
        return new GameClock(Clock.fixed(zdt.toInstant(), ZONE), WEEKEND_OPEN_SINCE);
    }

    @Test
    @DisplayName("주말 개장: 기준일 이후 토·일은 09:00~18:00 개장하고 기준 거래일은 그날 자체다")
    void weekendOpen_afterSince_isOpenAndTradingDayIsSelf() {
        GameClock saturday = weekendOpenClockAt(2026, 9, 26, 13, 0);
        assertThat(saturday.isOpen()).isTrue();
        assertThat(saturday.isMarketDayNow()).isTrue();
        assertThat(saturday.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 26));

        GameClock sundayNight = weekendOpenClockAt(2026, 9, 27, 20, 0);
        assertThat(sundayNight.isOpen()).isFalse();                                     // 장 시간 밖은 폐장
        assertThat(sundayNight.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 27));

        // 월요일 개장 전 → 직전 개장일은 일요일
        assertThat(weekendOpenClockAt(2026, 9, 28, 8, 0).currentTradingDay())
                .isEqualTo(LocalDate.of(2026, 9, 27));
    }

    @Test
    @DisplayName("주말 개장: 기준일 이전 주말은 설정이 있어도 휴장이다")
    void weekendOpen_beforeSince_staysClosed() {
        GameClock prevSaturday = weekendOpenClockAt(2026, 9, 19, 13, 0);
        assertThat(prevSaturday.isOpen()).isFalse();
        assertThat(prevSaturday.isMarketDayNow()).isFalse();
        assertThat(prevSaturday.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 18));   // 직전 금요일
    }

    @Test
    @DisplayName("주말 개장 설정이 없으면 토·일은 휴장이다(기존 동작)")
    void noWeekendOpen_weekendClosed() {
        GameClock saturday = clockAt(2026, 9, 26, 13, 0, 0);
        assertThat(saturday.isOpen()).isFalse();
        assertThat(saturday.isMarketDayNow()).isFalse();
        assertThat(saturday.currentTradingDay()).isEqualTo(LocalDate.of(2026, 9, 25));
    }

    // ----- 24시간 장(all-day-open-since) -----

    private static final LocalDate ALL_DAY_OPEN_SINCE = LocalDate.of(2026, 10, 1);   // 목요일

    private GameClock allDayClockAt(int y, int mo, int d, int h, int mi) {
        ZonedDateTime zdt = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZONE);
        return new GameClock(Clock.fixed(zdt.toInstant(), ZONE), WEEKEND_OPEN_SINCE, ALL_DAY_OPEN_SINCE);
    }

    @Test
    @DisplayName("24시간 장: 기준일 거래일부터 밤·새벽에도 개장이고, 09:00 이전은 전날 거래일이다")
    void allDay_openAroundTheClock() {
        GameClock night = allDayClockAt(2026, 10, 1, 23, 0);
        assertThat(night.isOpen()).isTrue();
        assertThat(night.currentTradingDay()).isEqualTo(LocalDate.of(2026, 10, 1));

        GameClock dawn = allDayClockAt(2026, 10, 2, 8, 59);
        assertThat(dawn.isOpen()).isTrue();
        assertThat(dawn.currentTradingDay()).isEqualTo(LocalDate.of(2026, 10, 1));

        GameClock nextOpen = allDayClockAt(2026, 10, 2, 9, 0);
        assertThat(nextOpen.isOpen()).isTrue();
        assertThat(nextOpen.currentTradingDay()).isEqualTo(LocalDate.of(2026, 10, 2));
    }

    @Test
    @DisplayName("24시간 장: 거래일 마감은 다음날 09:00 이다(예약 주문 유효기간)")
    void allDay_sessionCloseIsNextOpen() {
        assertThat(allDayClockAt(2026, 10, 1, 13, 0).currentSessionClose())
                .isEqualTo(ZonedDateTime.of(2026, 10, 2, 9, 0, 0, 0, ZONE));
        assertThat(allDayClockAt(2026, 10, 2, 3, 0).currentSessionClose())
                .isEqualTo(ZonedDateTime.of(2026, 10, 2, 9, 0, 0, 0, ZONE));
    }

    @Test
    @DisplayName("24시간 장: 기준일 이전 거래일은 계속 18:00 에 마감한다")
    void allDay_beforeSince_regularHours() {
        GameClock prevEvening = allDayClockAt(2026, 9, 30, 20, 0);
        assertThat(prevEvening.isOpen()).isFalse();
        assertThat(prevEvening.currentSessionClose())
                .isEqualTo(ZonedDateTime.of(2026, 9, 30, 18, 0, 0, 0, ZONE));
        assertThat(prevEvening.currentMarketTime())
                .isEqualTo(ZonedDateTime.of(2026, 9, 30, 18, 0, 0, 0, ZONE));

        // 기준일 새벽(09:00 전)은 전날(9/30) 거래일 소속 → 아직 일반 장이라 폐장
        assertThat(allDayClockAt(2026, 10, 1, 8, 0).isOpen()).isFalse();
        assertThat(allDayClockAt(2026, 10, 1, 9, 0).isOpen()).isTrue();
    }

    @Test
    @DisplayName("24시간 장: 장중 등락률 기준 시각은 새벽에도 15분 그리드를 따른다")
    void allDay_baselineMarkAtNight() {
        assertThat(allDayClockAt(2026, 10, 2, 2, 37).currentBaselineMark())
                .isEqualTo(ZonedDateTime.of(2026, 10, 2, 2, 30, 0, 0, ZONE));
    }
}
