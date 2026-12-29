package com.medilink.gateway;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Faux forum-service (serveur HTTP réel) vers lequel la Gateway route pendant les tests. */
final class FakeForumService {

    record Call(String method, String path, String authorization) {}

    final List<Call> calls = new CopyOnWriteArrayList<>();
    private final HttpServer server;

    FakeForumService() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/forum/", exchange -> {
            try (exchange) {
                calls.add(new Call(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                        exchange.getRequestHeaders().getFirst("Authorization")));
                int status = "POST".equals(exchange.getRequestMethod()) ? 201 : 200;
                byte[] body = ("{\"forum\":\"ok\",\"path\":\"" + exchange.getRequestURI().getPath() + "\"}")
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void stop() {
        server.stop(0);
    }
}
