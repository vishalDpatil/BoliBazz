# BoliBazz – Competitor review

Version: 1.0 · Date: 2026-12-12 · Status: Research input for Phase 1 (not a requirements change)
Related: [PRD v1.1](../requirements/01-prd.md) · [Decision log](../decision-log.md)

## 1. Method and limits

I reviewed public product pages, store listings and comparison articles in December 2026. I did not install or test the apps, so features are what each vendor claims. Several comparison articles are written by a competing vendor (Cricket Centurion, GullyCrix), so I treat their claims about rivals with caution. Nothing in this document changes a confirmed rule; suggested changes are listed in §6 as candidates for your decision.

## 2. The landscape in one paragraph

The market splits into three groups. **Auction specialists** (CricAuction, CricBattle Auction House, AllAuction, Auction Ace, Duggy, AuctionBall, SquadXPro, CricSmart, Cricket Auction Manager) run the auction night well but stop when the last player is sold. **Scoring and tournament apps** (CricHeroes, STUMPS, CricClubs, CricScorer, BoxCricScore, Cric11, GullyCrix) score matches and keep points tables but have no auction. A few **combined apps** try both: *Cricket Auction & Live Scorer* (Golden Paints, Android, ~1K installs, updated 7 Dec 2026) and *Cricket Centurion* (US-focused). Duggy adds tournament money (fees, kitty, expenses) but not scoring. Nobody we found joins registration fees, approval capacity, a rules-checked auction, box-cricket scoring and an approval-based results flow in one tournament workspace. That is BoliBazz's gap.

## 3. Competitors at a glance

| Product | Type | What stands out | Price signal |
|---|---|---|---|
| CricAuction (cricauction.live) | Auction | Very large user base (claims 168k+ organizers), web viewer link, join by code, YouTube overlay, customisable base price, increments, player limits | Free for 2 teams; ₹2,499 per auction for 6 teams, ₹2,999 for 8 |
| CricBattle Auction House | Auction + events | 200+ configurable rules, multi-screen monitors, OBS overlays, intake form, CricHeroes/CricClubs stats import, squad PDFs, sold-player graphics, blind bidding; also sells auctioneers, kits and venue décor | Not published |
| AllAuction | Auction | Since 2014, LED themes, spin wheel, auto-RTM, **auto player allocation mode** (balanced teams without bidding), PDF/Excel reports, sub-admins | Not published |
| Auction Ace | Auction | Owner bidding consoles, countdown timer, sets, capped/uncapped tags, **increment slabs**, RTM cards, full audit trail, OBS overlays | First auction free up to 80 players |
| Duggy | Auction + club money | Projector screen, remote owner bidding, budgets and squad sizes enforced, unsold re-listed, server-serialised bids, **cash and UPI fee collection with manager review** | First auction free, then pay per event |
| Cricket Auction & Live Scorer (Golden Paints) | Combined | Auction with timer and spin wheel, captains bid from phones, role sets, purse and squad checks, ball-by-ball scorer with **solo batsman rule**, NRR table, Orange/Purple cap and MVP, offline-first | Free app (Play Store) |
| Cricket Centurion | Combined (US) | Scoring, club management, tournaments, auctions, rewards | Free to start |
| CricHeroes | Scoring + tournaments | Market leader (40M+ users), tournament pages, points table and NRR, authorised tournament scorers, undo, wagon wheel, streaming, AI highlights. **No auction.** Needs internet to live-score | Free with ads; Pro plans |
| STUMPS | Scoring + tournaments | CricHeroes-style, all features free, editable points table, keeps scoring through signal drops. Reviewers say post-match scorecard fixes are limited | Free with ads |
| CricClubs | League admin | Deep league management, schedules, standings, LED scoreboard, streaming. No auction | Free; paid packs |
| BoxCricScore / ForthUmpire / Cric11 | Box-cricket scoring | Browser-based box scoring with shared live link; BoxCricScore and Cric11 generate fixtures and tables with custom rules | Free |
| GullyCrix | Casual scoring | 13 house rules (last man standing, single-side batting, one-tip-one-hand, direct out), fully offline, presets. No tournament mode yet | Free, no ads |

## 4. Feature comparison against the BoliBazz design

