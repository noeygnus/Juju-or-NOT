package com.nhyh.joojoo.global.game;

/**
 * 시세 발행 리더십을 좌우하는 잠금 연산. 구현은 PostgreSQL advisory lock을 전용 연결에서 수행한다.
 * SQL 실행 지점을 이 경계로 분리해, {@link EngineLeadership}의 상태 전이를 단위 테스트로 검증할 수 있게 한다.
 */
public interface LeaderLock {

    /** 전용 연결에서 리더십(advisory lock) 획득을 시도한다. 획득했거나 이미 보유 중이면 true. */
    boolean tryAcquire();

    /**
     * 리더십을 보유한 전용 연결이 살아있는지 확인한다.
     * 연결이 끊기면 PostgreSQL이 락을 자동 해제하므로, 이 결과가 false면 리더에서 강등해야 한다.
     */
    boolean isConnectionAlive();

    /** 리더십을 해제하고(pg_advisory_unlock) 전용 연결을 정리한다. */
    void release();
}
