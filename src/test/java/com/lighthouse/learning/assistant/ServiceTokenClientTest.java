package com.lighthouse.learning.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lighthouse.learning.platform.security.SecurityProperties;
import com.lighthouse.learning.support.StubServices;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class ServiceTokenClientTest {

    private static final StubServices STUBS = StubServices.INSTANCE;

    private final MutableClock clock = new MutableClock();
    private ServiceTokenClient client;

    @BeforeEach
    void setUp() {
        STUBS.reset();
        client = new ServiceTokenClient(RestClient.create(),
                new IntegrationsProperties(STUBS.baseUrl(), "lighthouse-learning", "test-client-secret", ""),
                new SecurityProperties(STUBS.issuer(), "http://unused.invalid/certs", "lighthouse-api"), clock);
    }

    @Test
    void reusesTheTokenUntilThirtySecondsBeforeExpiry() {
        assertThat(client.bearer()).isEqualTo("service-token");
        clock.advance(Duration.ofSeconds(269));
        assertThat(client.bearer()).isEqualTo("service-token");

        assertThat(STUBS.received(StubServices.TOKEN_PATH)).hasSize(1);
    }

    @Test
    void requestsANewTokenOnceTheRenewalMarginIsReached() {
        client.bearer();
        clock.advance(Duration.ofSeconds(270));
        client.bearer();

        assertThat(STUBS.received(StubServices.TOKEN_PATH)).hasSize(2);
    }

    @Test
    void sendsTheClientCredentialsGrant() {
        client.bearer();

        assertThat(STUBS.received(StubServices.TOKEN_PATH).get(0).body())
                .isEqualTo("grant_type=client_credentials&client_id=lighthouse-learning&client_secret=test-client-secret");
    }

    @Test
    void usesTheConfiguredTokenUriInsteadOfTheIssuer() {
        String internalPath = "/internal/token";
        STUBS.reply(internalPath, 200, "{\"access_token\":\"internal-token\",\"expires_in\":300}", Map.of());
        ServiceTokenClient internalClient = new ServiceTokenClient(RestClient.create(),
                new IntegrationsProperties(STUBS.baseUrl(), "lighthouse-learning", "test-client-secret", STUBS.baseUrl() + internalPath),
                new SecurityProperties("https://unreachable.invalid/realms/test", "http://unused.invalid/certs", "lighthouse-api"), clock);

        assertThat(internalClient.bearer()).isEqualTo("internal-token");
        assertThat(STUBS.received(internalPath)).hasSize(1);
    }

    @Test
    void derivesTheTokenEndpointFromTheIssuerWhenNoTokenUriIsConfigured() {
        client.bearer();

        assertThat(STUBS.received(StubServices.TOKEN_PATH)).hasSize(1);
    }

    @Test
    void failsWhenTheTokenEndpointIsUnavailable() {
        STUBS.reply(StubServices.TOKEN_PATH, 500, "{}", Map.of());

        assertThatThrownBy(client::bearer).isInstanceOf(RestClientException.class);
    }

    private static final class MutableClock extends Clock {

        private Instant now = Instant.parse("2026-12-11T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
