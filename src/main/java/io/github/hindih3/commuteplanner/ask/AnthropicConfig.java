package io.github.hindih3.commuteplanner.ask;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the Anthropic SDK client as a Spring bean.
 *
 * AnthropicClient is a library class, so it can't carry @Component like CtaClient does.
 * Instead, this @Bean method is a factory: Spring calls it once at startup and hands the
 * same client to every class that asks for an AnthropicClient in its constructor.
 */
@Configuration
public class AnthropicConfig {

    // Not AnthropicOkHttpClient.fromEnv(): that reads OS environment variables, but the key
    // lives in .env, which Spring loads as properties (see spring.config.import).
    // Spring also calls the client's close() on shutdown, releasing its connection pool.
    @Bean
    AnthropicClient anthropicClient(@Value("${anthropic.api-key}") String apiKey) {
        return AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .build();
    }
}
