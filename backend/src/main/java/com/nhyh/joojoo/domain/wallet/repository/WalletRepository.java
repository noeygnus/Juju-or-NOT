package com.nhyh.joojoo.domain.wallet.repository;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    /**
     * 체결 시 잔액 차감/적립을 위해 지갑 행을 비관적 쓰기 락(SELECT ... FOR UPDATE)으로 조회한다.
     * 같은 사용자의 동시 체결이 잔액을 이중으로 사용하지 못하도록 직렬화한다. (트랜잭션 내에서 호출)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.userId = :userId")
    Optional<Wallet> findByUserIdForUpdate(@Param("userId") Long userId);
}
