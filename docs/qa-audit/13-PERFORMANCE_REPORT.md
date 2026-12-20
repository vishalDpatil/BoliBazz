# Performance Report

## Verified local metrics

The repository's `AuctionLoad800PlayersIT` passed locally with 800 seeded players:

- auction start: 166 ms
- 48 bids: average 37 ms, maximum 74 ms
- 32 round-one lots: 3.681 s total
- 60 organizer/viewer state reads: 1.005 s total

The app-container restart/recovery check also passed, with both Compose services healthy and the previously created viewer standings endpoint returning HTTP 200 after restart.

These are local single-run indicators, not production capacity guarantees. Sustained concurrency, SSE fan-out, browser device matrix, and failure-injection recovery remain open.

