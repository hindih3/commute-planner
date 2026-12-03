package io.github.hindih3.commuteplanner.ask;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * POST /ask with {"question": "can I make a train if I leave at 4:30?"} returns
 * {"answer": "..."}. POST rather than GET because the question travels in a JSON body,
 * and each call costs money, so it shouldn't be something a browser repeats on its own.
 */
@RestController
public class AskController {

    /** The request body. Jackson builds this record from the incoming JSON. */
    public record AskRequest(String question) {}

    /** The response body. Jackson turns it into {"answer": "..."}. */
    public record AskResponse(String answer) {}

    private final AskService askService;

    public AskController(AskService askService) {
        this.askService = askService;
    }

    @PostMapping("/ask")
    public AskResponse ask(@RequestBody AskRequest request) {
        // @RequestBody: read the body as JSON into AskRequest. A body that isn't JSON at
        // all is already a 400 from Spring; a missing or blank question we reject here,
        // before spending an API call on it.
        if (request.question() == null || request.question().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question is required");
        }
        return new AskResponse(askService.ask(request.question()));
    }
}
