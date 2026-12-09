# Public read API (current paths)

These existing paths are under the Spring context path `/api`. Anonymous GET requests are allowed. Other methods remain protected. The frontend calls the backend directly for server rendered pages using `BACKEND_URL` (default `http://localhost:8080`) and `cache: "no-store"`.

The canonical trip reads are:

| Request | Response |
| --- | --- |
| `GET /api/trips?page=0&size=5` | `{"trips":[...],"numPages":1}`; `page` is zero based and `size` is 1 through 5. Default is page 0, size 5. |
| `GET /api/trips/1` | One trip detail object with the fields listed below. |
| `GET /api/trips/routes` | A GeoJSON FeatureCollection with a `features` array. |

Trips are ordered by trip date descending, then ID descending, so pagination is stable when dates match. Invalid parameters return `400`, missing trips return `404`, and errors use `{"message":"..."}`. For no trips, `/trips` returns `200` with `{"trips":[],"numPages":0}`; for no routes, `/trips/routes` returns an empty `features` array. See [OpenAPI](openapi.yaml) for schemas and examples.

Trip detail (`GET /api/trips/1`) example: `{"id":1,"title":"...","desc":"...","locationName":"...","stateCountry":"...","dateOfTrip":"2025-01-01","datePosted":"2025-01-02","dateUpdated":"2025-01-02","authorUsername":"nick","peopleInvolved":["nick","friend"],"route":null,"location":[-111.4,45.3],"imageURL":"...","authorName":"Nick Clouse","companionNames":["Friend Name"]}`. `route` is a GeoJSON MultiLineString when present, one line per GPX segment, with elevation and time per point. The name list excludes the author.

The stats reads are:

| Request | Response |
| --- | --- |
| `GET /api/stats/days-skied?year=2024` | `[ {"firstName":"...","daysSkied":2,"year":2024} ]` |
| `GET /api/stats/days-skied/locations?year=2024` | `[ {"firstName":"...","daysSkied":2,"location":"...","year":2024} ]` |

`year` is the calendar year the season starts in (the October 1 to September 30 season); omit it for all-time totals. Both return an empty array when no data matches.

The old aliases (`/getTrips`, `/getTrip`, `/getAllTripFeatureRoutes`, `/getDaysSkied`, `/getDaysSkiedLocation`) were removed on 2026-11-29. Unauthenticated requests to any unmapped path, including those, return `401` with `{"message":"Authentication required."}`.

## Local database setup

Create an empty PostgreSQL database with PostGIS available to the database user. Flyway creates the PostGIS extension and application tables on first start; Hibernate validates the result on every start. The database user needs permission to create the extension, or a database administrator must install PostGIS first. Set the datasource credentials and JWT key in the Git-ignored `ig_api/.env` (see [Configuration](configuration.md)); `ddl-auto=validate` is already set in `application.yml`. Start with the `dev` profile to add demo data only when all application tables are empty. Restarting with `dev` keeps those rows; without `dev`, no demo data is added. Never use `create-drop` after storing data you want to keep.
