package messenger.backend.controllers;

import messenger.backend.clients.GoogleSafeBrowsingClient;
import messenger.backend.dtos.linksafety.LinkCheckResult;
import messenger.backend.services.LinkSafetyService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import java.time.Duration;
import java.util.Set;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class LinksControllerTest {

    private final GoogleSafeBrowsingClient safeBrowsingClient =
            mock(GoogleSafeBrowsingClient.class);

    private final HttpAssert httpAssert = new HttpAssert(
            standaloneSetup(
                    new LinksController(new LinkSafetyService(safeBrowsingClient))
            )
                    .setControllerAdvice(new GlobalExceptionHandler())
                    .build()
    );

    @Test
    void checkLink_unavailable_returns503() throws Exception {
        when(safeBrowsingClient.check("https://example.com"))
                .thenReturn(LinkCheckResult.unavailable());

        httpAssert.assertApiCall(
                "/api/links/check",
                "link-safety/request.json",
                "link-safety/unavailable/response.json",
                status().isServiceUnavailable()
        );
    }

    @Test
    void checkLink_threatFound_returns200AndThreatTypes() throws Exception {
        when(safeBrowsingClient.check("https://example.com"))
                .thenReturn(LinkCheckResult.threatFound(
                        Set.of("MALWARE", "SOCIAL_ENGINEERING"),
                        Duration.ofMinutes(5)
                ));

        httpAssert.assertApiCall(
                "/api/links/check",
                "link-safety/request.json",
                "link-safety/threat-found.json",
                status().isOk()
        );
    }

    private record HttpAssert(MockMvc mockMvc) {

        void assertApiCall(
                String path,
                String requestFile,
                String responseFile,
                ResultMatcher status
        ) throws Exception {
            String request = new ClassPathResource(requestFile).getContentAsString(UTF_8);
            String response = new ClassPathResource(responseFile).getContentAsString(UTF_8);

            mockMvc.perform(post(path).contentType(APPLICATION_JSON).content(request))
                    .andExpect(status)
                    .andExpect(content().json(response));
        }
    }
}
