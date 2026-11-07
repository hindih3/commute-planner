package io.github.hindih3.commuteplanner.planner;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import static org.assertj.core.api.Assertions.assertThat;

// Same setup as PlanControllerTest: the whole app against the real database
// (the tree home from V3/V4, the SWS trains from V5/V6), with live CTA data off.
@SpringBootTest(properties = "cta.live.enabled=false")
@AutoConfigureMockMvc
class HomeTripControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void findsTheFirstTrainYouCanMake() {
        // Leave 16:20: walking the whole way (18 min) is at Union Station 16:38,
        // in time for the 16:42 with the 1-minute buffer
        assertThat(mvc.get().uri("/trips/home?start=16:20"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.length()").isEqualTo(1);

        assertThat(mvc.get().uri("/trips/home?start=16:20"))
                .bodyJson()
                .extractingPath("$[0].train").isEqualTo("16:42:00");
    }

    @Test
    void skipsATrainYouCantMake() {
        // Leave 17:00: walking gets there 17:18 and the 157 at 17:19, both after
        // the 17:12, so the first train you can make is the 17:42
        assertThat(mvc.get().uri("/trips/home?start=17:00"))
                .bodyJson()
                .extractingPath("$[0].train").isEqualTo("17:42:00");
    }

    @Test
    void countAsksForMoreTrains() {
        assertThat(mvc.get().uri("/trips/home?start=16:20&count=2"))
                .bodyJson()
                .extractingPath("$[*].train").asArray().containsExactly("16:42:00", "17:12:00");
    }

    @Test
    void afterTheLastTrainIsAnEmptyList() {
        // The last SWS train leaves 23:42
        assertThat(mvc.get().uri("/trips/home?start=23:50"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.length()").isEqualTo(0);
    }

    @Test
    void missingStartIsABadRequest() {
        assertThat(mvc.get().uri("/trips/home")).hasStatus4xxClientError();
    }

    @Test
    void unreadableStartIsABadRequest() {
        assertThat(mvc.get().uri("/trips/home?start=soon")).hasStatus4xxClientError();
    }
}
