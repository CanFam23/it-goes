-- One row per season. Lets concurrent requests create a season with INSERT ... ON CONFLICT
-- (SeasonRepository.findOrCreate) instead of racing to insert duplicates.
ALTER TABLE season ADD CONSTRAINT season_start_date_key UNIQUE (start_date);

-- Logging a ski day now creates its season, like posting a trip. Create the seasons for days
-- logged before that. A season runs October 1 to September 30, so shifting a date back nine
-- months gives the calendar year its season starts in.
INSERT INTO season (start_date, end_date)
SELECT DISTINCT make_date(y, 10, 1), make_date(y + 1, 9, 30)
FROM (SELECT extract(year FROM ski_date - interval '9 months')::int AS y FROM ski_day_log) days
ON CONFLICT (start_date) DO NOTHING;
