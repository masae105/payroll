package com.example.payroll.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Gemini API（generateContent）を RestClient で呼び出すクライアント。
 * <p>
 * API キー未設定・無効化・通信失敗のいずれの場合も例外は投げず {@link Optional#empty()} を返す。
 * 呼び出し側はその場合に定型文へフォールバックする。
 */
@Component
public class GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

    private final String apiKey;
    private final String model;
    private final boolean enabled;
    private final RestClient restClient;

    public GeminiClient(
        @Value("${gemini.api-key:}") String apiKey,
        @Value("${gemini.model:gemini-2.5-flash}") String model,
        @Value("${gemini.enabled:true}") boolean enabled
    ) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.enabled = enabled;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder()
            .baseUrl(BASE_URL)
            .requestFactory(factory)
            .build();
    }

    /** API キーが設定され、かつ有効化されているか */
    public boolean isAvailable() {
        return enabled && !apiKey.isEmpty();
    }

    /**
     * プロンプトを送信し、生成されたテキストを返す。
     * 利用不可・失敗時は空を返す（キーはログに出さない）。
     */
    public Optional<String> generate(String prompt) {
        if (!isAvailable()) {
            return Optional.empty();
        }
        Map<String, Object> body = Map.of(
            "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
            "generationConfig", Map.of("temperature", 0.2)
        );
        try {
            Map<?, ?> response = restClient.post()
                .uri("/models/{model}:generateContent", model)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);
            return extractText(response);
        } catch (Exception e) {
            log.warn("Gemini API の呼び出しに失敗しました: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** candidates[0].content.parts[*].text を連結して取り出す */
    static Optional<String> extractText(Map<?, ?> response) {
        if (response == null || !(response.get("candidates") instanceof List<?> candidates) || candidates.isEmpty()) {
            return Optional.empty();
        }
        if (!(candidates.get(0) instanceof Map<?, ?> candidate)
            || !(candidate.get("content") instanceof Map<?, ?> content)
            || !(content.get("parts") instanceof List<?> parts)) {
            return Optional.empty();
        }
        StringBuilder sb = new StringBuilder();
        for (Object part : parts) {
            if (part instanceof Map<?, ?> p && p.get("text") instanceof String text) {
                sb.append(text);
            }
        }
        String text = sb.toString().trim();
        return text.isEmpty() ? Optional.empty() : Optional.of(text);
    }
}
