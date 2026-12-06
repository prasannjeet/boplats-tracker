# boplats-tracker

Housing tracker for Vidingehem properties via the Momentum API v2.

## Building

This project requires **Java 25** and uses a corporate Maven wrapper (`mymvn`).

```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/amazon-corretto-25.jdk/Contents/Home
mymvn compile
mymvn test
```

## Architecture

Two jobs in `HouseSyncService`:

- **`syncHouseList()`** — `@Scheduled` every `listApiCacheDurationHours` (default 24h). Fetches the full property list and reconciles it against the active rows; then sweeps any house whose `applicationDeadline` has passed and ends it. The order matters: reconcile-then-sweep means a listing that the API still returns past its deadline is matched (and updated) before being ended, instead of producing a duplicate row that violates the `(id, available_from)` unique constraint. The sweep runs unconditionally — even when the API hiccups and returns an empty response — because past-deadline rows shouldn't linger as active just because the API was unhealthy. Active rows missing from a healthy API response are marked with `end_date`.
- **`syncHouseDetails()`** — self-rescheduling via `TaskScheduler` (no `@Scheduled`). After each detail fetch the next delay is recomputed as `detailRefreshIntervalHours / activeHouseCount`, clamped to `[detailFetchMinDelaySeconds, detailFetchMaxDelaySeconds]`. When no houses are active the loop polls every `detailFetchIdleDelaySeconds`. Each tick processes exactly one stale active house, so cadence is a consequence of workload rather than a magic constant.

Each detail tick first ends every row whose `applicationDeadline` has passed (Momentum stops serving those ads), so expired rows are never requested. A detail fetch answered with 404, or 400 with subcode `NotAvailable`, ends the row immediately (`ListingUnavailableException`); other failures are transient and retried next cycle. The detail price (`pricing.price`) overrides the list price, because the list omits it for parking. Image entries without a file id (address ending in `/files/`) are dropped.

### Geocoding

`GeocodeQuery` builds the lookup string: Momentum's `completeAdress`, or street + number + city, with the town taken from the area path ("Norr, Växjö") when the city is missing. `AddressGeocodeService` tries enabled providers in `@Order` (Google, then Nominatim) and caches per address; NOT_FOUND is cached only when every provider says so.

### Description translation

Descriptions arrive in Swedish. After a successful detail fetch, `DescriptionTranslationService` fills `house.description_en` via Claude (`ClaudeTranslator`, official `anthropic-java` SDK). Translations are cached by SHA-256 of the source text in `description_translation`, so each distinct text is translated once; a changed description clears `description_en` and is retranslated on the next refresh.

### Alerts and health

`DetailStallMonitor` checks hourly and sends one Telegram message per stall when the oldest active detail refresh is older than `DETAIL_STALL_ALERT_HOURS`. Coolify's healthcheck probes `/actuator/health` on port 8080.

### API

`GET /api/houses` returns active listings only (not ended, deadline not passed). `GET /api/houses/{internalId}` returns one listing, ended or not, for deep links. `GET /api/config` serves runtime SPA settings (`mapTileUrl`), so keys stay in env vars and one image serves every environment.

### Data model

A listing instance is uniquely `(id, availableFrom)`, not `id` alone. The `house` table has a surrogate `internal_id` BIGINT primary key plus a unique constraint on `(id, available_from)`. Same external `id` with a different `availableFrom` is treated as a new row — re-listed properties get a fresh row and never mutate the historical one. API items missing `availableFrom` are skipped with a warning (we have not observed null `availableFrom` in production data; sentinel handling would hide debugging signal).

### Queue points

`queuePointsCurrentPositionX` is nullable — it appears only after a listing has enough applicants to establish a cut-off. Once a non-null value is captured, it is sticky: a later null response from the API does not overwrite it. A new non-null value does overwrite, so a moving cut-off is reflected.

### Design history

Background and rationale for the current sync model: `docs/superpowers/specs/2026-05-06-house-sync-redesign-design.md`.

## Key env vars

| Var | Default | Purpose |
|-----|---------|---------|
| `VB_URL` | — | Momentum API base URL |
| `VB_API_KEY` | — | API key header value |
| `SLACK_WEBHOOK_URL` | — | Slack incoming webhook |
| `VX_PREFIX_LINK` | — | URL prefix for property links in Slack messages |
| `LIST_API_CACHE_DURATION_HOURS` | 24 | Hours between full list syncs |
| `DETAIL_REFRESH_INTERVAL_HOURS` | 12 | Hours before a house's details are considered stale |
| `DETAIL_FETCH_MIN_DELAY_SECONDS` | 30 | Lower bound on adaptive detail-fetch delay |
| `DETAIL_FETCH_MAX_DELAY_SECONDS` | 1800 | Upper bound on adaptive detail-fetch delay |
| `DETAIL_FETCH_IDLE_DELAY_SECONDS` | 1800 | Delay used when no houses are active |
| `CARTO_API_KEY` | (empty) | Carto basemap key, appended to the tile URL the SPA gets from `/api/config`. Without it tiles show an "API KEY REQUIRED" watermark |
| `GOOGLE_GEOCODING_API_KEY` | (empty) | Enables Google geocoding, tried before Nominatim |
| `ANTHROPIC_API_KEY` | (empty) | Enables English translation of descriptions (`claude-haiku-5-5`, override with `TRANSLATION_MODEL`) |
| `TELEGRAM_BOT_TOKEN` / `TELEGRAM_CHAT_ID` | (empty) | Owner alerts (detail-sync stall). Empty disables them |
| `ALERTS_ENVIRONMENT` | (empty) | Label in alert text, e.g. `staging` |
| `DETAIL_STALL_ALERT_HOURS` | 24 | Alert when an active listing's details are older than this |

## Legacy

- `Homes` + `HomesRepository` (in `jpa/`) — map to the old `homes` DB table which still exists.
- `legacy/HomeSearchConfig` + `legacy/MarketPlaceDescription` — user preference types kept because `SlackService` is retained for future use.
- `SlackService` / `SlackServiceImpl` / `SlackClient` — Slack notification path is intact but no longer scheduled. Kept available for future re-introduction.
