package com.nhyh.joojoo.domain.auth.oauth;

import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * provider 에 맞는 OAuthClient 구현체를 찾아준다.
 * 등록된 구현체가 없는 provider 요청은 미지원으로 처리한다.
 */
@Component
public class OAuthClientResolver {

    private final Map<AuthProvider, OAuthClient> clients;

    public OAuthClientResolver(List<OAuthClient> oAuthClients) {
        this.clients = new EnumMap<>(AuthProvider.class);
        for (OAuthClient client : oAuthClients) {
            this.clients.put(client.provider(), client);
        }
    }

    public OAuthClient resolve(AuthProvider provider) {
        OAuthClient client = clients.get(provider);
        if (client == null) {
            throw new CustomException(ErrorCode.UNSUPPORTED_PROVIDER);
        }
        return client;
    }
}
