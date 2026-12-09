package kata5;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

public class Main {
    static void main() throws InterruptedException, IOException {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build()) {
            while (true) {
                int terms = ThreadLocalRandom.current().nextInt(1, 48);
                var response = client.send(FibonacciClient.request(terms), HttpResponse.BodyHandlers.ofString());
                FibonacciClient.showResponse(response);
                Thread.sleep(100);
            }
        }
    }
}
