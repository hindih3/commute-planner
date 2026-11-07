-- Train 815 (4:27 PM) is an express: it skips my station, so it shouldn't have been added
DELETE FROM departure
WHERE line = 'SWS' AND stop_id = 8 AND day_type = 'WEEKDAY' AND departs_at = '16:27';
