package com.medilink.eventvolunteer.recommendation;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.*;

class GroqRecommendationClientTest {
    private final ObjectMapper json=new ObjectMapper();
    private HttpServer server;
    private final AtomicReference<String> sent=new AtomicReference<>(), authorization=new AtomicReference<>();
    private GroqRecommendationClient client(int status,String body) throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/chat/completions",exchange->{
            try(exchange){
                sent.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type","application/json");
                exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            }
        });server.start();
        return new GroqRecommendationClient(true,"synthetic-key","openai/gpt-oss-20b",
                "http://127.0.0.1:"+server.getAddress().getPort(),json);
    }
    @AfterEach void stop(){if(server!=null)server.stop(0);}
    @Test void requestsStrictSchemaAndParsesLocalResponse() throws Exception {
        String response=json.writeValueAsString(Map.of("choices",java.util.List.of(Map.of("finish_reason","stop","message",
                Map.of("content","{\"recommendations\":[]}")))));
        var client=client(200,response);
        assertThat(client.recommend(Map.of("missions",java.util.List.of())).path("recommendations").isArray()).isTrue();
        assertThat(authorization.get()).isEqualTo("Bearer synthetic-key");
        var payload=json.readTree(sent.get());
        assertThat(payload.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
        assertThat(payload.path("max_completion_tokens").asInt()).isEqualTo(1800);
        assertThat(sent.get()).doesNotContain("synthetic-key");
    }
    @Test void invalidKeyIsSanitized() throws Exception { assertStatus(client(401,"{\"error\":\"sensitive response\"}"),503); }
    @Test void providerRateLimit() throws Exception { assertStatus(client(429,"{}"),429); }
    @Test void providerFailure() throws Exception { assertStatus(client(503,"{}"),502); }
    @Test void invalidResponse() throws Exception { assertStatus(client(200,"{\"choices\":[]}"),502); }
    @Test void disabledOrMissingKeyDoesNotConnect() {
        assertStatus(new GroqRecommendationClient(false,"dummy","openai/gpt-oss-20b","http://127.0.0.1:1",json),503);
        assertStatus(new GroqRecommendationClient(true,"","openai/gpt-oss-20b","http://127.0.0.1:1",json),503);
    }
    private void assertStatus(GroqRecommendationClient client,int status) {
        assertThatThrownBy(()->client.recommend(Map.of())).isInstanceOfSatisfying(ResponseStatusException.class,
                e->{assertThat(e.getStatusCode().value()).isEqualTo(status);assertThat(e.getMessage()).doesNotContain("sensitive response","synthetic-key");});
    }
}
