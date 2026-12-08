// Java 26 - JEP 517: HTTP/3 for the HTTP Client API (Final in JDK 26)
// Compile: javac --release 26 Jep517_Http3Client.java
// Run:     java Jep517_Http3Client
//
// Requires network access. HTTP/3 needs UDP 443 open; the client falls back if unavailable.
// NOTE: Not compiled or executed against JDK 26 in this repo.

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class Jep517_Http3Client {

    static final URI QUIC_TEST = URI.create("https://cloudflare-quic.com/");

    static HttpClient http3Client() {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_3)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    static HttpClient http2Client() {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    static HttpResponse<String> get(HttpClient client, URI uri) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    static void simpleExample() throws Exception {
        System.out.println("== simpleExample ==");
        HttpResponse<String> r = get(http3Client(), QUIC_TEST);
        System.out.println("status=" + r.statusCode() + " version=" + r.version());
    }

    static void intermediateExample() throws Exception {
        System.out.println("== intermediateExample ==");
        // Compare what each client negotiated.
        System.out.println("HTTP/3 client -> " + get(http3Client(), QUIC_TEST).version());
        System.out.println("HTTP/2 client -> " + get(http2Client(), QUIC_TEST).version());
    }

    static void productionExample() {
        System.out.println("== productionExample ==");
        // Enable HTTP/3 per client for mobile-facing endpoints; log response.version() to confirm.
        System.out.println("Enable per endpoint, verify UDP 443 in firewalls, keep HTTP/2 as default.");
    }

    static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Q: How do you opt in? A: HttpClient.Builder.version(HttpClient.Version.HTTP_3).
        System.out.println("HTTP/3 runs over QUIC (UDP), avoiding TCP head-of-line blocking.");
    }

    static void performanceExample() throws Exception {
        System.out.println("== performanceExample ==");
        // Indicative: time a few sequential requests. Results depend on the network path.
        HttpClient h3 = http3Client();
        long t0 = System.nanoTime();
        for (int i = 0; i < 3; i++) get(h3, QUIC_TEST);
        System.out.println("3 requests over HTTP/3 client ms=" + (System.nanoTime() - t0) / 1_000_000);
    }

    public static void main(String[] args) throws Exception {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }
}
