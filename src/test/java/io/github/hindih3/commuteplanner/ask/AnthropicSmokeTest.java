package io.github.hindih3.commuteplanner.ask;

import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.TextBlock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One real call to the Claude API through the AnthropicClient bean, to prove the key
 * and the wiring work. It costs money and needs the network, so it's skipped unless
 * you ask for it:
 *
 *   ./mvnw test -Dtest=AnthropicSmokeTest -Dlive=true
 */
@SpringBootTest
@EnabledIfSystemProperty(named = "live", matches = "true")
class AnthropicSmokeTest {

    @Autowired
    AnthropicClient client;

    @Test
    void haikuAnswers() {
        Message response = client.messages().create(MessageCreateParams.builder()
                .model(AskService.MODEL)
                .maxTokens(1024L)
                .addUserMessage("Reply with one word: pong")
                .build());

        String text = response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());

        // Not isEqualTo("pong"): model output varies ("Pong!", "pong."), so check the shape only
        assertThat(text).isNotBlank();
    }
}
