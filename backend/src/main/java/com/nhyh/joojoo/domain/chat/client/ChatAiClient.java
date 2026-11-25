package com.nhyh.joojoo.domain.chat.client;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 챗봇 AI 서버(POST /chat) 호출 클라이언트.
 * 호출 실패·타임아웃·답변 생성 실패는 모두 CHATBOT_UNAVAILABLE 로 변환한다.
 *
 * <p>AI 서버의 status 는 OK 외에도 NO_DATA, FUTURE_BLOCKED 등 "보여줄 안내 문구를 answer 에 담아
 * 내려주는 정상 응답"이 있다. 이런 값까지 장애로 처리하면 "장중이라 오늘 뉴스는 아직 쓸 수 없다"
 * 같은 안내가 실패 메시지로 둔갑하므로, 실제 생성 실패(ERROR)와 answer 누락만 장애로 본다.
 */
@Component
public class ChatAiClient {

    private static final Logger log = LoggerFactory.getLogger(ChatAiClient.class);
    private static final String STATUS_OK = "OK";
    /** AI 서버가 답변 생성에 실패했음을 알리는 status. status 목록은 AI 서버가 소유해 늘어나므로 허용목록 대신 이 값만 건다. */
    private static final String STATUS_ERROR = "ERROR";

    private final RestClient restClient;
    private final String baseUrl;

    public ChatAiClient(ChatAiProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.connectTimeout());
        factory.setReadTimeout(properties.readTimeout());
        this.baseUrl = properties.baseUrl();
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * AI 서버에 질문을 전달하고 완성된 답변을 받아온다.
     * 4xx/5xx, 연결·읽기 타임아웃, status=ERROR, answer 누락·공백은 CHATBOT_UNAVAILABLE 로 처리한다.
     * 그 밖의 status(NO_DATA, FUTURE_BLOCKED 등)는 answer 가 있으면 정상 응답으로 그대로 반환한다.
     */
    public ChatAiResponse chat(ChatAiRequest request) {
        ChatAiResponse response;
        try {
            response = restClient.post()
                    .uri("/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        String body = new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8);
                        log.warn("AI 서버 오류 응답: url={}/chat, status={}, body={}",
                                baseUrl, res.getStatusCode(), body);
                        throw new CustomException(ErrorCode.CHATBOT_UNAVAILABLE);
                    })
                    .body(ChatAiResponse.class);
        } catch (CustomException e) {
            throw e;
        } catch (RestClientException e) {
            log.warn("AI 서버 호출 실패: url={}/chat, cause={}", baseUrl, e.getMessage());
            throw new CustomException(ErrorCode.CHATBOT_UNAVAILABLE);
        }

        if (response == null || response.answer() == null || response.answer().isBlank()
                || STATUS_ERROR.equalsIgnoreCase(response.status())) {
            log.warn("AI 서버 답변 생성 실패: url={}/chat, status={}",
                    baseUrl, response == null ? null : response.status());
            throw new CustomException(ErrorCode.CHATBOT_UNAVAILABLE);
        }
        if (!STATUS_OK.equalsIgnoreCase(response.status())) {
            // 근거를 찾지 못했거나 게임 시점상 공개할 수 없는 경우. 어떤 질문이 여기로 오는지 관측해 정책 조정의 근거로 삼는다.
            log.info("AI 서버 안내 응답 수신: url={}/chat, status={}", baseUrl, response.status());
        }
        return response;
    }
}
