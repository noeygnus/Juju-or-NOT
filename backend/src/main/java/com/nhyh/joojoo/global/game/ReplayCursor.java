package com.nhyh.joojoo.global.game;

import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 게임 시각에서 리플레이 커서를 결정론적으로 유도한다.
 * 커서 = (epoch~now 개장 초 / 봉당 초) mod 봉수 → DB 저장 없이 재시작/재배포에도 동일하게 복원된다.
 * epoch는 고정 상수(프로퍼티)여야 하며 "서버 시작 시각"으로 잡으면 재배포마다 리셋되므로 금지.
 */
@Component
public class ReplayCursor {

    public static final int GAME_MINUTES_PER_BAR = 15;
    public static final int SECONDS_PER_BAR = GAME_MINUTES_PER_BAR * 60;       // 900
    /**
     * 세션 블록의 봉 수(36 = 일반 장 9시간 / 15분). 뉴스 세션 번호(1~36)가 이 블록 단위로 순환한다.
     * 24시간 장(하루 96봉) 이후에도 뉴스 API 스펙 유지를 위해 36봉 블록을 그대로 쓴다(달력상 하루와 일치하지 않음).
     */
    public static final int BARS_PER_DAY = (int) (GameClock.REGULAR_SESSION_SECONDS / SECONDS_PER_BAR);

    private final GameClock clock;
    private final ZonedDateTime epoch;
    /** 이 날짜(포함)부터 주말도 개장 시간으로 누적한다. null 이면 주말은 누적하지 않는다. GameClock 과 같은 설정. */
    private final LocalDate weekendOpenSince;
    /** 이 날짜(포함)에 시작하는 거래일부터 24시간을 누적한다. null 이면 9시간. GameClock 과 같은 설정. */
    private final LocalDate allDayOpenSince;

    public ReplayCursor(GameClock clock, GameProperties properties) {
        this.clock = clock;
        // 부팅 시 파싱(잘못된 값이면 즉시 실패) + 게임 존으로 정규화
        this.epoch = ZonedDateTime.parse(properties.epoch())
                .withZoneSameInstant(clock.now().getZone());
        this.weekendOpenSince = properties.weekendOpenSince();
        this.allDayOpenSince = properties.allDayOpenSince();
    }

    /** 현재 게임 시각 기준 커서 위치. barCount=재생할 일봉 총수(loop 기준). */
    public CursorPosition position(int barCount) {
        if (barCount <= 0) {
            return new CursorPosition(0, 0.0);
        }
        long openSec = openSecondsBetween(epoch, clock.now(), weekendOpenSince, allDayOpenSince);
        long rawBar = openSec / SECONDS_PER_BAR;
        int barIndex = (int) (rawBar % barCount);
        double progress = (double) (openSec % SECONDS_PER_BAR) / SECONDS_PER_BAR;
        return new CursorPosition(barIndex, progress);
    }

    /**
     * epoch 이후 누적 개장 시간 기준 rawBar 인덱스(순환 전). 0-based, 단조 증가.
     * position()의 barIndex는 barCount로 순환(mod)되지만, 이 값은 순환하지 않아
     * "오늘 몇 번째 장(rawBar % BARS_PER_DAY)" 계산 등에 쓴다.
     */
    public long rawBarIndex() {
        return openSecondsBetween(epoch, clock.now(), weekendOpenSince, allDayOpenSince) / SECONDS_PER_BAR;
    }

    /** 주말 휴장·일반 장 기준 누적(주말 개장·24시간 장 설정 없음). */
    static long openSecondsBetween(ZonedDateTime from, ZonedDateTime to) {
        return openSecondsBetween(from, to, null, null);
    }

    /** 일반 장 기준 누적(24시간 장 설정 없음). */
    static long openSecondsBetween(ZonedDateTime from, ZonedDateTime to, LocalDate weekendOpenSince) {
        return openSecondsBetween(from, to, weekendOpenSince, null);
    }

