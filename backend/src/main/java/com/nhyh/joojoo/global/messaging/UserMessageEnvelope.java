package com.nhyh.joojoo.global.messaging;

import tools.jackson.databind.JsonNode;

/**
 * Redis 채널로 오가는 사용자 메시지 봉투.
 *
 * @param userId      STOMP user destination 라우팅 키(= principal 이름, userId 문자열)
 * @param destination {@code convertAndSendToUser} 에 넘기는 /queue 이하 경로 (예: {@code /queue/chat})
 * @param payload     클라이언트에 그대로 보낼 메시지 본문(JSON)
 */
public record UserMessageEnvelope(String userId, String destination, JsonNode payload) {
}
