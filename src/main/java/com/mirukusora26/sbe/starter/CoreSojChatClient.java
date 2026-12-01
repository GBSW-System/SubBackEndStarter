package com.mirukusora26.sbe.starter;

import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** SOJ의 문제 채팅을 현재 사용자 위임과 이 서비스 계정으로 코어에 요청한다. */
public final class CoreSojChatClient {
    private static final String CHAT = "/service-account/soj/chat";
    private static final String SESSION = CHAT + "/{problemId}";
    private static final String DELEGATION_HEADER = "X-SBE-Delegation-Token";
    private static final Pattern BEARER = Pattern.compile("Bearer sbe_dlg_[A-Za-z0-9_-]{43}");

    private final Optional<CoreApiClient> core;

    CoreSojChatClient(Optional<CoreApiClient> core) {
        this.core = core;
    }

    /** 사용자가 열었던 문제 채팅을 문제 번호 역순으로 조회한다. */
    public ResponseEntity<byte[]> list(String authorization, Long beforeId, Integer limit) {
        return exchange(connection(authorization).http().get().uri(uri -> uri.path(CHAT)
                .queryParamIfPresent("beforeId", Optional.ofNullable(beforeId))
                .queryParamIfPresent("limit", Optional.ofNullable(limit)).build()), authorization);
    }

    /** 사용자의 문제 채팅을 열고, 첫 요청이면 같은 번호의 채팅을 만든다. */
    public ResponseEntity<byte[]> open(String authorization, long problemId) {
        return exchange(connection(authorization).http().post().uri(SESSION, problemId), authorization);
    }

    /** 사용자의 문제 채팅 기록을 조회한다. */
    public ResponseEntity<byte[]> messages(String authorization, long problemId, Long beforeId, Long afterId,
                                          Integer limit) {
        return exchange(connection(authorization).http().get().uri(uri -> uri.path(SESSION + "/messages")
                .queryParamIfPresent("beforeId", Optional.ofNullable(beforeId))
                .queryParamIfPresent("afterId", Optional.ofNullable(afterId))
                .queryParamIfPresent("limit", Optional.ofNullable(limit)).build(problemId)), authorization);
    }

    /** 질문과 외부 처리 동의를 코어에 전달하고 저장된 대화를 받는다. */
    public ResponseEntity<byte[]> turn(String authorization, long problemId, String content,
                                      Boolean allowExternalProcessing, String decompositionStrategy, String sourceCode) {
        return exchange(connection(authorization).chatTurns().post().uri(SESSION + "/ai-turns", problemId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new Turn(content, allowExternalProcessing, decompositionStrategy, sourceCode)), authorization);
    }

    /** SOJ에서 외부 처리 동의를 확인한 문제와 분해 전략을 코어에 평가 요청한다. */
    public ResponseEntity<byte[]> strategyFeedback(String authorization, long problemId, String problem,
                                                    String decompositionStrategy) {
        var input = new StrategyInput(problem, decompositionStrategy, true);
        return exchange(connection(authorization).chatTurns().post().uri(SESSION + "/strategy-feedback", problemId)
                .contentType(MediaType.APPLICATION_JSON).body(input), authorization);
    }

    private CoreApiClient connection(String authorization) {
        if (authorization == null || !BEARER.matcher(authorization).matches()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "사용자 위임 토큰이 필요합니다.");
        }
        return core.orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "코어 연결 설정을 확인하세요."));
    }

    private static ResponseEntity<byte[]> exchange(RestClient.RequestHeadersSpec<?> request, String authorization) {
        try {
            return request.header(DELEGATION_HEADER, authorization).accept(MediaType.APPLICATION_JSON)
                    .exchange((outbound, response) -> {
                        var status = response.getStatusCode();
                        if (status.is3xxRedirection()) {
                            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코어 채팅 응답이 올바르지 않습니다.");
                        }
                        var result = ResponseEntity.status(status).cacheControl(CacheControl.noStore());
                        var contentType = response.getHeaders().getContentType();
                        if (contentType == null) {
                            return result.build();
                        }
                        if (!MediaType.APPLICATION_JSON.isCompatibleWith(contentType)
                                && !MediaType.APPLICATION_PROBLEM_JSON.isCompatibleWith(contentType)) {
                            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코어 채팅 응답이 올바르지 않습니다.");
                        }
                        return result.contentType(contentType).body(response.bodyTo(byte[].class));
                    });
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "코어 채팅 서비스를 사용할 수 없습니다.");
        }
    }

    private record Turn(String content, Boolean allowExternalProcessing, String decompositionStrategy, String sourceCode) {
        @Override public String toString() { return "Turn[redacted]"; }
    }

    private record StrategyInput(String problem, String decompositionStrategy, boolean allowExternalProcessing) {
        @Override public String toString() { return "StrategyInput[redacted]"; }
    }
}
