package com.lighthouse.learning.voice;

import com.lighthouse.learning.assistant.ServiceTokenClient;
import com.lighthouse.learning.platform.http.RetryAfter;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceService {

    private static final String TRANSCRIPTIONS_PATH = "/internal/voice/transcriptions";
    private static final String SPEECH_PATH = "/internal/voice/speech";
    private static final String INTENT_PATH = "/internal/voice/intent";
    private static final String USER_AUTHORIZATION = "X-User-Authorization";
    private static final String AUDIO_FILENAME = "audio";
    private static final long DEFAULT_RETRY_AFTER_SECONDS = 60;
    private static final Messages TRANSCRIPTION = new Messages("Voice transcription is busy. Try again later.",
            "The audio could not be transcribed.", "Voice transcription is not available right now.");
    private static final Messages SPEECH = new Messages("Voice playback is busy. Try again later.",
            "The text could not be spoken.", "Voice playback is not available right now.");
    private static final Messages INTENT = new Messages("Voice commands are busy. Try again later.",
            "The command could not be understood.", "Voice commands are not available right now.");

    private final RestClient voiceRestClient;
    private final ServiceTokenClient serviceTokens;

    public TranscriptionView transcribe(String userToken, TranscriptionCommand command, MultipartFile file) {
        AudioUpload audio = AudioUpload.of(file);
        OperationLog operation = OperationLog.start(log, "voice.transcribe");
        try {
            TranscriptionView transcription = forward(userToken, command, audio);
            operation.success(Map.of("dependency", "integrations", "sizeBytes", audio.content().length));
            return transcription;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, exception, TRANSCRIPTION);
        } catch (RestClientException | IllegalStateException exception) {
            throw failed(operation, exception, TRANSCRIPTION);
        }
    }

    public byte[] speak(String userToken, SpeechCommand command) {
        OperationLog operation = OperationLog.start(log, "voice.speak");
        try {
            byte[] audio = synthesize(userToken, command);
            operation.success(Map.of("dependency", "integrations", "sizeBytes", audio.length, "inputCharacters", command.text().length()));
            return audio;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, exception, SPEECH);
        } catch (RestClientException | IllegalStateException exception) {
            throw failed(operation, exception, SPEECH);
        }
    }

    public IntentView resolveIntent(String userToken, IntentCommand command) {
        OperationLog operation = OperationLog.start(log, "voice.intent");
        try {
            IntentView intent = classify(userToken, command);
            operation.success(Map.of("dependency", "integrations", "inputCharacters", command.speech().length(),
                    "count", command.options().size()));
            return intent;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, exception, INTENT);
        } catch (RestClientException | IllegalStateException exception) {
            throw failed(operation, exception, INTENT);
        }
    }

    private TranscriptionView forward(String userToken, TranscriptionCommand command, AudioUpload audio) {
        TranscriptionView transcription = authorized(voiceRestClient.post().uri(TRANSCRIPTIONS_PATH), userToken)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(multipart(command, audio))
                .retrieve()
                .body(TranscriptionView.class);
        if (transcription == null || transcription.text() == null) {
            throw new IllegalStateException("Integrations returned an unexpected transcription");
        }
        return transcription;
    }

    private byte[] synthesize(String userToken, SpeechCommand command) {
        byte[] audio = authorized(voiceRestClient.post().uri(SPEECH_PATH), userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(command)
                .retrieve()
                .body(byte[].class);
        if (audio == null || audio.length == 0) {
            throw new IllegalStateException("Integrations returned no speech audio");
        }
        return audio;
    }

    private IntentView classify(String userToken, IntentCommand command) {
        IntentView intent = authorized(voiceRestClient.post().uri(INTENT_PATH), userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(command)
                .retrieve()
                .body(IntentView.class);
        if (intent == null || intent.action() == null) {
            throw new IllegalStateException("Integrations returned an unexpected intent");
        }
        return intent;
    }

    private RestClient.RequestBodySpec authorized(RestClient.RequestBodySpec request, String userToken) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                .header(USER_AUTHORIZATION, "Bearer " + userToken)
                .header(CorrelationId.HEADER, CorrelationId.current());
    }

    private static MultiValueMap<String, ?> multipart(TranscriptionCommand command, AudioUpload audio) {
        MultipartBodyBuilder parts = new MultipartBodyBuilder();
        parts.part("audio", audio.content()).filename(AUDIO_FILENAME).contentType(MediaType.parseMediaType(audio.contentType()));
        parts.part("language", command.language());
        if (StringUtils.hasText(command.vocabulary())) {
            parts.part("vocabulary", command.vocabulary());
        }
        return parts.build();
    }

    private static ApiException rejected(OperationLog operation, HttpStatusCodeException exception, Messages messages) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            long retryAfter = RetryAfter.seconds(exception, DEFAULT_RETRY_AFTER_SECONDS);
            operation.write("rate_limited", Map.of("dependency", "integrations", "retryAfterSeconds", retryAfter));
            return ApiException.tooManyRequests(messages.busy(), retryAfter);
        }
        operation.write("failed", Map.of("dependency", "integrations", "status", exception.getStatusCode().value()));
        if (status == HttpStatus.BAD_REQUEST) {
            return ApiException.badRequest(messages.rejected());
        }
        return unavailable(messages);
    }

    private static ApiException failed(OperationLog operation, RuntimeException exception, Messages messages) {
        operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
        return unavailable(messages);
    }

    private static ApiException unavailable(Messages messages) {
        return ApiException.serviceUnavailable("voice-unavailable", messages.unavailable());
    }

    private record Messages(String busy, String rejected, String unavailable) {
    }
}
