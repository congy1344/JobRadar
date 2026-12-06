package vn.jobradar.crawler;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@RestController
@RequestMapping("/api/internal")
class CrawlController {

    private final CrawlService crawler;
    private final String secret;

    CrawlController(CrawlService crawler, @Value("${jobradar.crawl.trigger-secret:}") String secret) {
        this.crawler = crawler;
        this.secret = secret;
    }

    @PostMapping("/crawl")
    ResponseEntity<Map<String, String>> crawl(@RequestHeader(value = "X-Crawl-Secret", required = false) String provided,
                                              @RequestParam(defaultValue = "false") boolean refresh) {
        if (secret.isBlank()) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Crawl trigger is not configured");
        }
        if (provided == null || !MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(UNAUTHORIZED);
        }
        boolean started = crawler.triggerAsync(refresh);
        return ResponseEntity.accepted().body(Map.of("status", started ? "started" : "already_running"));
    }
}
