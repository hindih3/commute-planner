package io.github.hindih3.commuteplanner.planner;

import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class HomeTripPlanner {

    // Where the train home leaves from: line and stop id from V5.
    static final String METRA_LINE = "SWS";
    static final int UNION_STATION_STOP = 8;
    // Be on the platform at least this many minutes before the train leaves. The last
    // walk of every route home already includes getting through the station (V3).
    static final int METRA_BUFFER_MINUTES = 1;

    private final SegmentRepository segments;
    private final Planner planner;
    private final DepartureSource departures;

    // Constructor injection, same as PlanController. Spring finds one bean of each type
    // and passes it in. For DepartureSource there are two beans, and @Primary on
    // LiveFirstDepartureSource picks that one.
    public HomeTripPlanner(SegmentRepository segments, Planner planner, DepartureSource departures) {
        this.segments = segments;
        this.planner = planner;
        this.departures = departures;
    }

    /** The next `count` SWS trains you can catch after leaving class at leaveAt. */
    public List<HomeTrip> trips(LocalTime leaveAt, int count) {
        List<Segment> tree = segments.findByCommute(Commute.TO_UNION); // load once, reuse for every train
        List<HomeTrip> trips = new ArrayList<>();

        LocalTime after = leaveAt;
        while (trips.size() < count) {
            Optional<LocalTime> train = departures.next(METRA_LINE, UNION_STATION_STOP, after);
            if (train.isEmpty()) {
                break; // no more trains today
            }
            LocalTime deadline = train.get().minusMinutes(METRA_BUFFER_MINUTES);
            List<Plan> plans = planner.plan(tree, leaveAt, deadline);
            if (!plans.isEmpty()) {
                trips.add(new HomeTrip(train.get(), plans));
            }
            after = train.get().plusMinutes(1); // look for the train after this one
        }
        return trips;
    }
}