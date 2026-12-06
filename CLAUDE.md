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

Two jobs in `HouseSyncService`. Design and evidence: Momentum's list is the only source of "open"; the application deadline is display data, never a status input (Vidingehem extends deadlines on the same listing every few days, so any deadline rule hides open ads: in Dec 2026 a deadline rule hid 790 of 1,026 open listings).

- **`syncHouseList()`**: `@Scheduled` every `listSyncIntervalMinutes` (15). Fetches the whole list in one request and refuses it unless `count` matches the items, ids are unique, it is non-empty, and it did not shrink by more than 25% (a shrink must repeat on the next snapshot). A trusted snapshot sets `listed` on every row it contains (inserting new `(id, availableFrom)` keys) and clears it on every other row. Rows that are new, back on the list, or whose description changed get `detail_due_at = null` (fetch now). Type metadata is refreshed at most daily.
- **Status rule, `applyStatus`**: the only writer of `end_date`. Open = `listed` and `unavailable_at IS NULL`. Every snapshot and every detail fetch recomputes it, so any wrong state heals within one snapshot.
- **Detail worker (`runDetailTick` → `syncOneHouseDetail`)**: self-rescheduling via `TaskScheduler`. Each tick fetches at most one listed row with `detail_due_at <= now` (null first), then waits `detailFetchMinDelaySeconds` (15) so a backlog drains one request at a time; when nothing is due it polls the DB every `detailFetchIdleDelaySeconds` (60) without calling Momentum. After a 200 the next fetch is due at deadline + 15 min, capped at `detailMaxAgeHours` (24, keeps applicant counts and the queue cut-off fresh); a deadline already past while still listed rechecks in 1 h; year-9999 deadlines fall back to the cap. 404 or 400 `NotAvailable` (`ListingUnavailableException`) sets `unavailable_at` (ends the row) and rechecks in 2 h while it is still listed; a later 200 clears it. Other failures retry in 15 min. Steady state is roughly 1,100 requests a day.

The detail price (`pricing.price`) overrides the list price, because the list omits it for parking; the list never overwrites a price with null. Image entries without a file id (address ending in `/files/`) are dropped.

### Geocoding

`GeocodeQuery` builds the lookup string: Momentum's `completeAdress`, or street + number + city, with the town taken from the area path ("Norr, Växjö") when the city is missing. `AddressGeocodeService` tries enabled providers in `@Order` (Google, then Nominatim) and caches per address; NOT_FOUND is cached only when every provider says so.

### Description translation

Descriptions arrive in Swedish. After a successful detail fetch, `DescriptionTranslationService` fills `house.description_en` via Claude (`ClaudeTranslator`, official `anthropic-java` SDK). Translations are cached by SHA-256 of the source text in `description_translation`, so each distinct text is translated once; a changed description clears `description_en` and is retranslated on the next refresh.

### Label translation

Vidingehem's labels (type names and descriptions, parking types, floors, apartment features) are Swedish. `LabelTranslationService` runs hourly, collects every distinct label in the database, and translates new ones once with `ClaudeTranslator.translateLabel` into `label_translation` (keyed by SHA-256 of the exact source text). The database keeps the Swedish; the SPA loads `GET /api/labels` (Swedish → English) once and shows English through `en()` in `frontend/src/lib/labels.ts`. Place names, addresses and file names are not translated.

### Criteria tags

24 filterable criteria (`ListingCriterion`: key, label, group apartment/building/area, and the definition the model sees) are served at `GET /api/criteria`. `CriteriaTaggingService` runs hourly on the sync thread and tags every listed home (not parking: it has no description) with Claude from its type, floor, Vidingehem feature list and description. The answer is cached in `criteria_tagging` by SHA-256 of that input, so homes sharing a building description and feature list cost one call, and `house.criteria_input_sha256` makes a listing re-tag only when its input changes. `house.criteria_json` (a JSON array of keys, null until tagged) is served as `criteria` on each house. Descriptions mostly describe the building or area, not the apartment; the feature list is the per-apartment source.

### Alerts and health

`SyncStallMonitor` runs every 10 minutes on its own scheduler thread and sends one Telegram message per stall when the last complete list snapshot, or the last detail-worker tick, is older than `SYNC_STALL_ALERT_MINUTES`. Coolify's healthcheck probes `/actuator/health` on port 8080.

### API

`GET /api/houses` returns open listings only (`end_date IS NULL`). `GET /api/houses/{internalId}` returns one listing, ended or not, for deep links. `GET /api/config` serves runtime SPA settings (`mapTileUrl`), so keys stay in env vars and one image serves every environment.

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
| `LIST_SYNC_INTERVAL_MINUTES` | 15 | Minutes between list snapshots |
| `DETAIL_MAX_AGE_HOURS` | 24 | Longest a listed row's details go without a refetch |
| `DETAIL_FETCH_MIN_DELAY_SECONDS` | 15 | Gap after each detail request |
| `DETAIL_FETCH_IDLE_DELAY_SECONDS` | 60 | DB poll interval when no detail is due |
| `CARTO_API_KEY` | (empty) | Carto basemap key, appended to the tile URL the SPA gets from `/api/config`. Without it tiles show an "API KEY REQUIRED" watermark |
| `GOOGLE_GEOCODING_API_KEY` | (empty) | Enables Google geocoding, tried before Nominatim |
| `ANTHROPIC_API_KEY` | (empty) | Enables English translation of descriptions (`claude-haiku-5-5`, override with `TRANSLATION_MODEL`) |
| `TELEGRAM_BOT_TOKEN` / `TELEGRAM_CHAT_ID` | (empty) | Owner alerts (detail-sync stall). Empty disables them |
| `ALERTS_ENVIRONMENT` | (empty) | Label in alert text, e.g. `staging` |
| `SYNC_STALL_ALERT_MINUTES` | 60 | Alert when the list snapshot or the detail worker has not run for this long |

## Legacy

- `Homes` + `HomesRepository` (in `jpa/`) — map to the old `homes` DB table which still exists.
- `legacy/HomeSearchConfig` + `legacy/MarketPlaceDescription` — user preference types kept because `SlackService` is retained for future use.
- `SlackService` / `SlackServiceImpl` / `SlackClient` — Slack notification path is intact but no longer scheduled. Kept available for future re-introduction.
