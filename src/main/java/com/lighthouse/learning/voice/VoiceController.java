package com.lighthouse.learning.voice;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/voice")
public class VoiceController {

    private final VoiceService voice;

    @PostMapping(value = "/transcriptions", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    TranscriptionView transcribe(@AuthenticationPrincipal Jwt token, @Valid @ModelAttribute TranscriptionCommand command,
            @RequestPart("audio") MultipartFile audio) {
        return voice.transcribe(token.getTokenValue(), command, audio);
    }

    @PostMapping("/speech")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    ResponseEntity<byte[]> speak(@AuthenticationPrincipal Jwt token, @Valid @RequestBody SpeechCommand command) {
        byte[] audio = voice.speak(token.getTokenValue(), command);
        return ResponseEntity.ok().contentType(MediaType.valueOf("audio/mpeg")).cacheControl(CacheControl.noStore()).body(audio);
    }

    @PostMapping(value = "/intent", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    ResponseEntity<IntentView> resolveIntent(@AuthenticationPrincipal Jwt token, @Valid @RequestBody IntentCommand command) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(voice.resolveIntent(token.getTokenValue(), command));
    }
}
