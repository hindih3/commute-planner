package io.github.hindih3.commuteplanner.planner;

import java.time.LocalTime;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /trips/home?start=16:20 returns the first Metra train you can make after
 * leaving class, with the routes that make it, so you don't have to type a deadline.
 * Add count=2 for the train after that too. An empty array means no train left today.
 */
@RestController
public class HomeTripController {

    private final HomeTripPlanner homeTrips;

    // Same constructor injection as PlanController: Spring sees this needs a
    // HomeTripPlanner, finds the one @Component of that type, and passes it in.
    public HomeTripController(HomeTripPlanner homeTrips) {
        this.homeTrips = homeTrips;
    }

    @GetMapping("/trips/home")
    public List<HomeTrip> tripsHome(@RequestParam LocalTime start,
                                    // Optional, like commute on /plans: leave it out and you get 1
                                    @RequestParam(defaultValue = "1") int count) {
        // Each HomeTrip record becomes {"train": "16:42:00", "plans": [...]} via Jackson.
        return homeTrips.trips(start, count);
    }
}
