package edu.usm.ppdk.test;

import java.net.URI;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiTest {
    @LocalServerPort
    private int port;

    @Autowired
    @Qualifier("applicationTaskExecutor")
    private AsyncTaskExecutor taskExecutor;

    @Test
    void commonTaskExecutorRunsTasks() throws Exception {
        String threadName = taskExecutor.submit(() -> Thread.currentThread().getName())
                .get(5, TimeUnit.SECONDS);
        assertThat(threadName).startsWith("ppdk-learning-task-");
    }

    @Test
    void emptySkeletonStartsWithoutExternalServices() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + "/actuator/health")).GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"status\":\"UP\"");
        }
    }

    @Test
    void publicContentUsesContractMediaTypesImmutableCachingAndKeepsApiNoStore() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            for (var media : java.util.Map.of(
                    "/content/object-recognition/v1/cup.wav", "audio/wav",
                    "/content/object-recognition/v1/cup-c1.svg", "image/svg+xml",
                    "/content/daily-sequences/v1/wash-hands-c1.svg", "image/svg+xml",
                    "/content/daily-sequences/v1/wash-hands-c3.svg", "image/svg+xml").entrySet()) {
                var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + media.getKey())).GET().build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(response.headers().firstValue("Content-Type")).contains(media.getValue());
                assertThat(response.headers().firstValue("Cache-Control")).contains("public, max-age=31536000, immutable");
                assertThat(response.headers().firstValue("Pragma")).isEmpty();
                assertThat(response.headers().firstValue("Expires")).isEmpty();
                assertThat(response.body()).isNotEmpty();
            }
            var missing = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                    + "/content/object-recognition/v1/missing-asset.svg")).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(missing.statusCode()).isEqualTo(404);
            assertThat(missing.headers().firstValue("Cache-Control").orElse("")).doesNotContain("immutable");
            var api = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port
                    + "/api/v1/auth/session")).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(api.headers().firstValue("Cache-Control")).contains("no-store");
        }
    }
}
