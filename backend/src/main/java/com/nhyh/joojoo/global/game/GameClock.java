package com.nhyh.joojoo.global.game;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 게임 시각과 거래일을 판정한다. 엔진·차트·상세가 공유한다.
 * 게임 시간 모델: 실제 시간과 1:1, 개장일 09:00~18:00(Asia/Seoul) 개장.
 * 개장일은 평일(월~금)이고, {@code game.weekend-open-since} 가 설정되면 그 날짜(포함)부터 토·일도 개장일이다.
 * {@code game.all-day-open-since} 가 설정되면 그 날짜(포함)에 시작하는 거래일부터 24시간 장(09:00~다음날 09:00)이다.
 * 거래일 D 의 장은 항상 D 09:00 에 시작하고, 09:00 이전 시각은 전날 거래일에 속한다.
 */
@Component
public class GameClock {

    static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    public static final LocalTime OPEN = LocalTime.of(9, 0);
    /** 일반 장(09:00~18:00)의 마감 시각. 24시간 장은 다음날 OPEN 에 마감한다({@link #sessionClose}). */
    public static final LocalTime CLOSE = LocalTime.of(18, 0);

    /** 거래일 하루의 개장 초: 일반 장 9시간(32,400), 24시간 장 24시간(86,400). */
    static final long REGULAR_SESSION_SECONDS = CLOSE.toSecondOfDay() - OPEN.toSecondOfDay();
    static final long ALL_DAY_SESSION_SECONDS = 24L * 60 * 60;

    /** 등락률 기준가를 끊는 구간(분). 09:00 개장 기준 그리드(09:00·09:15·09:30…)와 맞물린다. */
    public static final int BASELINE_INTERVAL_MINUTES = 15;

    private final Clock clock;
    /** 이 날짜(포함)부터 주말도 개장일. null 이면 주말은 항상 휴장. */
    private final LocalDate weekendOpenSince;
    /** 이 날짜(포함)에 시작하는 거래일부터 24시간 장. null 이면 항상 09:00~18:00. */
    private final LocalDate allDayOpenSince;

    /** 운영용: 시스템 시계(Asia/Seoul, 1:1 실시간). 스프링이 이 생성자를 쓴다. */
    @Autowired
    public GameClock(GameProperties properties) {
        this(Clock.system(ZONE), properties.weekendOpenSince(), properties.allDayOpenSince());
    }

    /** 테스트용: Clock.fixed 등을 주입해 시각을 고정한다(주말 휴장). */
    GameClock(Clock clock) {
        this(clock, null, null);
    }

    /** 테스트용: 시각 고정 + 주말 개장 기준일. */
    GameClock(Clock clock, LocalDate weekendOpenSince) {
        this(clock, weekendOpenSince, null);
    }

    /** 테스트용: 시각 고정 + 주말 개장 기준일 + 24시간 장 기준일. */
    GameClock(Clock clock, LocalDate weekendOpenSince, LocalDate allDayOpenSince) {
        this.clock = clock;
        this.weekendOpenSince = weekendOpenSince;
        this.allDayOpenSince = allDayOpenSince;
    }

    public ZonedDateTime now() {
        return ZonedDateTime.now(clock);
    }

    /** 지금이 속한 거래일이 개장일이 아니거나(주말 휴장) 그 거래일 마감 시각 이후면 폐장. */
    public boolean isOpen() {
        ZonedDateTime n = now();
        LocalDate day = sessionDateOf(n);
        return isMarketDay(day, weekendOpenSince) && n.isBefore(sessionClose(day, allDayOpenSince));
    }

    /**
     * 기준 거래일. 09:00 이전이면 직전 일자를 후보로 삼고, 후보가 개장일이 아니면 직전 개장일까지 롤백한다.
     * (주말 휴장이면 예: 토·일요일, 또는 월요일 개장 전 → 직전 금요일. 주말 개장 이후엔 토·일도 그날 자체가 거래일)
     */
    public LocalDate currentTradingDay() {
        return rollBackToMarketDay(sessionDateOf(now()), weekendOpenSince);
    }

    public ZonedDateTime currentMinuteStart() {
        return now().truncatedTo(ChronoUnit.MINUTES);
    }

