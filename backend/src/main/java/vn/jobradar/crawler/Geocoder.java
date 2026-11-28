package vn.jobradar.crawler;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.jobradar.job.Job;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Service
public class Geocoder {
    private record Coordinates(Double lat, Double lng) {}

    private final JdbcClient db;
    private final ObjectMapper json;
    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private long nextRequest = System.nanoTime();

    public Geocoder(JdbcClient db, ObjectMapper json, @Value("${jobradar.geocoder.base-url}") String baseUrl) {
        this.db = db;
        this.json = json;
        this.baseUrl = baseUrl;
    }

    public void geocode(Job job) throws IOException, InterruptedException {
        Coordinates coords = lookup(job.getAddress());
        if (coords.lat() == null) {
            String fallback = JobPostingParser.joinAddress(job.getDistrict(), job.getRegion());
            if (fallback != null && !fallback.equals(job.getAddress())) coords = lookup(fallback);
        }
        job.setLat(coords.lat());
        job.setLng(coords.lng());
    }

    private synchronized Coordinates lookup(String query) throws IOException, InterruptedException {
        if (query == null || query.isBlank()) return new Coordinates(null, null);
        var cached = db.sql("select lat, lng from geocode_cache where query = ?").param(query)
                .query((rs, row) -> new Coordinates(rs.getObject(1, Double.class), rs.getObject(2, Double.class)))
                .optional();
        if (cached.isPresent()) return cached.get();

        URI uri = URI.create(baseUrl + "/search?format=json&limit=1&countrycodes=vn&q="
                + URLEncoder.encode(query, StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(uri).header("User-Agent", CrawlService.USER_AGENT)
                .timeout(Duration.ofSeconds(15)).GET().build();
        TimeUnit.NANOSECONDS.sleep(nextRequest - System.nanoTime());
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } finally {
            nextRequest = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        }
        if (response.statusCode() != 200) throw new IOException("Nominatim returned HTTP " + response.statusCode());
        var results = json.readTree(response.body());
        if (results == null || !results.isArray()) throw new IOException("Expected a Nominatim result array");
        Coordinates coords = new Coordinates(null, null);
        if (!results.isEmpty()) {
            var first = results.get(0);
            double lat = first.path("lat").asDouble(Double.NaN);
            double lng = first.path("lon").asDouble(Double.NaN);
            if (!(Math.abs(lat) <= 90 && Math.abs(lng) <= 180)) throw new IOException("Invalid Nominatim coordinates");
            coords = new Coordinates(lat, lng);
        }
        db.sql("insert into geocode_cache(query, lat, lng) values (?, ?, ?) on conflict do nothing")
                .param(query).param(coords.lat()).param(coords.lng()).update();
        return coords;
    }
}
