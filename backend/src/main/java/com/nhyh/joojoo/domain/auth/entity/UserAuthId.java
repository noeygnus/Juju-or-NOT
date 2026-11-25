package com.nhyh.joojoo.domain.auth.entity;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * UserAuth 복합 키 (user_id + provider).
 * 한 회원이 여러 provider(google, ssafy)로 인증을 연결할 수 있으므로 provider 를 키에 포함한다.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class UserAuthId implements Serializable {

    private Long userId;

    private AuthProvider provider;
}
