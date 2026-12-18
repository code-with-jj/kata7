package kata5;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class FibonacciClient {
    private static final String ADDRESS = "http://localhost:8080";

    static void showResponse(HttpResponse<String> response) {
        if (response.statusCode() / 100 != 2) System.out.println("NGINX response " + response.statusCode());
        else {
            String node = response.headers().firstValue("X-Node").orElse("unknown");
            System.out.println("Node: " + node + " | Body: " + response.body());
        }
    }

    static HttpRequest request(int terms) {
        return HttpRequest.newBuilder(URI.create(ADDRESS).resolve("/api/v1/fibonacci/?n=" + terms))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
    }
}
