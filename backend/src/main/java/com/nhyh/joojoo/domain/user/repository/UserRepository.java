package com.nhyh.joojoo.domain.user.repository;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByNickname(String nickname);

    boolean existsByNicknameAndIdNot(String nickname, Long id);

    /** 랭킹 대상은 온보딩을 마친 활성 유저뿐이므로 상태로 걸러 조회한다. */
    List<User> findByStatus(UserStatus status);
}
