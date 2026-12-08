import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

/**
 * A tiny HTTP server using com.sun.net.httpserver with a virtual-thread-per-task executor.
 * Each request simulates a blocking downstream call of 200 ms.
 * Usage: java HttpServerVirtualThreads [port] [seconds-to-run]
 * Try:   curl http://localhost:8080/hello
 * Requires JDK 21+.
 */
public class HttpServerVirtualThreads {

    public static void main(String[] args) throws IOException, InterruptedException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        long seconds = args.length > 1 ? Long.parseLong(args[1]) : 60;

        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", port), 0);
        server.createContext("/hello", exchange -> {
            try {
                Thread.sleep(200);                       // simulated blocking I/O
                byte[] body = ("hello from " + Thread.currentThread() + "\n").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(body);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        System.out.println("listening on http://localhost:" + port + "/hello for " + seconds + "s");

        Thread.sleep(seconds * 1000);
        server.stop(0);
        System.out.println("stopped");
    }
}
