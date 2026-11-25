package com.nhyh.joojoo.global.game;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ReplayCursorTest {

    private static final ZoneId ZONE = GameClock.ZONE;
    private static final String EPOCH = "2026-09-14T09:00:00+09:00"; // 게임 1일차 09:00

    private ReplayCursor cursorAt(int y, int mo, int d, int h, int mi, int s) {
        ZonedDateTime now = ZonedDateTime.of(y, mo, d, h, mi, s, 0, ZONE);
        GameClock clock = new GameClock(Clock.fixed(now.toInstant(), ZONE));
        return new ReplayCursor(clock, new GameProperties(EPOCH, null, null));
    }

    private ZonedDateTime at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZONE);
    }

    // ----- openSecondsBetween: 개장 초 누적 (가장 까다로운 부분) -----

    @Test
    @DisplayName("같은 날 장중 구간은 초 단위로 누적한다")
    void openSeconds_sameDay() {
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 14, 9, 0), at(2026, 9, 14, 9, 30)))
                .isEqualTo(30 * 60);
    }

    @Test
    @DisplayName("폐장~다음 개장(18:00~09:00) 구간은 세지 않는다")
    void openSeconds_skipsOvernight() {
        // 17:30~다음날 10:00 = 당일 30분 + 다음날 60분 = 90분
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 14, 17, 30), at(2026, 9, 15, 10, 0)))
                .isEqualTo(90 * 60);
    }

    @Test
    @DisplayName("여러 날에 걸치면 사이의 온전한 개장일은 하루치(9시간)로 센다")
    void openSeconds_multiDay() {
        // 17:30 → 2일 뒤 09:30 = 30분 + 9시간(사이 하루) + 30분 = 600분
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 14, 17, 30), at(2026, 9, 16, 9, 30)))
                .isEqualTo(600 * 60);
    }

    @Test
    @DisplayName("주말(토·일)은 누적에서 제외한다 — 금요일 종료 후 월요일에 이어진다")
    void openSeconds_skipsWeekend() {
        // 2026-09-18=금, 09-19=토, 09-20=일, 09-21=월
        // 금 17:30 → 월 10:00 = 금 30분 + 주말 0 + 월 60분 = 90분
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 18, 17, 30), at(2026, 9, 21, 10, 0)))
                .isEqualTo(90 * 60);
    }

    @Test
    @DisplayName("사이에 낀 주말 하루는 온전한 개장일로 세지 않는다")
    void openSeconds_weekendDayNotCounted() {
        // 금 09:00 → 다음 월 09:00: 사이 온전한 날 = 금(9h) + 토(0) + 일(0) = 9h
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 18, 9, 0), at(2026, 9, 21, 9, 0)))
                .isEqualTo(9 * 60 * 60);
    }

    @Test
    @DisplayName("주말 안에서의 구간은 0이다")
    void openSeconds_withinWeekend() {
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 19, 10, 0), at(2026, 9, 20, 15, 0)))
                .isZero();
    }

    @Test
    @DisplayName("개장 시간 밖끼리(밤~새벽)는 0이다")
    void openSeconds_bothClosed() {
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 14, 20, 0), at(2026, 9, 15, 8, 0)))
                .isZero();
    }

    @Test
    @DisplayName("to가 from보다 앞서거나 같으면 0이다")
    void openSeconds_nonPositive() {
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 14, 10, 0), at(2026, 9, 14, 9, 0)))
                .isZero();
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 14, 10, 0), at(2026, 9, 14, 10, 0)))
                .isZero();
    }

    // ----- position: 커서/진행도 -----

    @Test
    @DisplayName("epoch 시점은 bar 0, progress 0")
    void position_atEpoch() {
        CursorPosition p = cursorAt(2026, 9, 14, 9, 0, 0).position(599);
        assertThat(p.barIndex()).isZero();
        assertThat(p.progress()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("봉 내 경과 시간만큼 progress가 오른다 (7분 → 420/900)")
    void position_progressWithinBar() {
        CursorPosition p = cursorAt(2026, 9, 14, 9, 7, 0).position(599);
        assertThat(p.barIndex()).isZero();
        assertThat(p.progress()).isCloseTo(420.0 / 900.0, within(1e-9));
    }

    @Test
    @DisplayName("15 게임분마다 다음 봉으로 넘어간다")
    void position_barBoundary() {
        CursorPosition p = cursorAt(2026, 9, 14, 9, 15, 0).position(599);
        assertThat(p.barIndex()).isEqualTo(1);
        assertThat(p.progress()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("게임 하루(09:00~18:00)는 36개 봉을 재생한다")
    void position_fullDay() {
        // 18:00 = 540 게임분 = 36 봉
        assertThat(cursorAt(2026, 9, 14, 18, 0, 0).position(599).barIndex()).isEqualTo(36);
    }

    @Test
    @DisplayName("폐장~다음 개장 사이엔 커서가 멈춰 있다(밤 동안 진행 안 함)")
    void position_frozenOvernight() {
        // 당일 18:00 과 다음날 09:00 은 같은 커서(36)
        assertThat(cursorAt(2026, 9, 14, 18, 0, 0).position(599).barIndex())
                .isEqualTo(cursorAt(2026, 9, 15, 9, 0, 0).position(599).barIndex());
    }

    @Test
    @DisplayName("주말 동안 커서가 멈춰 있다 — 금요일 폐장과 월요일 개장이 같은 커서다")
    void position_frozenOverWeekend() {
        // epoch(월 09-14 09:00) 이후의 금(09-18) 18:00 과 월(09-21) 09:00 은 같은 커서여야 한다.
        CursorPosition friClose = cursorAt(2026, 9, 18, 18, 0, 0).position(599);
        CursorPosition monOpen = cursorAt(2026, 9, 21, 9, 0, 0).position(599);
        assertThat(monOpen.barIndex()).isEqualTo(friClose.barIndex());
        assertThat(monOpen.progress()).isEqualTo(friClose.progress());
    }

    @Test
    @DisplayName("봉 수를 넘으면 처음으로 순환한다(loop)")
    void position_loops() {
        // barCount=3, 45 게임분 경과 → rawBar 3 → mod 3 = 0
        assertThat(cursorAt(2026, 9, 14, 9, 45, 0).position(3).barIndex()).isZero();
    }

    @Test
    @DisplayName("epoch 이전에는 bar 0, progress 0")
    void position_beforeEpoch() {
        CursorPosition p = cursorAt(2026, 9, 14, 8, 0, 0).position(599);
        assertThat(p.barIndex()).isZero();
        assertThat(p.progress()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("봉 수가 0 이하이면 안전하게 bar 0을 반환한다")
    void position_noBars() {
        assertThat(cursorAt(2026, 9, 14, 12, 0, 0).position(0).barIndex()).isZero();
    }

    // ----- rawBarIndex: 순환하지 않는 누적 봉 인덱스 -----

    @Test
    @DisplayName("게임 하루의 봉 수는 36이다")
    void barsPerDay_is36() {
        assertThat(ReplayCursor.BARS_PER_DAY).isEqualTo(36);
    }

    @Test
    @DisplayName("epoch 시점의 rawBar는 0이다")
    void rawBar_atEpoch() {
        assertThat(cursorAt(2026, 9, 14, 9, 0, 0).rawBarIndex()).isZero();
    }

    @Test
    @DisplayName("15 게임분마다 rawBar가 1씩 증가한다")
    void rawBar_barBoundary() {
        assertThat(cursorAt(2026, 9, 14, 9, 15, 0).rawBarIndex()).isEqualTo(1);
        assertThat(cursorAt(2026, 9, 14, 9, 7, 0).rawBarIndex()).isZero();
    }

    @Test
    @DisplayName("폐장~다음 개장 사이엔 rawBar가 멈춰 있다(18:00 == 다음날 09:00)")
    void rawBar_frozenOvernight() {
        assertThat(cursorAt(2026, 9, 14, 18, 0, 0).rawBarIndex())
                .isEqualTo(cursorAt(2026, 9, 15, 9, 0, 0).rawBarIndex())
                .isEqualTo(36);
    }

    @Test
    @DisplayName("rawBar는 봉 수로 순환하지 않고 계속 누적된다(2일차 09:15 → 37)")
    void rawBar_doesNotLoop() {
        // 1일차 9시간(36) + 2일차 15분(1) = 37
        assertThat(cursorAt(2026, 9, 15, 9, 15, 0).rawBarIndex()).isEqualTo(37);
    }

    // ----- 주말 개장(weekend-open-since) -----

    private static final LocalDate WEEKEND_OPEN_SINCE = LocalDate.of(2026, 9, 26);   // 토요일

    private ReplayCursor weekendOpenCursorAt(int y, int mo, int d, int h, int mi) {
        ZonedDateTime now = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZONE);
        GameClock clock = new GameClock(Clock.fixed(now.toInstant(), ZONE), WEEKEND_OPEN_SINCE);
        return new ReplayCursor(clock, new GameProperties(EPOCH, WEEKEND_OPEN_SINCE, null));
    }

    @Test
    @DisplayName("주말 개장: 기준일 이전 주말은 그대로 휴장으로 세서, 설정을 켜도 지나간 커서가 소급해 튀지 않는다")
    void weekendOpen_pastWeekendsUnchanged() {
        // 기준일(9/26) 전의 모든 시점은 주말 휴장 계산과 같아야 한다(9/19~20 주말 포함)
        assertThat(weekendOpenCursorAt(2026, 9, 21, 10, 0).rawBarIndex())
                .isEqualTo(cursorAt(2026, 9, 21, 10, 0, 0).rawBarIndex());
        assertThat(weekendOpenCursorAt(2026, 9, 25, 18, 0).rawBarIndex())
                .isEqualTo(cursorAt(2026, 9, 25, 18, 0, 0).rawBarIndex());
    }

    @Test
    @DisplayName("주말 개장: 기준일 토요일 09:00 은 금요일 18:00 에서 곧장 이어지고, 토요일 장중에 커서가 진행한다")
    void weekendOpen_saturdayContinuesFromFriday() {
        long fridayClose = cursorAt(2026, 9, 25, 18, 0, 0).rawBarIndex();
        assertThat(weekendOpenCursorAt(2026, 9, 26, 9, 0).rawBarIndex()).isEqualTo(fridayClose);
        assertThat(weekendOpenCursorAt(2026, 9, 26, 10, 0).rawBarIndex()).isEqualTo(fridayClose + 4);   // 1시간 = 4봉
        // 토·일 하루씩 온전한 개장일(36봉)로 누적된 뒤 월요일로 이어진다
        assertThat(weekendOpenCursorAt(2026, 9, 28, 9, 0).rawBarIndex())
                .isEqualTo(fridayClose + 2L * ReplayCursor.BARS_PER_DAY);
    }

    @Test
    @DisplayName("주말 개장: 기준일 이후 주말 구간은 개장 시간으로 누적한다")
    void weekendOpen_openSecondsCountsWeekend() {
        // 토 17:30 ~ 일 10:00 = 토 30분 + 일 60분
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 26, 17, 30), at(2026, 9, 27, 10, 0), WEEKEND_OPEN_SINCE))
                .isEqualTo(90 * 60);
        // 기준일 이전 주말(9/19~20)은 설정이 있어도 0
        assertThat(ReplayCursor.openSecondsBetween(at(2026, 9, 19, 10, 0), at(2026, 9, 20, 15, 0), WEEKEND_OPEN_SINCE))
                .isZero();
    }

    // ----- 24시간 장(all-day-open-since) -----

    private static final LocalDate ALL_DAY_OPEN_SINCE = LocalDate.of(2026, 10, 1);   // 목요일

    private ReplayCursor allDayCursorAt(int y, int mo, int d, int h, int mi) {
        ZonedDateTime now = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZONE);
        GameClock clock = new GameClock(Clock.fixed(now.toInstant(), ZONE), WEEKEND_OPEN_SINCE, ALL_DAY_OPEN_SINCE);
        return new ReplayCursor(clock, new GameProperties(EPOCH, WEEKEND_OPEN_SINCE, ALL_DAY_OPEN_SINCE));
    }

    @Test
    @DisplayName("24시간 장: 기준일 이전 시점은 일반 장 계산과 같아 커서가 소급해 튀지 않는다")
    void allDay_pastUnchanged() {
        assertThat(allDayCursorAt(2026, 9, 30, 20, 0).rawBarIndex())
                .isEqualTo(weekendOpenCursorAt(2026, 9, 30, 20, 0).rawBarIndex());
        // 기준일 새벽(전날 거래일 소속)과 기준일 장중 18:00 전까지도 같다
        assertThat(allDayCursorAt(2026, 10, 1, 8, 0).rawBarIndex())
                .isEqualTo(weekendOpenCursorAt(2026, 10, 1, 8, 0).rawBarIndex());
        assertThat(allDayCursorAt(2026, 10, 1, 17, 45).rawBarIndex())
                .isEqualTo(weekendOpenCursorAt(2026, 10, 1, 17, 45).rawBarIndex());
    }

    @Test
    @DisplayName("24시간 장: 18:00 이후에도 커서가 진행하고 하루 96봉을 누적한다")
    void allDay_advancesOvernight() {
        long open = allDayCursorAt(2026, 10, 1, 9, 0).rawBarIndex();
        assertThat(allDayCursorAt(2026, 10, 1, 18, 0).rawBarIndex()).isEqualTo(open + 36);
        assertThat(allDayCursorAt(2026, 10, 2, 0, 0).rawBarIndex()).isEqualTo(open + 60);    // 15시간
        assertThat(allDayCursorAt(2026, 10, 2, 9, 0).rawBarIndex()).isEqualTo(open + 96);    // 24시간
        assertThat(allDayCursorAt(2026, 10, 3, 9, 15).rawBarIndex()).isEqualTo(open + 193);  // 이틀 + 15분
    }

    @Test
    @DisplayName("24시간 장: openSecondsBetween 은 기준일 전후를 각각 9시간·24시간으로 센다")
    void allDay_openSecondsAcrossSince() {
        // 9/30 17:00 ~ 10/2 01:00 = 9/30 1시간 + 10/1 거래일 16시간(09:00~익일 01:00)
        assertThat(ReplayCursor.openSecondsBetween(
                at(2026, 9, 30, 17, 0), at(2026, 10, 2, 1, 0), WEEKEND_OPEN_SINCE, ALL_DAY_OPEN_SINCE))
                .isEqualTo(17L * 60 * 60);
    }
}
