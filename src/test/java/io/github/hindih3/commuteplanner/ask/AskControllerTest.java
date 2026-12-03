package io.github.hindih3.commuteplanner.ask;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Tests the HTTP layer only. @MockitoBean swaps the real AskService bean for a fake, so
// these tests never call the Claude API: free, offline, and the same answer every time.
@SpringBootTest(properties = "cta.live.enabled=false")
@AutoConfigureMockMvc
class AskControllerTest {

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    AskService askService;

    @Test
    void returnsTheAnswer() {
        when(askService.ask("next train?")).thenReturn("The 4:42 PM.");

        assertThat(mvc.post().uri("/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": \"next train?\"}"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.answer").isEqualTo("The 4:42 PM.");
    }

    @Test
    void blankQuestionIsABadRequest() {
        assertThat(mvc.post().uri("/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": \"  \"}"))
                .hasStatus(400);

        verify(askService, never()).ask(anyString()); // rejected before any API call
    }

    @Test
    void missingBodyIsABadRequest() {
        assertThat(mvc.post().uri("/ask").contentType(MediaType.APPLICATION_JSON))
                .hasStatus4xxClientError();
    }
}
