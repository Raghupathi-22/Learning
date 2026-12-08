import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * JEP 321 (Java 11): standard java.net.http.HttpClient (HTTP/1.1 and HTTP/2, sync and async).
 * This demo starts a tiny local server (com.sun.net.httpserver) so it runs offline.
 *
 * Compile: javac --release 11 HttpClientExample.java
 * Run:     java HttpClientExample
 */
public class HttpClientExample {

    public static void main(String[] args) throws Exception {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static HttpServer startServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hello", exchange -> {
            byte[] body = "{\"msg\":\"hello\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.createContext("/echo", exchange -> {
            String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = ("echo:" + req).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        return server;
    }

    static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    static void simpleExample() throws Exception {
        System.out.println("--- simpleExample ---");
        HttpServer server = startServer();
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl(server) + "/hello")).GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            System.out.println("status=" + response.statusCode() + " body=" + response.body());
        } finally {
            server.stop(0);
        }
    }

    static void intermediateExample() throws Exception {
        System.out.println("--- intermediateExample ---");
        HttpServer server = startServer();
        try {
            HttpClient client = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(2))
                    .build();
            HttpRequest post = HttpRequest.newBuilder(URI.create(baseUrl(server) + "/echo"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "text/plain")
                    .POST(HttpRequest.BodyPublishers.ofString("ping"))
                    .build();
            HttpResponse<String> response = client.send(post, HttpResponse.BodyHandlers.ofString());
            System.out.println("POST status=" + response.statusCode() + " body=" + response.body());
        } finally {
            server.stop(0);
        }
    }

    static void productionExample() throws Exception {
        System.out.println("--- productionExample ---");
        HttpServer server = startServer();
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl(server) + "/hello"))
                    .timeout(Duration.ofSeconds(3))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            int attempts = 0;
            HttpResponse<String> response = null;
            while (attempts < 3) {
                attempts++;
                try {
                    response = client.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() == 200) {
                        break;
                    }
                } catch (IOException e) {
                    System.out.println("attempt " + attempts + " failed: " + e.getMessage());
                }
            }
            if (response == null || response.statusCode() != 200) {
                throw new IllegalStateException("service unavailable after " + attempts + " attempts");
            }
            System.out.println("succeeded after " + attempts + " attempt(s): " + response.body());
        } finally {
            server.stop(0);
        }
    }

    static void interviewExample() throws Exception {
        System.out.println("--- interviewExample ---");
        System.out.println("Question: how is HttpClient different from HttpURLConnection?");
        System.out.println("Answer: HttpClient supports HTTP/2, WebSocket, async (CompletableFuture), and a fluent builder API.");
        HttpServer server = startServer();
        try {
            HttpClient client = HttpClient.newHttpClient();
            CompletableFuture<String> future = client
                    .sendAsync(HttpRequest.newBuilder(URI.create(baseUrl(server) + "/hello")).build(),
                            HttpResponse.BodyHandlers.ofString())
                    .thenApply(HttpResponse::body);
            System.out.println("async body=" + future.get(5, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            server.stop(0);
        }
    }

    static void performanceExample() throws Exception {
        System.out.println("--- performanceExample ---");
        HttpServer server = startServer();
        try {
            // A single HttpClient is thread-safe and should be reused (it owns the connection pool).
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl(server) + "/hello")).build();
            int n = 20;
            long start = System.nanoTime();
            for (int i = 0; i < n; i++) {
                client.send(request, HttpResponse.BodyHandlers.discarding());
            }
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            System.out.println(n + " sequential requests in ~" + elapsedMs + " ms (indicative only, loopback)");
        } finally {
            server.stop(0);
        }
    }
}
