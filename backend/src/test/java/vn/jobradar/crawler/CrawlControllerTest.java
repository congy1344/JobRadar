package vn.jobradar.crawler;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CrawlControllerTest {

    @Test
    void returns503WhenSecretIsNotConfigured() {
        var crawler = mock(CrawlService.class);
        var controller = new CrawlController(crawler, "");

        assertThatThrownBy(() -> controller.crawl("anything", false))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void returns401WhenSecretIsMissingOrInvalid() {
        var crawler = mock(CrawlService.class);
        var controller = new CrawlController(crawler, "top-secret");

        for (String bad : new String[]{null, "", "wrong"}) {
            assertThatThrownBy(() -> controller.crawl(bad, false))
                    .isInstanceOf(ResponseStatusException.class)
                    .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                            .isEqualTo(HttpStatus.UNAUTHORIZED));
        }
    }

    @Test
    void returns202StartedAndAlreadyRunningWhenSecretMatches() {
        var crawler = mock(CrawlService.class);
        when(crawler.triggerAsync(false)).thenReturn(true, false);
        when(crawler.triggerAsync(true)).thenReturn(true);
        var controller = new CrawlController(crawler, "top-secret");

        var first = controller.crawl("top-secret", false);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(first.getBody()).containsEntry("status", "started");

        var second = controller.crawl("top-secret", false);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(second.getBody()).containsEntry("status", "already_running");

        var refreshed = controller.crawl("top-secret", true);
        assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(refreshed.getBody()).containsEntry("status", "started");
    }
}
