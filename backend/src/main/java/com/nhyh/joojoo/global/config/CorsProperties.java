package com.nhyh.joojoo.global.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * CORS 설정 값. (application.yaml 의 cors.* 바인딩)
 * allowedOrigins 는 credentials 포함 요청을 허용하기 위해 정확한 origin 목록으로 지정한다.
 */
@ConfigurationProperties(prefix = "cors")
public record CorsProperties(
        List<String> allowedOrigins
) {
}
