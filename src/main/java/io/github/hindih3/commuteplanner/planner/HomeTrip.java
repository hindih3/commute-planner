package io.github.hindih3.commuteplanner.planner;

import java.time.LocalTime;
import java.util.List;

public record HomeTrip(LocalTime train, List<Plan> plans) {}