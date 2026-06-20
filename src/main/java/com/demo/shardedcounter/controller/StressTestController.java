package com.demo.shardedcounter.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/posts/{postId}")
public class StressTestController {

    @PostMapping("/stress-test")
    public ResponseEntity<?> runStressTest(
            @PathVariable long postId,
            @RequestParam(defaultValue = "10000") int iterations,
            @RequestParam(defaultValue = "20") int holdMs) {

        try {
            long startTime = System.currentTimeMillis();

            String k6HostPath = System.getenv().getOrDefault("K6_HOST_PATH", "/app/k6");

            ProcessBuilder pb = new ProcessBuilder(
                    "docker", "run", "--rm",
                    "--network", "counter-demo-net",
                    "-v", k6HostPath + ":/scripts:ro",
                    "-e", "BASE_URL=http://app:8080",
                    "-e", "POST_ID=" + postId,
                    "-e", "HOLD_MS=" + holdMs,
                    "-e", "ITERATIONS=" + iterations,
                    "grafana/k6", "run", "--quiet",
                    "/scripts/load-test.js"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();

            List<String> lines = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                    if (line.startsWith("running") || line.contains("scenarios")) {
                        System.out.println("[k6] " + line);
                    }
                }
            }

            boolean finished = process.waitFor(3, TimeUnit.MINUTES);
            long elapsed = System.currentTimeMillis() - startTime;

            String fullOutput = String.join("\n", lines);
            Map<String, Object> result = new HashMap<>();
            result.put("postId", postId);
            result.put("iterations", iterations);
            result.put("holdMs", holdMs);
            result.put("elapsedMs", elapsed);
            result.put("finished", finished);

            parseSummary(fullOutput, result);
            result.put("rawOutput", fullOutput);

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }

    private void parseSummary(String output, Map<String, Object> result) {
        try {
            Pattern checksPattern = Pattern.compile("checks\\.+?:\\s+([0-9.]+)%");
            Matcher checksMatcher = checksPattern.matcher(output);
            if (checksMatcher.find()) {
                result.put("checksPassRate", checksMatcher.group(1));
            }

            Pattern reqsPattern = Pattern.compile("http_reqs\\.+?:\\s+(\\d+)\\s+([0-9.]+)/s");
            Matcher reqsMatcher = reqsPattern.matcher(output);
            if (reqsMatcher.find()) {
                result.put("totalRequests", reqsMatcher.group(1));
                result.put("requestsPerSec", reqsMatcher.group(2));
            }

            Pattern failedPattern = Pattern.compile("http_req_failed\\.+?:\\s+([0-9.]+)%");
            Matcher failedMatcher = failedPattern.matcher(output);
            if (failedMatcher.find()) {
                result.put("failRate", failedMatcher.group(1));
            }

            Pattern durationPattern = Pattern.compile("http_req_duration\\.+?:\\s+avg=([0-9.]+\\w*)\\s+.*p\\(95\\)=([0-9.]+\\w*)");
            Matcher durMatcher = durationPattern.matcher(output);
            if (durMatcher.find()) {
                result.put("avgDuration", durMatcher.group(1));
                result.put("p95Duration", durMatcher.group(2));
            }

            Pattern iterationsPattern = Pattern.compile("iterations\\.+?:\\s+(\\d+)\\s+([0-9.]+)/s");
            Matcher iterMatcher = iterationsPattern.matcher(output);
            if (iterMatcher.find()) {
                result.put("completedIterations", iterMatcher.group(1));
                result.put("iterationsPerSec", iterMatcher.group(2));
            }
        } catch (Exception e) {
            result.put("parseError", e.getMessage());
        }
    }
}