    /** 기준 거래일의 마감 시각(일반 장 18:00, 24시간 장 다음날 09:00). 예약 주문의 당일 유효기간(expiresAt) 계산에 쓴다. */
    public ZonedDateTime currentSessionClose() {
        return sessionClose(currentTradingDay(), allDayOpenSince);
    }

    /**
     * 최신 완성 시세의 기준 시각. 장중이면 진행 중 분 시작(= 완성 봉 구간의 exclusive 상한),
     * 폐장·개장 전(주말 포함)이면 기준 거래일 마감 시각(일반 장 18:00).
     * 시세 조회의 asOf 및 완성 봉 구간 상한(toExclusive)으로 차트·시세 스냅샷·거래량 랭킹이 공유한다.
     */
    public ZonedDateTime currentMarketTime() {
        return isOpen()
                ? currentMinuteStart()
                : currentSessionClose();
    }

    /**
     * 등락률 기준 시각(직전 15분 경계). 이 시각 "이전" 마지막 1분봉의 종가가 기준가가 된다.
     * <ul>
     *   <li>장중: 현재 시각을 15분 그리드로 내린 값(예: 09:37 → 09:30).
     *       09:00~09:14 구간은 09:00 이 되어 09:00 이전 봉, 즉 전일 종가가 기준가가 된다.</li>
     *   <li>폐장·개장 전(주말 포함): 기준 거래일의 마지막 15분 구간 시작(= 마감-15분, 일반 장 17:45).
     *       그날 마지막 15분 등락을 그대로 보여 준다(폐장 중 0% 고정 방지). 주말이면 직전 금요일 17:45.</li>
     * </ul>
     * 등락률 정의를 목록·상세·랭킹 REST 와 실시간 브로드캐스트가 공유한다.
     */
    public ZonedDateTime currentBaselineMark() {
        if (isOpen()) {
            ZonedDateTime n = now();
            return n.truncatedTo(ChronoUnit.MINUTES)
                    .minusMinutes(n.getMinute() % BASELINE_INTERVAL_MINUTES);
        }
        return currentSessionClose().minusMinutes(BASELINE_INTERVAL_MINUTES);
    }

    /** 지금(now)의 달력 날짜가 개장일인지. 스케줄러가 휴장일(주말 휴장 시 토·일) 실행을 건너뛰는 데 쓴다. */
    public boolean isMarketDayNow() {
        return isMarketDay(now().toLocalDate(), weekendOpenSince);
    }

    /**
     * 개장일 여부: 평일이거나, 주말 개장 기준일(weekendOpenSince, 포함) 이후의 토·일.
     * 개폐장 판정·거래일 롤백·커서 누적(ReplayCursor)이 단일 출처로 공유한다.
     */
    static boolean isMarketDay(LocalDate date, LocalDate weekendOpenSince) {
        return !isWeekend(date) || (weekendOpenSince != null && !date.isBefore(weekendOpenSince));
    }

    /** 시각이 속한 거래일(롤백 전). 09:00 이전이면 전날, 아니면 그날. */
    static LocalDate sessionDateOf(ZonedDateTime dt) {
        return dt.toLocalTime().isBefore(OPEN) ? dt.toLocalDate().minusDays(1) : dt.toLocalDate();
    }

    /** 거래일 day 의 개장 초. allDayOpenSince(포함) 이후 거래일은 24시간, 그 전은 9시간. */
    static long sessionSeconds(LocalDate day, LocalDate allDayOpenSince) {
        return allDayOpenSince != null && !day.isBefore(allDayOpenSince)
                ? ALL_DAY_SESSION_SECONDS
                : REGULAR_SESSION_SECONDS;
    }

    /** 거래일 day 의 마감 시각(= day 09:00 + 개장 초). */
    static ZonedDateTime sessionClose(LocalDate day, LocalDate allDayOpenSince) {
        return ZonedDateTime.of(day, OPEN, ZONE).plusSeconds(sessionSeconds(day, allDayOpenSince));
    }

    /** 주말(토·일) 여부. */
    static boolean isWeekend(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    /** 개장일이 아니면 직전 개장일로 당긴다(주말 휴장이면 토·일 → 금요일). 개장일은 그대로 둔다. */
    private static LocalDate rollBackToMarketDay(LocalDate date, LocalDate weekendOpenSince) {
        LocalDate d = date;
        while (!isMarketDay(d, weekendOpenSince)) {
            d = d.minusDays(1);
        }
        return d;
    }
}
