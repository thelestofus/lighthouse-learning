package com.lighthouse.learning.voice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lighthouse.learning.assistant.IntegrationsProperties;
import com.lighthouse.learning.assistant.ServiceTokenClient;
import com.lighthouse.learning.platform.security.SecurityProperties;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.support.StubServices;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.RestClient;

class VoiceServiceTest {

    private static final StubServices STUBS = StubServices.INSTANCE;
    private static final String CLOSED_PORT_URL = "http://127.0.0.1:1";

    private VoiceService service;

    @BeforeEach
    void setUp() {
        STUBS.reset();
        ServiceTokenClient tokens = new ServiceTokenClient(RestClient.create(),
                new IntegrationsProperties(CLOSED_PORT_URL, "lighthouse-learning", "test-client-secret", ""),
                new SecurityProperties(STUBS.issuer(), "http://unused.invalid/certs", "lighthouse-api"), Clock.systemUTC());
        service = new VoiceService(RestClient.create(CLOSED_PORT_URL), tokens);
    }

    @Test
    void answersA503ProblemWhenIntegrationsCannotBeReached() {
        MockMultipartFile audio = new MockMultipartFile("audio", "clip.webm", "audio/webm", new byte[] {1, 2, 3});

        assertThatThrownBy(() -> service.transcribe("token", new TranscriptionCommand("en", null), audio))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception.problemType()).isEqualTo("voice-unavailable");
                });
    }

    @Test
    void answersA503ProblemWhenIntegrationsCannotBeReachedForSpeech() {
        assertThatThrownBy(() -> service.speak("token", new SpeechCommand("Hello", "en")))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception.problemType()).isEqualTo("voice-unavailable");
                    assertThat(exception.getMessage()).isEqualTo("Voice playback is not available right now.");
                });
    }

    @Test
    void answersA503ProblemWhenIntegrationsCannotBeReachedForIntent() {
        IntentCommand command = new IntentCommand("open requests", List.of(new IntentOption("n1", "Requests")));

        assertThatThrownBy(() -> service.resolveIntent("token", command))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(exception.problemType()).isEqualTo("voice-unavailable");
                    assertThat(exception.getMessage()).isEqualTo("Voice commands are not available right now.");
                });
    }

    @Test
    void stripsTheIntentSpeechAndOptionNames() {
        assertThat(new IntentCommand("  open  ", List.of()).speech()).isEqualTo("open");
        assertThat(new IntentCommand(null, List.of()).speech()).isNull();
        assertThat(new IntentOption("n1", "  Requests  ").name()).isEqualTo("Requests");
        assertThat(new IntentOption("n1", null).name()).isNull();
    }

    @Test
    void stripsTheSpeechText() {
        assertThat(new SpeechCommand("  Hello  ", "en").text()).isEqualTo("Hello");
        assertThat(new SpeechCommand(null, "en").text()).isNull();
    }
}
