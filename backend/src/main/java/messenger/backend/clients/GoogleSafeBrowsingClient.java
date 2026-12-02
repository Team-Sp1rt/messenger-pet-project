package messenger.backend.clients;

import messenger.backend.config.SafeBrowsingProperties;
import messenger.backend.dtos.linksafety.LinkCheckResult;
import messenger.backend.generated.safebrowsing.SearchUrlsResponse;
import messenger.backend.generated.safebrowsing.ThreatType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

@Component
public class GoogleSafeBrowsingClient{
    private static final Logger log = LoggerFactory.getLogger(GoogleSafeBrowsingClient.class);
    private static final String API_URL = "https://safebrowsing.googleapis.com/v5/urls:search";

    private final HttpClient httpClient;
    private final SafeBrowsingProperties properties;

    @Autowired
    public GoogleSafeBrowsingClient(SafeBrowsingProperties properties) {
        this(HttpClient.newBuilder().connectTimeout(properties.getConnectTimeout()).build(), properties);
    }

    GoogleSafeBrowsingClient(HttpClient httpClient, SafeBrowsingProperties properties) {
        this.httpClient = httpClient;
        this.properties = properties;
    }

    public LinkCheckResult check(String url) {
        if (url == null || url.isBlank()) {
            return LinkCheckResult.unavailable();
        }

        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            return LinkCheckResult.unavailable();
        }

        try {
            URI checkedUri = URI.create(url);
            String scheme = checkedUri.getScheme();

            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                return LinkCheckResult.unavailable();
            }

            if (checkedUri.getHost() == null) {
                return LinkCheckResult.unavailable();
            }

            String encodedUrl = URLEncoder.encode(url, StandardCharsets.UTF_8);
            URI requestUri = URI.create(API_URL + "?urls=" + encodedUrl);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(requestUri)
                    .header("X-Goog-Api-Key", properties.getApiKey())
                    .header("Accept", "application/x-protobuf")
                    .timeout(properties.getRequestTimeout())
                    .GET()
                    .build();

            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());

            if (response.statusCode() != 200) {
                log.warn("Safe Browsing returned HTTP {}", response.statusCode());
                return LinkCheckResult.unavailable();
            }

            return parseResponse(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return LinkCheckResult.unavailable();
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Safe Browsing check failed: {}", e.getClass().getSimpleName());
            return LinkCheckResult.unavailable();
        }
    }

    private LinkCheckResult parseResponse(byte[] body) throws IOException {
        SearchUrlsResponse response = SearchUrlsResponse.parseFrom(body);

        if (!response.hasCacheDuration()) {
            return LinkCheckResult.unavailable();
        }

        var googleDuration = response.getCacheDuration();
        long seconds = googleDuration.getSeconds();
        int nanos = googleDuration.getNanos();

        if (seconds < 0 || seconds > 315_576_000_000L || nanos < 0 || nanos > 999_999_999) {
            return LinkCheckResult.unavailable();
        }

        Duration cacheDuration = Duration.ofSeconds(seconds, nanos);
        Set<String> threatTypes = new HashSet<>();

        for (var threat : response.getThreatsList()) {
            if (threat.getThreatTypesCount() == 0) {
                return LinkCheckResult.unavailable();
            }

            for (int value : threat.getThreatTypesValueList()) {
                ThreatType type = ThreatType.forNumber(value);

                if (type == ThreatType.THREAT_TYPE_UNSPECIFIED) {
                    return LinkCheckResult.unavailable();
                }

                threatTypes.add(type == null ? "UNKNOWN_" + value : type.name());
            }
        }

        if (threatTypes.isEmpty()) {
            return LinkCheckResult.noThreatsFound(cacheDuration);
        }

        return LinkCheckResult.threatFound(threatTypes, cacheDuration);
    }
}