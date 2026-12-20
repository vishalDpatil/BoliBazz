# Performance Report

## Verified local metrics

The repository's `AuctionLoad800PlayersIT` passed locally with 800 seeded players:

- auction start: 166 ms
- 48 bids: average 37 ms, maximum 74 ms
- 32 round-one lots: 3.681 s total
- 60 organizer/viewer state reads: 1.005 s total

The app-container restart/recovery check also passed, with both Compose services healthy and the previously created viewer standings endpoint returning HTTP 200 after restart.

Additional bounded probe evidence:

- 50 concurrent viewer standings reads: 50/50 HTTP 200; 720.7 ms wall time, 91.8–540.5 ms request latency.
- 10 simultaneous SSE subscriptions: 10/10 HTTP 200 with `text/event-stream` and initial data received.

These are local single-run indicators, not production capacity guarantees. Larger sustained load, failure-injection recovery, and production infrastructure capacity remain open. Disconnected SSE clients can produce noisy `AsyncRequestNotUsableException`/`HttpMessageNotWritableException` teardown logs even though the suite passes; this is tracked as a reliability follow-up.

