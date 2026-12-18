package kata5;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WebserviceTest {
    @ParameterizedTest
    @CsvSource({"0,[]", "1,[0]", "2,'[0,1]'", "10,'[0,1,1,2,3,5,8,13,21,34]'"})
    void returnsFibonacciTermsAndNodeIdentity(int terms, String expected) throws Exception {
        withService((client, base) -> {
            var response = get(client, base + "/?n=" + terms);
            assertEquals(200, response.statusCode());
            assertEquals(expected, response.body());
            assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
            assertEquals("node-test", response.headers().firstValue("X-Node").orElseThrow());
        });
    }

    @Test
    void returnsLargestSupportedSequenceWithoutOverflow() throws Exception {
        withService((client, base) -> {
            var response = get(client, base + "/?n=47");
            assertEquals(200, response.statusCode());
            var terms = JsonParser.parseString(response.body()).getAsJsonArray();
            assertEquals(47, terms.size());
            assertEquals(0, terms.get(0).getAsInt());
            assertEquals(1, terms.get(1).getAsInt());
            for (int i = 2; i < terms.size(); i++) {
                assertEquals(terms.get(i - 2).getAsInt() + terms.get(i - 1).getAsInt(),
                        terms.get(i).getAsInt());
            }
            assertEquals(1836311903, terms.get(46).getAsInt());
        });
    }

    @Test
    void exposesHealthEndpoint() throws Exception {
        withService((client, base) -> {
            var response = get(client, base + "/health");
            assertEquals(200, response.statusCode());
            assertEquals("OK", response.body());
        });
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"localhost", "127.0.0.1", "0.0.0.0"})
    void registersWithConsulAndStopsListeningWhenRegistrationIsRejected(String host) throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        HttpServer consul = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        consul.createContext("/v1/agent/service/register", exchange -> {
            method.set(exchange.getRequestMethod());
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            byte[] error = "unavailable".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, error.length);
            try (var output = exchange.getResponseBody()) { output.write(error); }
        });
        consul.start();
        try {
            int port;
            try (ServerSocket socket = new ServerSocket(0)) { port = socket.getLocalPort(); }
            Webservice service = new Webservice("node-test", host, port,
                    "http://127.0.0.1:" + consul.getAddress().getPort());
            IOException error = assertThrows(IOException.class, service::start);
            assertTrue(error.getMessage().contains("503"));
            assertTrue(error.getMessage().contains("unavailable"));
            assertEquals("PUT", method.get());
            assertEquals("application/json", contentType.get());
            var registration = JsonParser.parseString(body.get()).getAsJsonObject();
            assertEquals("node-test", registration.get("ID").getAsString());
            assertEquals("fibonacci_service_v1", registration.get("Name").getAsString());
            assertEquals("host.docker.internal", registration.get("Address").getAsString());
            assertEquals(port, registration.get("Port").getAsInt());
            var check = registration.getAsJsonObject("Check");
            assertEquals("http://host.docker.internal:" + port + "/health", check.get("HTTP").getAsString());
            assertEquals("5s", check.get("Interval").getAsString());
            assertEquals("2s", check.get("Timeout").getAsString());
            assertEquals("10m", check.get("DeregisterCriticalServiceAfter").getAsString());
            try (ServerSocket released = new ServerSocket()) {
                released.bind(new InetSocketAddress("127.0.0.1", port));
                assertEquals(port, released.getLocalPort());
            }
        } finally { consul.stop(0); }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"", "?n=", "?n=abc", "?n=-1", "?n=48", "?n=2147483648"})
    void rejectsInvalidInputs(String query) throws Exception {
        withService((client, base) -> {
            var response = get(client, base + "/" + query);
            assertEquals(400, response.statusCode());
            assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
            assertEquals("n must be an integer between 0 and 47",
                    JsonParser.parseString(response.body()).getAsJsonObject().get("error").getAsString());
        });
    }

    private void withService(ServiceAssertion assertion) throws Exception {
        Webservice service = new Webservice("node-test", "127.0.0.1", 0, "http://unused");
        Javalin app = Javalin.create(service::init).start("127.0.0.1", 0);
        try (HttpClient client = HttpClient.newHttpClient()) {
            assertion.check(client, "http://127.0.0.1:" + app.port());
        } finally { app.stop(); }
    }

    private HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @FunctionalInterface
    private interface ServiceAssertion {
        void check(HttpClient client, String base) throws Exception;
    }
}
