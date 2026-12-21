# End-to-end and smoke checks

These scripts expect a running BoliBazz instance unless noted otherwise. Set `BASE` when the server is not at `http://localhost:8080`.

The folders are organized by purpose: `journeys/` for browser workflows, `smoke/` for fast HTTP checks, `tools/` for focused operational helpers, and `simulations/` for long-running demo data generation.

## Smoke checks

Smoke checks use HTTP and do not require a browser:

```powershell
$env:BASE = "http://localhost:8080"
python e2e/smoke/smoke_module2.py
python e2e/smoke/smoke_module5.py
```

## Browser journeys

Browser journeys use Playwright. Install the project dependencies and browsers before running them:

```powershell
cd e2e
python -m pip install playwright
python -m playwright install chromium
cd ..
python e2e/journeys/module1_journey.py
python e2e/journeys/module2_journey.py
python e2e/journeys/module5_journey.py
```

The current browser audit uses the explicit Python runtime and writes ignored evidence under `e2e/artifacts/`:

```powershell
$env:BASE = "http://localhost:8080"
python e2e/tools/browser_matrix.py
python e2e/tools/organizer_accessibility_matrix.py
```

`browser_matrix.py` covers scorer, live scoring and public viewer screens across Chromium, Firefox and WebKit at desktop, tablet and mobile sizes. `organizer_accessibility_matrix.py` covers organizer setup, teams, applicants, auction, fixtures and standings at desktop and mobile sizes.

## Rehearsals and simulations

- `journeys/module7_rehearsal.py` runs the staging rehearsal and writes `module7_rehearsal_result.json` beside the script.
- `simulations/run_bbl_ipl_simulation.py` runs the longer demo simulation.
- `tools/active_match_api_prep.py` and `tools/active_match_score_api.py` prepare and score an active match through the API.

These are operational tools rather than CI tests. Run them against a disposable database and never point them at production without explicit approval.

## Output and credentials

Keep generated screenshots, reports, and simulation output under `e2e/artifacts/`. Do not commit passwords, tokens, session cookies, database dumps, or production data.
