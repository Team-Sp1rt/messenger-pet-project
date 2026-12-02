package messenger.backend.clients;

import messenger.backend.config.SafeBrowsingProperties;
import messenger.backend.dtos.linksafety.LinkCheckResult;
import messenger.backend.dtos.linksafety.LinkCheckStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleSafeBrowsingClientTest {
    @Mock
    private HttpClient httpClient;

    @Mock
    private HttpResponse<byte[]> httpResponse;

    private GoogleSafeBrowsingClient client;

    @BeforeEach
    void setUp() {
        SafeBrowsingProperties properties = new SafeBrowsingProperties();
        properties.setApiKey("test-api-key");
        properties.setRequestTimeout(Duration.ofSeconds(5));

        client = new GoogleSafeBrowsingClient(httpClient, properties);
    }

    @Test
    void check_threatFound_returnsThreatTypesAndCacheDuration() throws Exception {
        byte[] responseBody = HexFormat.of().parseHex(
                "0a310a2b746573747361666562726f7773696e672e61707073706f742e636f6d"
                        + "2f732f6d616c776172652e68746d6c12020104120308ac02"
        );

        mockSuccessfulResponse(responseBody);

        LinkCheckResult result = client.check("https://testsafebrowsing.appspot.com/s/malware.html");

        Set<String> expectedThreatTypes = Set.of("MALWARE", "POTENTIALLY_HARMFUL_APPLICATION");
        LinkCheckResult expected = new LinkCheckResult(LinkCheckStatus.THREAT_FOUND, expectedThreatTypes, Duration.ofSeconds(300));

        assertEquals(expected, result);
    }

    @Test
    void check_noThreatsFound_returnsEmptyThreatTypesAndCacheDuration() throws Exception {
        byte[] responseBody = HexFormat.of().parseHex("120308ac02");

        mockSuccessfulResponse(responseBody);

        LinkCheckResult result = client.check("https://example.com");

        LinkCheckResult expected = new LinkCheckResult(LinkCheckStatus.NO_THREATS_FOUND, Set.of(), Duration.ofSeconds(300));

        assertEquals(expected, result);
    }

    @Test
    void check_timeout_returnsUnavailable() throws Exception {
        when(httpClient.<byte[]>send(any(), any())).thenThrow(new HttpTimeoutException("Request timed out"));

        LinkCheckResult result = client.check("https://example.com");

        LinkCheckResult expected = new LinkCheckResult(LinkCheckStatus.UNAVAILABLE, Set.of(), Duration.ZERO);

        assertEquals(expected, result);
    }

    private void mockSuccessfulResponse(byte[] responseBody) throws Exception {
        when(httpClient.<byte[]>send(any(), any())).thenReturn(httpResponse);
        when(httpResponse.statusCode()).thenReturn(200);
        when(httpResponse.body()).thenReturn(responseBody);
    }
}