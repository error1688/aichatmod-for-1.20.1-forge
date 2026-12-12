package io.github.error1688.dsassistant;

import com.sun.net.httpserver.HttpServer;
import io.github.error1688.dsassistant.ai.*;
import io.github.error1688.dsassistant.config.*;
import io.github.error1688.dsassistant.usage.UsageTracker;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.net.*;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class HttpTest {
    @TempDir Path dir;
    private HttpServer server;
    private ClientConfig c;
    private UsageTracker usage;
    private AiChatService service;
    private final AtomicInteger calls = new AtomicInteger();
    private volatile String body;
    private volatile int firstStatus;

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int status = calls.incrementAndGet() == 1 ? firstStatus : 200;
            byte[] bytes = "{\"choices\":[{\"message\":{\"content\":\"收到\"}}],\"usage\":{\"total_tokens\":9}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Retry-After", "0");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/v1/models", exchange -> {
            byte[] bytes = "{\"data\":[{\"id\":\"model-test\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        c = new ClientConfig();
        c.service(c.global).apiUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
        usage = new UsageTracker(dir);
        service = new AiChatService(usage);
    }
    @AfterEach void stop() { server.stop(0); }

    private AiResult send(boolean automatic) {
        var endpoint = AiChatService.Endpoint.of(c, c.global);
        return service.complete(new AiChatService.Request(endpoint, "test", List.of(ChatMessage.user("测试")), automatic));
    }

    @Test void unauthorizedIsNotRetried() {
        firstStatus = 401;
        assertTrue(send(false).error().contains("401"));
        assertEquals(1, calls.get());
        assertEquals(1, usage.today().failures);
    }
    @Test void rateLimitRetriesAndCountsOncePerAttempt() throws Exception {
        firstStatus = 429;
        assertEquals("收到", send(true).content());
        assertEquals(2, calls.get());
        assertTrue(body.contains("测试"));
        assertFalse(body.contains("thinking"));
        var restored = new UsageTracker(dir).today();
        assertEquals(9, restored.tokens);
        assertEquals(1, restored.retries);
        assertEquals(2, restored.requests);
        assertEquals(List.of("model-test"), service.models(AiChatService.Endpoint.of(c, c.global)));
    }
    @Test void dailyLimitAppliesToRetriesOnlyForAutomaticRequests() {
        firstStatus = 429;
        c.dailyLimit = 1;
        assertFalse(send(true).isSuccess());
        assertEquals(1, calls.get());
        assertFalse(send(true).isSuccess());
        assertEquals("收到", send(false).content());
        assertEquals(2, calls.get());
    }
}
