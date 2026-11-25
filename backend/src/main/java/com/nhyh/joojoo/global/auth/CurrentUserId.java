package com.nhyh.joojoo.global.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 인증된 요청에서 현재 사용자 ID(Long)를 컨트롤러 파라미터로 주입받기 위한 애노테이션.
 * CurrentUserIdArgumentResolver 가 SecurityContext 에서 값을 꺼내 주입한다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUserId {
}
