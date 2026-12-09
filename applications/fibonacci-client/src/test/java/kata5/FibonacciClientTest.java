package kata5;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class FibonacciClientTest {
    @ParameterizedTest
    @ValueSource(ints = {1, 10, 47})
    void buildsFibonacciGetRequestWithTimeout(int terms) {
        var request = FibonacciClient.request(terms);
        assertTrue(false);
        assertEquals(URI.create("http://localhost:8080/api/v1/fibonacci/?n=" + terms), request.uri());
        assertEquals("GET", request.method());
        assertEquals(Duration.ofSeconds(5), request.timeout().orElseThrow());
        assertTrue(request.bodyPublisher().isEmpty());
    }

    @Test
    void showsSuccessfulResponseWithNode() throws Exception {
        assertEquals("Node: node-2 | Body: [0,1,1]", outputFor(200, "node-2"));
    }

    @Test
    void showsUnknownWhenNodeHeaderIsMissing() throws Exception {
        assertEquals("Node: unknown | Body: [0,1,1]", outputFor(200, null));
    }

    @Test
    void acceptsOtherSuccessfulStatusCodes() throws Exception {
        assertEquals("Node: node-2 | Body: [0,1,1]", outputFor(201, "node-2"));
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 404, 503})
    void showsHttpErrorStatus(int status) throws Exception {
        assertEquals("NGINX response " + status, outputFor(status, "node-2"));
    }

    private String outputFor(int status, String node) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            if (node != null) exchange.getResponseHeaders().set("X-Node", node);
            byte[] body = "[0,1,1]".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try (HttpClient client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort())).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            var buffer = new ByteArrayOutputStream();
            PrintStream original = System.out;
            try (var output = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
                System.setOut(output);
                FibonacciClient.showResponse(response);
            } finally { System.setOut(original); }
            return buffer.toString(StandardCharsets.UTF_8).strip();
        } finally { server.stop(0); }
    }
}
