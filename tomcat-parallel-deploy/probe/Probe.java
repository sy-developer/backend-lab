import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/**
 * 앞 요청의 응답을 기다리지 않고 50ms마다 요청을 보낸다. 3초 안에 200을 받지 못하면 실패로 센다.
 * 끊긴 시간은 실패가 이어진 구간(첫 실패를 보낸 때 ~ 다음 성공을 보낸 때)의 합이다.
 */
public class Probe {

    static final int INTERVAL_MS = 50;

    record Result(long sentAt, String outcome, long tookMs) {
        boolean ok() {
            return outcome.startsWith("OK");
        }
    }

    public static void main(String[] args) throws Exception {
        int total = Integer.parseInt(args[0]) * 1000 / INTERVAL_MS;
        HttpClient http = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder(URI.create(System.getenv("TARGET")))
                .timeout(Duration.ofSeconds(3)).build();

        long start = System.nanoTime();
        List<CompletableFuture<Result>> sent = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            Thread.sleep(Math.max(0, (long) i * INTERVAL_MS - elapsedMs(start)));
            long sentAt = elapsedMs(start);
            sent.add(http.sendAsync(request, BodyHandlers.ofString())
                    .thenApply(r -> r.statusCode() == 200 ? "OK " + r.body().trim() : "HTTP " + r.statusCode())
                    .exceptionally(e -> e.getCause().getClass().getSimpleName())
                    .thenApply(outcome -> new Result(sentAt, outcome, elapsedMs(start) - sentAt)));
        }
        report(sent.stream().map(CompletableFuture::join).toList());
    }

    static void report(List<Result> results) {
        TreeMap<String, Integer> outcomes = new TreeMap<>();
        long failed = 0, downMs = 0, downSince = -1, slowest = 0;
        for (Result result : results) {
            outcomes.merge(result.outcome(), 1, Integer::sum);
            if (result.ok()) {
                slowest = Math.max(slowest, result.tookMs());
                if (downSince >= 0) {
                    downMs += result.sentAt() - downSince;
                    downSince = -1;
                }
            } else {
                failed++;
                if (downSince < 0) {
                    downSince = result.sentAt();
                }
            }
        }
        if (downSince >= 0) {   // 끝까지 회복하지 못한 경우
            downMs += results.getLast().sentAt() - downSince;
        }
        outcomes.forEach((outcome, count) -> System.out.printf("  %-28s %d%n", outcome, count));
        System.out.printf("RESULT total=%d failed=%d downMs=%d slowestOkMs=%d%n",
                results.size(), failed, downMs, slowest);
    }

    static long elapsedMs(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
