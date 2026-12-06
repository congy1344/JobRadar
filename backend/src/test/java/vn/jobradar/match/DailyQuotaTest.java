package vn.jobradar.match;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DailyQuotaTest {

    @Test
    void enforcesPerUserLimit() {
        var quota = new MatchController.DailyQuota(2);
        quota.consume(1L);
        quota.consume(1L);
        assertThatThrownBy(() -> quota.consume(1L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
                        .isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        // Another user still has their own quota.
        quota.consume(2L);
    }

    @Test
    void nonPositiveLimitDisablesCap() {
        var quota = new MatchController.DailyQuota(0);
        for (int i = 0; i < 5; i++) quota.consume(1L);
    }
}
