package io.github.hindih3.commuteplanner.ask;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import io.github.hindih3.commuteplanner.planner.HomeTrip;
import io.github.hindih3.commuteplanner.planner.HomeTripPlanner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers a plain-English commute question with Claude. Claude can't see the database;
 * instead it gets tools, asks us to run them, and we call the planner and send back
 * what it returned. The planner stays the source of truth.
 */
@Service
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    static final String MODEL = "claude-haiku-5-5";
    static final ZoneId CHICAGO = ZoneId.of("America/Chicago");
    // Each round is one API call. A normal question takes two (tool call, then answer),
    // so hitting this means the model is going in circles.
    private static final int MAX_ROUNDS = 5;

    private static final String SYSTEM_PROMPT = """
            You answer questions about one student's commute home from UIC in Chicago: \
            they walk, bus or take the Blue Line to Union Station, then ride the Metra \
            SouthWest Service (SWS) train home.

            Use the tools for every time you mention. Never guess or invent train times \
            or routes. If the tools can't answer the question, say so.

            Keep answers short, a few sentences at most, like a text from a friend who \
            checked the schedule. Use 12-hour times like 4:42 PM.""";

    // The tool Claude sees. The description is how it decides when to call the tool,
    // so it's written like docs for a coworker. The input schema is plain JSON Schema.
    private static final Tool NEXT_TRAINS_HOME = Tool.builder()
            .name("next_trains_home")
            .description("""
                    Finds the next Metra SWS trains home from Union Station that the student \
                    can still catch after leaving campus at a given time, with the routes \
                    (walk, bus, Blue Line) that get them there in time. Trains they can't \
                    make are skipped. Returns an empty list when no train is left today.""")
            .inputSchema(Tool.InputSchema.builder()
                    .properties(Tool.InputSchema.Properties.builder()
                            .putAdditionalProperty("leave_at", JsonValue.from(Map.of(
                                    "type", "string",
                                    "description", "When they leave campus, 24-hour HH:MM, e.g. 16:20")))
                            .putAdditionalProperty("count", JsonValue.from(Map.of(
                                    "type", "integer",
                                    "description", "How many trains to return, 1 to 5. Default 1.")))
                            .build())
                    .required(List.of("leave_at"))
                    .build())
            .build();

    /** The JSON Claude sends as the tool's input. Field names match the schema's properties. */
    record NextTrainsHomeInput(String leave_at, Integer count) {}

    private final AnthropicClient client;
    private final HomeTripPlanner homeTrips;
    private final JsonMapper json;

    // Constructor injection again. AnthropicClient is the bean from AnthropicConfig,
    // HomeTripPlanner is your @Component, and JsonMapper is the Jackson mapper Spring Boot
    // configures for you (the same one that turns your records into JSON responses).
    public AskService(AnthropicClient client, HomeTripPlanner homeTrips, JsonMapper json) {
        this.client = client;
        this.homeTrips = homeTrips;
        this.json = json;
    }

    public String ask(String question) {
        // The model has no clock. Tell it what "now" is, or "can I make a train if I
        // leave now?" is unanswerable. It goes in the user message rather than the system
        // prompt so the system prompt stays identical across calls.
        String now = LocalDateTime.now(CHICAGO).format(DateTimeFormatter.ofPattern("EEEE HH:mm"));

        // The builder holds the whole conversation. Each round we add to it and send it
        // all again: the API is stateless and remembers nothing between calls.
        MessageCreateParams.Builder conversation = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(4096L)
                .system(SYSTEM_PROMPT)
                .addTool(NEXT_TRAINS_HOME)
                // Picking a tool and summarizing a few times needs little reasoning
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .addUserMessage("It is " + now + " in Chicago.\n\n" + question);

        for (int round = 1; round <= MAX_ROUNDS; round++) {
            Message response = client.messages().create(conversation.build());
            StopReason stop = response.stopReason().orElse(StopReason.END_TURN);

            if (!stop.equals(StopReason.TOOL_USE)) {
                if (stop.equals(StopReason.REFUSAL) || stop.equals(StopReason.MAX_TOKENS)) {
                    log.warn("Claude stopped early ({}) on: {}", stop, question);
                    return "Sorry, I couldn't answer that one.";
                }
                return textOf(response); // END_TURN: Claude wrote its final answer
            }

            // Claude wants tools run. Its message goes into the conversation first,
            // unchanged (it includes the tool_use blocks the results will point back to).
            conversation.addMessage(response);

            // One response can ask for several tools at once; all results go back in a
            // single user message.
            List<ContentBlockParam> results = new ArrayList<>();
            for (ContentBlock block : response.content()) {
                block.toolUse().ifPresent(call -> results.add(ContentBlockParam.ofToolResult(run(call))));
            }
            conversation.addMessage(MessageParam.ofUserOfContentBlockParams(results));
        }

        log.warn("Gave up after {} rounds on: {}", MAX_ROUNDS, question);
        return "Sorry, I couldn't work that out.";
    }

    /** Runs one tool call and wraps the outcome as a tool_result tied to the call's id. */
    private ToolResultBlockParam run(ToolUseBlock call) {
        ToolResultBlockParam.Builder result = ToolResultBlockParam.builder().toolUseId(call.id());
        try {
            String output = switch (call.name()) {
                case "next_trains_home" -> nextTrainsHome(call._input().convert(NextTrainsHomeInput.class));
                default -> throw new IllegalArgumentException("Unknown tool: " + call.name());
            };
            return result.content(output).build();
        } catch (IllegalArgumentException | DateTimeParseException e) {
            // Bad input from the model. Tell it what went wrong so it can retry,
            // instead of failing the whole request.
            return result.content("Error: " + e.getMessage()).isError(true).build();
        }
    }

    private String nextTrainsHome(NextTrainsHomeInput input) {
        LocalTime leaveAt = LocalTime.parse(input.leave_at());
        int count = input.count() == null ? 1 : Math.clamp(input.count(), 1, 5);
        List<HomeTrip> trips = homeTrips.trips(leaveAt, count);
        // Same JSON your GET /trips/home returns, so Claude reads exactly what a client would
        return json.writeValueAsString(trips);
    }

    private static String textOf(Message response) {
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining("\n"))
                .strip();
    }
}
