package com.nhyh.joojoo.global.game;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * PostgreSQL advisory lock을 <b>메인 Hikari 풀 밖의 전용 연결 1개</b>에서 잡아 시세 발행 리더십을 나타낸다.
 *
 * <p>전용 연결을 쓰는 이유: 풀 커넥션은 maxLifetime 만료 등으로 교체될 수 있어, 그 위에 잡은 세션 단위
 * advisory lock이 의도치 않게 풀린다. 반대로 전용 연결이 (구 인스턴스 종료 등으로) 끊기면 PostgreSQL이
 * 락을 자동 해제하므로, 신 인스턴스가 자연스럽게 리더를 승계한다.
 *
 * <p>같은 조건({@code game.engine.enabled=true})의 인스턴스들이 동일 키로 경합하며, 획득한 1대만 리더가 된다.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class PgAdvisoryLock implements LeaderLock {

    /** 시세 발행 리더 식별용 advisory lock 키. 같은 DB 안에서 이 키로 경합한다(임의 고정 상수). */
    private static final long LOCK_KEY = 771_015L;

    private final String url;
    private final String username;
    private final String password;

    /** 전용 연결. 이 연결이 락을 보유한다(획득 실패 시엔 재시도용으로 열어 둔다). */
    private Connection connection;

    public PgAdvisoryLock(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    @Override
    public synchronized boolean tryAcquire() {
        try {
            ensureConnection();
            try (PreparedStatement ps = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
                ps.setLong(1, LOCK_KEY);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() && rs.getBoolean(1);
                }
            }
        } catch (SQLException e) {
            log.warn("[LEADER] advisory lock 획득 실패(다음 주기 재시도)", e);
            closeQuietly();
            return false;
        }
    }

    @Override
    public synchronized boolean isConnectionAlive() {
        if (connection == null) {
            return false;
        }
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT 1")) {
            return rs.next();
        } catch (SQLException e) {
            log.warn("[LEADER] 전용 연결 확인 실패(끊김으로 간주)", e);
            return false;
        }
    }

    @Override
    public synchronized void release() {
        if (connection == null) {
            return;
        }
        try (PreparedStatement ps = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
            ps.setLong(1, LOCK_KEY);
            ps.execute();
        } catch (SQLException e) {
            log.warn("[LEADER] advisory unlock 실패(연결 정리로 대체)", e);
        } finally {
            closeQuietly();
        }
    }

    private void ensureConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = DriverManager.getConnection(url, username, password);
        }
    }

    private void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // 정리 목적이므로 무시한다.
            }
            connection = null;
        }
    }
}
