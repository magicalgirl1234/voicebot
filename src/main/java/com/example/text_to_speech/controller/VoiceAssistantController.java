package com.example.text_to_speech.controller;

import com.example.text_to_speech.dto.TextRequest;
import com.example.text_to_speech.dto.TextResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiAudioSpeechModel;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class VoiceAssistantController {

    private static final Logger logger = LoggerFactory.getLogger(VoiceAssistantController.class);

    private static final String SYSTEM_PROMPT =
            "You are a fast and concise AI voice assistant. Keep responses conversational, " +
                    "short (max 2 sentences), friendly, avoid filler words. Be helpful and direct.";

    private final ChatModel chatModel;
    private final OpenAiAudioSpeechModel audioSpeechModel;

    public VoiceAssistantController(ChatModel chatModel, OpenAiAudioSpeechModel audioSpeechModel) {
        this.chatModel = chatModel;
        this.audioSpeechModel = audioSpeechModel;
    }

    @PostMapping("/ask-ai")
    public ResponseEntity<TextResponse> askAI(@Valid @RequestBody TextRequest request) {
        logger.info("Received ask-ai request with text: {}", request.getText());

        try {
            long startTime = System.currentTimeMillis();

            SystemMessage systemMessage = new SystemMessage(SYSTEM_PROMPT);
            UserMessage userMessage = new UserMessage(request.getText());
            Prompt prompt = new Prompt(List.of(systemMessage, userMessage));

            String aiResponse = chatModel.call(prompt).getResult().getOutput().getContent();

            long endTime = System.currentTimeMillis();
            logger.info("GPT request completed in {} ms", (endTime - startTime));

            return ResponseEntity.ok(new TextResponse(aiResponse));

        } catch (Exception e) {
            logger.error("Error processing AI request: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new TextResponse(null, "Unable to process request"));
        }
    }

    @PostMapping("/text-to-speech")
    public ResponseEntity<?> textToSpeech(@Valid @RequestBody TextRequest request) {
        logger.info("Received TTS request with text length: {}", request.getText().length());

        try {
            long startTime = System.currentTimeMillis();

            byte[] audioBytes = audioSpeechModel.call(request.getText());

            long endTime = System.currentTimeMillis();
            logger.info("TTS completed in {} ms, audio size: {} bytes",
                    (endTime - startTime), audioBytes.length);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.valueOf("audio/mpeg"));
            headers.setContentLength(audioBytes.length);
            headers.set("Content-Disposition", "inline; filename=\"response.mp3\"");

            return ResponseEntity.ok().headers(headers).body(audioBytes);

        } catch (Exception e) {
            logger.error("TTS error: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new TextResponse(request.getText(), "TTS failed, returning text"));
        }
    }

    @PostMapping("/voice-chat")
    public ResponseEntity<?> voiceChat(@Valid @RequestBody TextRequest request) {
        ResponseEntity<TextResponse> aiResponse = askAI(request);

        if (!aiResponse.getStatusCode().is2xxSuccessful() ||
                aiResponse.getBody() == null ||
                aiResponse.getBody().getResponse() == null) {
            return aiResponse;
        }

        return textToSpeech(new TextRequest(aiResponse.getBody().getResponse()));
    }

    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("AI Voice Assistant is running!");
    }
}
