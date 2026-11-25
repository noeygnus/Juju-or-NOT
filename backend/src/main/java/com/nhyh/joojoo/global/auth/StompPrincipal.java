package com.nhyh.joojoo.global.auth;

import java.security.Principal;

/**
 * WebSocket 세션에 심을 인증 주체.
 * getName()이 사용자 식별자가 되며, /user/** destination 라우팅의 키로 쓰인다.
 */
public class StompPrincipal implements Principal {

    private final String name;

    public StompPrincipal(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }
}
