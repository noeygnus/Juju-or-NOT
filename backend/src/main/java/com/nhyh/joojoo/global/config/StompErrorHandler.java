package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ErrorResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class StompErrorHandler extends StompSubProtocolErrorHandler {

    private final ObjectMapper objectMapper;

    public StompErrorHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public @Nullable Message<byte[]> handleClientMessageProcessingError(@Nullable Message<byte[]> clientMessage, Throwable ex) {

        ErrorCode errorCode = resolveErrorCode(ex);
        return buildErrorFrame(errorCode);
    }

    private ErrorCode resolveErrorCode(Throwable ex) {
        Throwable cause = ex;
        while(cause != null) {
            if (cause instanceof CustomException customException) {
                return customException.getErrorCode();
            }
            cause = cause.getCause();
        }
        return ErrorCode.INTERNAL_SERVER_ERROR;
    }

    private Message<byte[]> buildErrorFrame(ErrorCode errorCode) {
        byte[] payload = toJsonBytes(ErrorResponse.of(errorCode));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
        accessor.setMessage(errorCode.getMessage());
        accessor.setContentType(MimeTypeUtils.APPLICATION_JSON);
        accessor.setLeaveMutable(true);

        return MessageBuilder.createMessage(payload, accessor.getMessageHeaders());
    }

    private byte[] toJsonBytes(ErrorResponse body) {
        try {
            return objectMapper.writeValueAsBytes(body);
        } catch (JacksonException e) {
            return new byte[0];
        }
    }
}