Legend: ✔ clearly offered · ◐ partial or basic · ✖ not offered or not found · ? not confirmed.

| Capability | BoliBazz (PRD v1.1) | Best auction tools (CricBattle, Auction Ace, CricAuction) | Duggy | Golden Paints combined app | CricHeroes / STUMPS |
|---|---|---|---|---|---|
| Multiple tournaments per organizer, isolated data | ✔ | ✔ | ✔ | ◐ | ✔ |
| Public registration form | ✔ (self or helper) | ✔ intake forms | ✔ | ✖ | ✖ |
| Registration fee tracking | ✔ cash, verified by organizer, refunds | ✖ (CricBattle form only) | ✔ cash and UPI with review | ✖ | ✖ |
| Approval tied to pool capacity (6 × 8 = 48, block the 49th) | ✔ | ✖ | ✖ | ✖ | n/a |
| Role assigned from declared skills | ✔ | ◐ role tags | ◐ | ◐ role categories | n/a |
| Role sets drawn randomly, players random within set | ✔ | ◐ sets in organiser's order | ✖ | ◐ sets plus spin wheel | n/a |
| Price groups overriding a default base price | ✔ | ✔ | ✔ | ✔ | n/a |
| Max-bid / purse reserve check | ✔ **full feasibility across all remaining sets, roles and teams** | ◐ simple reserve: purse − empty slots × base price | ◐ | ◐ budget and squad limit | n/a |
| Role min/max per team | ✔ | ◐ category limits (Auction Ace, CricBattle) | ? | ◐ squad and overseas limits | n/a |
| Explained block reasons | ✔ | ◐ | ? | ✖ | n/a |
| Unsold players | ✔ Round 2, then **guaranteed automatic allocation at base price** | ◐ re-list in later round | ◐ re-list | ◐ re-auction or spin wheel | n/a |
| Every squad full at the end, guaranteed | ✔ | ✖ | ✖ | ✖ | n/a |
| Paid purse top-ups (cash, all teams equally, capped) | ✔ | ✖ | ✖ | ✖ | n/a |
| Undo latest bid | ✔ | ✔ | ? | ✔ | n/a |
| Who enters bids | Organizer only | Organizer **and team owners from their phones** | Owners from phones | Captains from phones | n/a |
| Bid timer | ✖ | ✔ | ? | ✔ | n/a |
| Big-screen / projector display | ◐ viewer portal (not designed for a projector) | ✔ multi-screen, themes | ✔ | ◐ | n/a |
| Streaming overlay (OBS/YouTube) | ✖ | ✔ | ✖ | ✖ | ✔ streaming (CricHeroes) |
| Squad export (PDF/Excel) and sold-player share cards | ✖ | ✔ | ✔ export | ? | n/a |
| Player photos | ? not specified | ✔ | ✔ | ✔ | ✔ |
| Import stats from CricHeroes | ✖ | ✔ (CricBattle, CricSmart, Auction Ace) | ✖ | ✖ | source |
| Fixture generation (round-robin, knockout, playoffs) | ✔ | ✖ | ✖ | ◐ points table only | ✔ |
| Box-cricket scoring: 1D, 2D, Box Out, no 6 | ✔ | n/a | n/a | ✖ standard 0–6 keypad | ✖ standard scoring |
| Free hit, wide + run-out, stumped on wide | ✔ | n/a | n/a | ◐ | ✔ |
| Solo last batter, pairs-only option | ✔ | n/a | n/a | ✔ solo only | ◐ (GullyCrix ✔) |
| Bowling pattern and no consecutive overs enforced | ✔ | n/a | n/a | ? | ◐ |
| Dedicated scorer login per tournament | ✔ | n/a | n/a | ✔ live scorer role | ✔ tournament scorers |
| Corrections | ✔ scorer proposes, organizer approves, audited, play stops | n/a | n/a | ◐ free undo | ◐ undo and edit; STUMPS limited post-match |
| Official result only after organizer approval | ✔ | n/a | n/a | ✖ | ✖ |
| Points table, NRR, tie-breakers, playoff progression | ✔ | n/a | n/a | ✔ | ✔ |
| Leaderboards (top run-scorer, wicket-taker, MVP) | ✖ | n/a | n/a | ✔ | ✔ |
| Player career profiles across tournaments | ✖ | ✖ | ✖ | ✖ | ✔ |
| Offline scoring | ✖ not specified | ✖ | ✖ | ✔ offline-first | ◐ STUMPS tolerates drops; CricHeroes needs internet |
| Viewer access without login | ✔ viewer code | ✔ link or code | ✔ link | ✔ code | ✔ link |
| Private data hidden from viewers | ✔ | ? | ? | ? | ✔ |