    /**
     * from~to 사이의 개장 초만 누적한다. 거래일 D 의 장은 D 09:00 부터 일반 장 9시간, 24시간 장이면 다음날 09:00 까지.
     * 폐장 구간과 휴장일은 세지 않아, 금요일 종료 지점에서 다음 개장일로 곧장 이어진다.
     * 주말은 weekendOpenSince(포함) 이후 것만 개장일로, 24시간 장은 allDayOpenSince(포함) 이후 거래일만 센다 —
     * 기준일 이전은 그대로 남겨, 설정을 켜도 이미 지나간 구간이 소급 누적되어 커서가 앞으로 튀지 않게 한다.
     */
    static long openSecondsBetween(ZonedDateTime from, ZonedDateTime to,
                                   LocalDate weekendOpenSince, LocalDate allDayOpenSince) {
        if (!to.isAfter(from)) {
            return 0;
        }
        LocalDate fromDay = GameClock.sessionDateOf(from);
        LocalDate toDay = GameClock.sessionDateOf(to);
        return sessionSecondsBetween(fromDay, toDay, weekendOpenSince, allDayOpenSince)
                + elapsedInSession(to, weekendOpenSince, allDayOpenSince)
                - elapsedInSession(from, weekendOpenSince, allDayOpenSince);
    }

    /** 거래일 from(포함)~to(제외)의 개장 초 합. 24시간 장 기준일 전후로 나눠 하루 개장 초를 곱한다. */
    private static long sessionSecondsBetween(LocalDate from, LocalDate to,
                                              LocalDate weekendOpenSince, LocalDate allDayOpenSince) {
        if (allDayOpenSince == null || !allDayOpenSince.isBefore(to)) {
            return marketDaysBetween(from, to, weekendOpenSince) * GameClock.REGULAR_SESSION_SECONDS;
        }
        LocalDate split = from.isAfter(allDayOpenSince) ? from : allDayOpenSince;
        return marketDaysBetween(from, split, weekendOpenSince) * GameClock.REGULAR_SESSION_SECONDS
                + marketDaysBetween(split, to, weekendOpenSince) * GameClock.ALL_DAY_SESSION_SECONDS;
    }

    /** from(포함)~to(제외) 사이의 개장일 수 = 평일 수 + 주말 개장 기준일 이후의 토·일 수. */
    private static long marketDaysBetween(LocalDate from, LocalDate to, LocalDate weekendOpenSince) {
        long days = weekdaysBetween(from, to);
        if (weekendOpenSince != null) {
            LocalDate openFrom = from.isAfter(weekendOpenSince) ? from : weekendOpenSince;
            if (openFrom.isBefore(to)) {
                days += ChronoUnit.DAYS.between(openFrom, to) - weekdaysBetween(openFrom, to);
            }
        }
        return days;
    }

    /** from(포함)~to(제외) 사이의 평일(월~금) 수. */
    private static long weekdaysBetween(LocalDate from, LocalDate to) {
        long totalDays = ChronoUnit.DAYS.between(from, to);
        if (totalDays <= 0) {
            return 0;
        }
        // 온전한 주(7일)마다 평일 5일. 나머지(<7일)만 요일을 돌며 주말을 뺀다.
        long weekdays = (totalDays / 7) * 5;
        DayOfWeek dow = from.getDayOfWeek();
        for (long i = 0; i < totalDays % 7; i++) {
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY) {
                weekdays++;
            }
            dow = dow.plus(1);
        }
        return weekdays;
    }

    /**
     * dt 가 속한 거래일의 09:00부터 dt까지 경과한 개장 초 (0~그 거래일 개장 초로 clamp).
     * 휴장일(주말 휴장 시 토·일)은 개장하지 않으므로 0.
     */
    private static long elapsedInSession(ZonedDateTime dt, LocalDate weekendOpenSince, LocalDate allDayOpenSince) {
        LocalDate day = GameClock.sessionDateOf(dt);
        if (!GameClock.isMarketDay(day, weekendOpenSince)) {
            return 0;
        }
        long sec = ChronoUnit.SECONDS.between(ZonedDateTime.of(day, GameClock.OPEN, dt.getZone()), dt);
        return Math.min(GameClock.sessionSeconds(day, allDayOpenSince), sec);
    }
}
