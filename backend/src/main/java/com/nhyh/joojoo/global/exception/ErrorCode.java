package com.nhyh.joojoo.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 발생 가능한 ErrorCode 정의
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // Stocks
    INVALID_SCOPE(HttpStatus.BAD_REQUEST, "지원하지 않는 종목 조회 범위입니다."),
    INVALID_PAGE(HttpStatus.BAD_REQUEST, "페이지 번호가 올바르지 않습니다."),
    INVALID_SIZE(HttpStatus.BAD_REQUEST, "페이지당 조회 개수가 올바르지 않습니다."),
    INVALID_LIMIT(HttpStatus.BAD_REQUEST, "조회할 종목 수가 올바르지 않습니다."),
    MARKET_DATA_NOT_FOUND(HttpStatus.NOT_FOUND, "종목 시세 데이터를 찾을 수 없습니다."),
    STOCK_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 종목입니다."),
    INVALID_PERIOD(HttpStatus.BAD_REQUEST, "조회 기간이 올바르지 않습니다."),
    INVALID_INTERVAL(HttpStatus.BAD_REQUEST, "봉 단위가 올바르지 않습니다."),
    INVALID_CHART_INTERVAL(HttpStatus.BAD_REQUEST, "지원하지 않는 기간과 봉 조합입니다."),

    // Common
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청값이 올바르지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인 정보가 유효하지 않습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
    WALLET_NOT_FOUND(HttpStatus.NOT_FOUND, "사용자 지갑이 생성되지 않았습니다."),

    // Auth / OAuth
    UNSUPPORTED_PROVIDER(HttpStatus.BAD_REQUEST, "지원하지 않는 소셜 로그인 제공자입니다."),
    OAUTH_CODE_INVALID(HttpStatus.UNAUTHORIZED, "authorization code가 유효하지 않거나 만료·이미 사용되었습니다."),
    REFRESH_TOKEN_REQUIRED(HttpStatus.BAD_REQUEST, "리프레시 토큰이 필요합니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 리프레시 토큰입니다."),

    // User / Profile
    NICKNAME_REQUIRED(HttpStatus.BAD_REQUEST, "닉네임을 입력해주세요."),
    INVALID_NICKNAME_LENGTH(HttpStatus.BAD_REQUEST, "닉네임은 1~20자여야 합니다."),
    CHARACTER_REQUIRED(HttpStatus.BAD_REQUEST, "캐릭터를 선택해주세요."),
    USER_NOT_ACTIVE(HttpStatus.FORBIDDEN, "온보딩을 완료하지 않은 사용자입니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."),
    CHARACTER_NOT_FOUND(HttpStatus.NOT_FOUND, "선택한 캐릭터가 존재하지 않습니다."),
    NICKNAME_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    PROFILE_ALREADY_COMPLETED(HttpStatus.CONFLICT, "이미 초기 프로필 설정을 완료했습니다."),
    PROFILE_UPDATE_REQUIRED(HttpStatus.BAD_REQUEST, "수정할 프로필 정보를 입력해 주세요."),

    // Game
    INVALID_GAME_TYPE(HttpStatus.BAD_REQUEST, "지원하지 않는 게임 타입입니다."),
    INVALID_CHOICE_NUMBER(HttpStatus.BAD_REQUEST, "선택한 선지 번호가 유효하지 않습니다."),
    GAME_SESSION_ACCESS_DENIED(HttpStatus.FORBIDDEN, "다른 사용자의 게임 세션에 접근할 수 없습니다."),
    GAME_SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "게임 세션을 찾을 수 없습니다."),
    GAME_SESSION_NOT_PLAYING(HttpStatus.CONFLICT, "게임 세션이 진행 중 상태가 아닙니다."),
    QUIZ_NOT_IN_SESSION(HttpStatus.NOT_FOUND, "해당 게임 세션에 배정되지 않은 퀴즈입니다."),
    QUIZ_ALREADY_ANSWERED(HttpStatus.CONFLICT, "이미 답변을 제출한 문제입니다."),
    INVALID_COIN_COUNT(HttpStatus.BAD_REQUEST, "획득 코인 개수가 유효하지 않습니다."),
    INVALID_COLLISION_COUNT(HttpStatus.BAD_REQUEST, "새 충돌 횟수가 유효하지 않습니다."),
    WRONG_ANSWER_NOTE_ACCESS_DENIED(HttpStatus.FORBIDDEN, "다른 사용자의 오답노트에 접근할 수 없습니다."),

    // Orders
    INVALID_SIDE(HttpStatus.BAD_REQUEST, "지원하지 않는 주문 방향입니다."),
    INVALID_QUANTITY(HttpStatus.BAD_REQUEST, "주문 수량이 올바르지 않습니다."),
    INVALID_ORDER_ID(HttpStatus.BAD_REQUEST, "주문 ID 형식이 올바르지 않습니다."),
    INVALID_ORDER_TYPE(HttpStatus.BAD_REQUEST, "지원하지 않는 주문 유형입니다."),
    INVALID_LIMIT_PRICE(HttpStatus.BAD_REQUEST, "지정가가 올바르지 않습니다."),
    MARKET_CLOSED(HttpStatus.CONFLICT, "장이 열려 있지 않아 예약 주문을 접수할 수 없습니다."),
    INSUFFICIENT_BALANCE(HttpStatus.CONFLICT, "매수에 필요한 잔액이 부족합니다."),
    INSUFFICIENT_HOLDING(HttpStatus.CONFLICT, "매도에 필요한 보유 수량이 부족합니다."),
    ORDER_ID_CONFLICT(HttpStatus.CONFLICT, "동일한 주문 ID가 다른 주문 내용으로 이미 사용되었습니다."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 주문입니다."),
    ORDER_FORBIDDEN(HttpStatus.FORBIDDEN, "다른 사용자의 주문에 접근할 수 없습니다."),
    ORDER_NOT_CANCELLABLE(HttpStatus.CONFLICT, "취소할 수 없는 주문 상태입니다."),

    // Rankings
    INVALID_RANKING_TYPE(HttpStatus.BAD_REQUEST, "지원하지 않는 랭킹 기준입니다."),
    RANKING_NOT_READY(HttpStatus.CONFLICT, "랭킹 데이터가 아직 준비되지 않았습니다."),

    // Portfolio
    INVALID_DATE(HttpStatus.BAD_REQUEST, "날짜 형식이 올바르지 않습니다."),
    INVALID_MONTH(HttpStatus.BAD_REQUEST, "조회 월 형식이 올바르지 않습니다."),

    // News
    INVALID_SESSION_NO(HttpStatus.BAD_REQUEST, "세션 번호가 올바르지 않습니다."),
    FUTURE_SESSION_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "아직 도래하지 않은 장의 이슈는 조회할 수 없습니다."),
    ISSUE_NOT_FOUND(HttpStatus.NOT_FOUND, "해당 이슈 정보를 찾을 수 없습니다."),

    // Chat
    INVALID_MESSAGE(HttpStatus.BAD_REQUEST, "질문이 비어있거나 형식이 올바르지 않습니다."),
    CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND, "대화를 찾을 수 없습니다."),
    CONVERSATION_ACCESS_DENIED(HttpStatus.FORBIDDEN, "다른 사용자의 대화에 접근할 수 없습니다."),
    CHATBOT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "챗봇 응답 생성에 실패했습니다."),
    CHATBOT_BUSY(HttpStatus.TOO_MANY_REQUESTS, "챗봇 요청이 많아 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;
}