## 5. What this tells us

### 5.1 Where BoliBazz is clearly ahead

**Auction correctness.** Every commercial tool and open-source project we found uses some version of "maximum bid = purse − (empty slots × base price)". The more careful ones reserve per role (the open-source *cricket-auction-interface* project reserves the cheapest pending price for each role minimum). None checks whether *every remaining player across all sets* can still be placed in *every team* within purses, exact squad sizes and role limits. In a 6 × 8 auction, the simple rule can let the Bowler set run dry while two teams still need a bowler; BoliBazz blocks that bid and says why.

**Guaranteed completion.** Competitors leave unsold players to a re-auction, a spin wheel or the organizer's judgement. AllAuction offers automatic allocation, but only as a separate "no bidding" mode. BoliBazz is the only design we found that finishes a bidding auction with all 48 players placed, every squad full and every role limit met, using a valid random allocation for the leftovers.

**Paid purse top-ups.** Not found anywhere. This is a BoliBazz-specific rule and a talking point.

**Money and capacity before the auction.** Duggy tracks fees and CricBattle has an intake form, but nobody connects "paid + approved" to the auction pool size, or shows "47 of 48 approved, 2 Bowler places left".

**Box-cricket scoring that matches the box.** Every scoring app uses the standard 0–6 keypad and treats box rules as ordinary cricket (ForthUmpire says so explicitly). 1D/2D zones, Box Out as a dismissal, and the no-ball and free-hit interactions are unique to BoliBazz.

**Trust in results.** CricHeroes and similar apps let the scorer undo or edit freely. BoliBazz's proposal–approval–Official flow, with play stopping during a live correction, is stricter than anything we found and suits tournaments with cash prizes.

### 5.2 Where competitors set expectations we don't meet

