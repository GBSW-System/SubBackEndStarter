package com.mirukusora26.sbe.starter;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CoreSojChatClientTest {
    private static final String BASE = "https://localhost/api/sbe";
    private static final String CHAT = BASE + "/service-account/soj/chat";
    private static final String DELEGATION = "Bearer sbe_dlg_" + "d".repeat(43);
    private final CoreApiClient core = mock(CoreApiClient.class);
    private final CoreSojChatClient client = new CoreSojChatClient(Optional.of(core));

    @Test
    void listsMessagesUsingBothCredentialsAndPreservesCoreStatusWithoutForwardingHeaders() {
        var builder = RestClient.builder().baseUrl(BASE).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer service");
        var server = MockRestServiceServer.bindTo(builder).build();
        when(core.http()).thenReturn(builder.build());
        server.expect(requestTo(CHAT + "/42/messages?afterId=9&limit=2")).andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer service"))
                .andExpect(header("X-SBE-Delegation-Token", DELEGATION))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.SET_COOKIE, "never-forward").body("{\"code\":\"CHAT_NOT_FOUND\"}"));
        var result = client.messages(DELEGATION, 42, null, 9L, 2);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(result.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(result.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(new String(result.getBody(), StandardCharsets.UTF_8)).contains("CHAT_NOT_FOUND");
        server.verify();
    }

    @Test
    void sendsStrategyForEvaluationUsingTheLongRunningTransport() {
        var builder = RestClient.builder().baseUrl(BASE);
        var server = MockRestServiceServer.bindTo(builder).build();
        when(core.chatTurns()).thenReturn(builder.build());
        server.expect(requestTo(CHAT + "/42/strategy-feedback")).andExpect(method(HttpMethod.POST))
                .andExpect(header("X-SBE-Delegation-Token", DELEGATION))
                .andExpect(content().json("""
                        {"problem":"Question","decompositionStrategy":"Split it","allowExternalProcessing":true}
                        """))
                .andRespond(withSuccess("{\"score\":80,\"feedback\":\"Check zero.\"}", MediaType.APPLICATION_JSON));
        assertThat(client.strategyFeedback(DELEGATION, 42, "Question", "Split it").getStatusCode()).isEqualTo(HttpStatus.OK);
        server.verify();
    }

    @Test
    void rejectsNonDelegationCredentialsBeforeContactingCore() {
        var error = assertThrows(ResponseStatusException.class, () -> client.open("Bearer normal-session", 1));
        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(core);
    }
}
