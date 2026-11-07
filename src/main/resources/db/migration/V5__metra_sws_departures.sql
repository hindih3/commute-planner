-- Metra SouthWest Service trains leaving Chicago Union Station on weekdays,
-- from Metra's SWS timetable (schedules.metrarail.com/pdf/SWS.pdf, generated
-- 2026-11-05, Weekday Outbound - Union Station to Manhattan).

-- Union Station is the origin of every outbound SWS train, so these are true
-- departure times. Metra isn't CTA, so there's no cta_stop_id: the live lookup
-- in LiveFirstDepartureSource finds none and falls back to this schedule.
INSERT INTO stop (id, name) VALUES
    (8, 'Chicago Union Station (Metra SWS)');

-- Explicit ids don't move the SERIAL counter, so move it past 8 (same as V3).
SELECT setval('stop_id_seq', (SELECT max(id) FROM stop));

-- Trains 805, 807, 809 and 811 (8:27 AM through 1:42 PM) are marked as possibly
-- up to 10 minutes late for midday maintenance.
INSERT INTO departure (line, stop_id, day_type, departs_at) VALUES
    -- SWS outbound at Union Station: 15 departures
    ('SWS', 8, 'WEEKDAY', '06:32'), ('SWS', 8, 'WEEKDAY', '07:27'), ('SWS', 8, 'WEEKDAY', '08:27'), ('SWS', 8, 'WEEKDAY', '09:42'), ('SWS', 8, 'WEEKDAY', '11:42'),
    ('SWS', 8, 'WEEKDAY', '13:42'), ('SWS', 8, 'WEEKDAY', '15:42'), ('SWS', 8, 'WEEKDAY', '16:27'), ('SWS', 8, 'WEEKDAY', '16:42'), ('SWS', 8, 'WEEKDAY', '17:12'),
    ('SWS', 8, 'WEEKDAY', '17:42'), ('SWS', 8, 'WEEKDAY', '18:42'), ('SWS', 8, 'WEEKDAY', '19:42'), ('SWS', 8, 'WEEKDAY', '21:42'), ('SWS', 8, 'WEEKDAY', '23:42');
