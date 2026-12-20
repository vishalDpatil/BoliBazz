# Business Rule Validation

Static evidence is consistent with the project rules in several high-risk areas:

- `TournamentService.owned(...)` is used throughout organizer-owned services inspected.
- Viewer data is built through `ViewerService.PublicSummary` and related public view services.
- CSRF, `If-Match` and `Idempotency-Key` handling is present in the API/client code inspected.
- Plain-Java rule classes include `RulesValidator`, `ImpactCalculator` and scoring rule calculators.

These are implementation observations, not proof of complete behavior. Runtime authorization, cross-tournament negative tests and browser journeys remain pending.

