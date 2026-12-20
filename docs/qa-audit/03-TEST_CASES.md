# Test Cases

The repository already contains unit, integration and acceptance-style tests under `app/src/test`, plus separate `e2e` and `api-tests` directories. This audit uses those tests as the baseline and will add only evidence/reporting artifacts during the initial audit.

Current executable sample:

| Command | Result |
|---|---|
| `./mvnw -B -pl app '-Dskip.web=true' '-Dtest=RulesValidatorTest,ImpactCalculatorTest,DeliveryOutcomeTest,StandingsEngineTest,QualificationOutlookEngineTest' test` | Passed: 68, failed: 0, errors: 0, skipped: 0 |
| `./mvnw -B verify` | Blocked/fails before Java tests during `npm ci`: npm exit handler error |
| frontend `typecheck`, `lint`, `test` | Blocked: dependencies/tools unavailable in active Node environment |

