package io.github.hindih3.commuteplanner.planner;

import org.junit.jupiter.api.Test;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Plain unit test, no Spring and no database: a small made-up tree home, a fake
// timetable for the 157 and the Metra, and a real Planner doing the searching.
class HomeTripPlannerTest {

    // Two ways to Union Station: walk the whole way (20 min), or walk 2 min and ride the 157 (8 min)
    List<Segment> treeHome = List.of(
            new Segment(1, null, Mode.WALK, "Leave class",           0, null, null),
            new Segment(2, 1,    Mode.WALK, "Walk to Union Station", 20, null, null),
            new Segment(3, 1,    Mode.WALK, "Walk to 157 stop",      2, null, null),
            new Segment(4, 3,    Mode.BUS,  "157 to Union Station",  8, "157", 5)
    );

    // The fake timetable, by line. "SWS" plays the Metra at Union Station.
    Map<String, List<LocalTime>> timetable = Map.of(
            "157", List.of(LocalTime.of(16, 10), LocalTime.of(16, 30)),
            "SWS", List.of(LocalTime.of(16, 42), LocalTime.of(17, 12), LocalTime.of(17, 42))
    );

    // Same trick as PlannerTest: DepartureSource has one method, so a lambda can be one
    DepartureSource fake = (line, stop, after) ->
            timetable.get(line).stream().filter(t -> !t.isBefore(after)).findFirst();

    // SegmentRepository normally queries Postgres; the mock just hands back the tree above
    SegmentRepository segments = mock(SegmentRepository.class);

    // No bus boarding buffer, so the bus times below are exact. The 1-minute Metra
    // buffer is HomeTripPlanner's own and still applies.
    Planner planner = new Planner(fake, 0);
    HomeTripPlanner homeTrips = new HomeTripPlanner(segments, planner, fake);

    HomeTripPlannerTest() {
        when(segments.findByCommute(Commute.TO_UNION)).thenReturn(treeHome);
    }

    @Test
    void catchesTheFirstTrainYouCanMake() {
        // Leave 16:00. 157: at the stop 16:02, bus 16:10, Union Station 16:18. Walk: 16:20.
        // Both make the 16:42.
        List<HomeTrip> trips = homeTrips.trips(LocalTime.of(16, 0), 1);

        assertThat(trips).hasSize(1);
        assertThat(trips.getFirst().train()).isEqualTo(LocalTime.of(16, 42));
        assertThat(trips.getFirst().plans()).hasSize(2);
        assertThat(trips.getFirst().plans().getFirst().arrival()).isEqualTo(LocalTime.of(16, 18));
    }

    @Test
    void skipsATrainYouCantReachInTime() {
        // Leave 16:30. At the 157 stop 16:32, after the last bus: no bus route. Walk: 16:50.
        // That misses the 16:42, so the first train you can make is the 17:12.
        List<HomeTrip> trips = homeTrips.trips(LocalTime.of(16, 30), 1);

        assertThat(trips).extracting(HomeTrip::train).containsExactly(LocalTime.of(17, 12));
        assertThat(trips.getFirst().plans()).singleElement()
                .extracting(plan -> plan.legs().getLast().segment().description())
                .isEqualTo("Walk to Union Station");
    }

    @Test
    void youNeedToBeThereAMinuteBeforeTheTrainLeaves() {
        // Leave 16:21: the walk arrives 16:41, one minute before the 16:42. That counts.
        assertThat(walkArrivals(homeTrips.trips(LocalTime.of(16, 21), 1)))
                .containsExactly(LocalTime.of(16, 41));

        // Leave 16:22: the walk arrives 16:42, as the train leaves. That doesn't count, and
        // only the 157 (16:30 bus, there 16:38) still makes the 16:42.
        List<HomeTrip> trips = homeTrips.trips(LocalTime.of(16, 22), 1);
        assertThat(trips.getFirst().train()).isEqualTo(LocalTime.of(16, 42));
        assertThat(walkArrivals(trips)).isEmpty();
    }

    @Test
    void returnsAsManyTrainsAsAskedFor() {
        List<HomeTrip> trips = homeTrips.trips(LocalTime.of(16, 0), 2);

        assertThat(trips).extracting(HomeTrip::train)
                .containsExactly(LocalTime.of(16, 42), LocalTime.of(17, 12));
    }

    @Test
    void stopsWhenTheTrainsRunOut() {
        // Leave 17:00. No buses left, walk arrives 17:20: misses the 17:12, makes the 17:42.
        // That's the last train, so asking for 5 gets just 1.
        List<HomeTrip> trips = homeTrips.trips(LocalTime.of(17, 0), 5);

        assertThat(trips).extracting(HomeTrip::train).containsExactly(LocalTime.of(17, 42));
    }

    @Test
    void noTrainsLeftMeansAnEmptyList() {
        assertThat(homeTrips.trips(LocalTime.of(18, 0), 1)).isEmpty();
    }

    // When the walk-the-whole-way plan arrives, for the first trip (empty if it doesn't make it)
    private List<LocalTime> walkArrivals(List<HomeTrip> trips) {
        return trips.getFirst().plans().stream()
                .filter(plan -> plan.legs().getLast().segment().description().equals("Walk to Union Station"))
                .map(Plan::arrival)
                .toList();
    }
}
