package com.nhyh.joojoo.domain.chat.client;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 챗봇 AI 서버(POST /chat) 연동 설정.
 * 답변 생성이 수 초~수십 초 걸릴 수 있어 read-timeout 을 넉넉히 둔다.
 */
@ConfigurationProperties(prefix = "ai.chat")
public record ChatAiProperties(
    String baseUrl,
    Duration connectTimeout,
    Duration readTimeout
) {
}