1. **Team owners bid from their own phones.** Nearly every auction tool offers this, often as the headline feature. BoliBazz deliberately has the organizer enter all bids (C-04 context). This is the biggest visible difference. It's a defensible choice for a 30–60 person room where bids are called out loud, but organizers comparing tools will ask about it.
2. **Projector / big-screen mode.** All the auction tools have a dedicated display layout (current player, current bid, leading team, every team's purse and squad). Our viewer portal covers the data but isn't designed for a TV.
3. **Shareable outputs.** Squad PDFs or Excel, sold-player graphics and result links with WhatsApp previews are standard. These spread the tournament on WhatsApp for free.
4. **Bid timer.** Common; usually advisory (it doesn't sell automatically).
5. **Player photos** on registration and auction cards.
6. **Leaderboards.** Top run-scorer, top wicket-taker and MVP. Cheap to add because BoliBazz already records every ball.
7. **Offline or patchy-network scoring.** Golden Paints, GullyCrix and CricScorer score fully offline; STUMPS survives drops. A turf scorer losing signal mid-over is a real risk for a PWA.
8. **Increment slabs** (the minimum raise grows as the price climbs, as on IPL broadcasts). Auction Ace and the open-source project offer it; BoliBazz has one fixed increment.
9. **Online fee payments (UPI).** Duggy and several tools take UPI or Razorpay. BoliBazz is cash-only by decision for the MVP.

### 5.3 Market and pricing signals

Auction tools charge roughly ₹1,000–4,000 per auction, with free tiers for very small events (2 teams on CricAuction, 80 players on Auction Ace, first auction on Duggy). Scoring is expected to be free. If BoliBazz is ever offered to other organizers, the auction is the part people already pay for; scoring alone would compete with free CricHeroes and STUMPS.

### 5.4 Ideas from the open-source project worth borrowing in architecture

The *cricket-auction-interface* repository (Next.js and Convex) documents several things our QA list already calls for, which is useful confirmation: one shared bid-validation module used by the console, the display and corrections so the "displayed max" always equals the "enforced max"; idempotency keys on bids and sales so a retried tap never creates a second bid; a purse reconciliation check (spent + remaining = starting purse + top-ups); and a privacy projection that strips phone numbers from every viewer query. We'll reuse these patterns in Phase 2.

## 6. Candidate changes for your decision

**Update 2026-12-12:** the owner adopted R-02, R-03, R-04 and R-05 into the MVP (C-45 to C-48) and added a qualification outlook (C-49). R-01 and R-06 to R-10 remain candidates; R-08, R-09 and R-10 are listed as future scope in the PRD.

| # | Candidate | Suggested placement | Effort | Why |
|---|---|---|---|---|
| R-01 | Scorer keeps working through short network drops (queue balls on the phone, sync when back, never double-record) | MVP | Medium–high | Losing an over's data at the turf breaks trust in the whole scoring module |
| R-02 | Big-screen auction display (TV/projector layout of the viewer portal) | MVP | Low | Every competitor has it; it's what the room watches |
| R-03 | Squad sheet export and a shareable sold-player / final-squads card | MVP | Low | Organizers will post squads on WhatsApp the same night |
| R-04 | Tournament leaderboards (runs, wickets, optional MVP points) | MVP | Low | Data already exists; standard expectation |
| R-05 | Player photo on registration (optional) | MVP | Low | Auction cards look bare without it; needs private-storage rules |
| R-06 | Advisory bid timer (visual only; organizer still closes) | Future | Low | Nice for pace; organizer control stays as designed |
| R-07 | Increment slabs by price band | Future | Low–medium | Adds a rule to the feasibility engine; one fixed increment is fine for local events |
| R-08 | Team-owner bidding from phones (organizer confirms each raise) | Future | High | Biggest competitor gap, but adds owner logins, competing bids and stale-bid handling |
| R-09 | UPI or online fee payments | Future | Medium | Cash-only MVP is confirmed |
| R-10 | Stats import from CricHeroes, streaming overlays, player career profiles | Out of scope for now | High | Ecosystem features where the big apps already win |

## Sources

Vendor pages: [CricAuction](https://www.cricauction.live/) · [CricBattle Auction House](https://www.cricbattle.com/AuctionHouse) · [AllAuction](https://allauction.in/) · [Auction Ace – cricket](https://auction-ace.com/cricket-auction) · [Duggy auctions](https://duggy.app/cricket-auction-app) · [Cricket Auction & Live Scorer (Google Play)](https://play.google.com/store/apps/details?id=cricket.player.auction&hl=en_NZ) · [SquadXPro](https://squadxpro.com/) · [AuctionBall](https://auctionball.com/) · [CricSmart CricHeroes integration](https://cricsmart.in/auction/cricheroes-integration) · [Cricket Auction Manager](https://cricketauctionmanager.com/) · [BoxCricScore](https://boxcricscore.in/) · [Cric11](https://cric11.app/) · [GullyCrix](https://www.gullycrix.com/)

Comparisons and guides (some written by competing vendors): [GullyCrix – best scoring apps 2026](https://www.gullycrix.com/best-cricket-scoring-app) · [Cricket Centurion – scoring apps 2026](https://cricketcenturion.com/blog/best-cricket-scoring-apps-in-2026-complete-comparison-for-us-players-clubs-leagues) · [Waresport – organising a box cricket tournament](https://www.waresport.com/blog/how-to-organize-box-cricket-tournament-2026) · [CricHeroes – tournament formats](https://blog.cricheroes.com/cricket-tournament-formats/) · [CricHeroes FAQ](https://cricheroes.com/faq)

Max-bid logic in open-source projects: [cricket-auction-interface PR #37](https://github.com/Kavil-Jain-514/cricket-auction-interface/pull/37) · [PR #18](https://github.com/Kavil-Jain-514/cricket-auction-interface/pull/18) · [TCL-cricket-auction](https://github.com/hatimm2203-star/TCL-cricket-auction) · [Gaim.zone auction guide](https://www.gaim.zone/guides/ipl-style-player-auction/)
