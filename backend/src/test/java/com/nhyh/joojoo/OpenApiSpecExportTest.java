package com.nhyh.joojoo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 앱 전체를 부팅해 springdoc 이 만든 OpenAPI 스펙을 build/openapi.json 으로 저장한다.
 * 스펙은 런타임에 컨트롤러를 읽어 생성되므로, 비교(oasdiff)하려면 부팅이 필요하다.
 * 일반 test 태스크에서는 제외되고 ./gradlew openApiSpec 으로만 실행된다. (Docker 필요)
 * 인프라는 Postgres 만 컨테이너로 띄우고, Kafka·Redis 는 부팅에 필요 없도록 관련 기능을 끈다.
 */
@SpringBootTest(properties = {
        "spring.jpa.show-sql=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false",
        "game.engine.enabled=false",
        "messaging.outbox.relay.enabled=false",
        // 스펙 추출에는 쓰이지 않지만 placeholder 해석을 위해 필요한 더미 값들
        "jwt.secret=openapi-export-dummy-secret-0123456789abcdef",
        "oauth.providers.google.client-id=dummy",
        "oauth.providers.google.client-secret=dummy",
        "oauth.providers.google.redirect-uri=http://localhost/dummy",
        "oauth.providers.ssafy.client-id=dummy",
        "oauth.providers.ssafy.client-secret=dummy",
        "oauth.providers.ssafy.redirect-uri=http://localhost/dummy",
        "krx.stock-price.base-url=http://localhost/dummy",
        "krx.stock-price.service-key=dummy",
        "krx.etf-price.base-url=http://localhost/dummy",
        "krx.etf-price.service-key=dummy",
})
@AutoConfigureMockMvc
@Testcontainers
@Tag("openapi-export")
class OpenApiSpecExportTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exportOpenApiSpec() throws Exception {
        String spec = mockMvc.perform(get("/v1/api-docs"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        Path out = Path.of("build", "openapi.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, spec, StandardCharsets.UTF_8);
    }
}
