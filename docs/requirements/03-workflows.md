# BoliBazz – Workflows

Version: 1.2 draft for requirements approval (adds sections 10 and 11) · Date: 2026-12-12
The diagrams use Mermaid syntax, which renders in GitHub, VS Code and most Markdown viewers. Rule IDs refer to [02-business-rules.md](02-business-rules.md).

---

## 1. Tournament lifecycle

```mermaid
stateDiagram-v2
    [*] --> Draft
    Draft --> RegistrationOpen: Organizer publishes registration URL
    RegistrationOpen --> PoolFull: Active approved = teams × squad size
    PoolFull --> RegistrationOpen: Approved player withdraws (BR-WDR-01)
    PoolFull --> AuctionRound1: Organizer starts auction (feasibility rechecked, settings lock)
    AuctionRound1 --> AuctionRound2: All sets finished, unsold players remain
    AuctionRound1 --> SquadsFinal: All players sold in Round 1
    AuctionRound2 --> SquadsFinal: Every player assigned (bids or automatic sales)
    SquadsFinal --> InPlay: First toss recorded
    InPlay --> Playoffs: All league results Official (league + playoffs)
    InPlay --> Completed: Final / last league match Official
    Playoffs --> Completed: Final Official
    Completed --> [*]
```

What the organizer sees at each stage is a progress bar with the next valid step, for example "47 of 48 approved – approve 1 more Bowler or All-rounder to start the auction".

## 2. Player lifecycle

```mermaid
stateDiagram-v2
    [*] --> Submitted: Player or helper submits form
    Submitted --> PaymentVerified: Organizer confirms cash (once only)
    PaymentVerified --> Approved: Organizer assigns role (checks BR-APP-02/03)
    PaymentVerified --> Released: Organizer releases unused applicant → refund (BR-FEE-01)
    Approved --> Withdrawn: Before auction → refund by policy
    Approved --> InAuction: Auction starts
    Approved --> ReplacementJoined: Post-auction replacement assigned to a team (BR-WDR-03)
    InAuction --> Sold: Highest valid bid closed
    InAuction --> AutoAssigned: Round 2 automatic sale at applicable price
    Sold --> WithdrawnAfterSale: After auction ends
    AutoAssigned --> WithdrawnAfterSale: After auction ends
    ReplacementJoined --> WithdrawnAfterSale: Later withdrawal
    Released --> [*]
```

Withdrawn and released players don't count toward the approved pool (BR-APP-07), so a post-auction replacement can be approved without breaching the 48-player cap.

## 3. Registration and approval

1. The organizer configures the fee and refund policy and shares the registration URL.
2. A player or helper submits name, contact details and declared skills. The applicant sees "Submitted – pay the organizer ₹300 in cash".
3. The organizer records the cash payment. A second tap shows "Already recorded".
4. The organizer opens the approval screen, which shows declared skills, approved counts by role, remaining places and warnings.
5. The organizer approves with a role and, optionally, a price group (until the auction starts). If it's blocked, the reason and a working alternative are shown, and the applicant stays pending.
6. At 48 of 48, further approvals are blocked; remaining paid applicants form the replacement list.

## 3a. Organizer onboarding and password reset (C-51, C-75)

```mermaid
flowchart LR
    A["Organizer taps 'Forgot password?' on /login"] --> B["Submits username on /forgot-password"]
    B --> C["Generic 202 confirmation (no enumeration)"]
    C --> D["Admin sees pending request on /admin"]
    D --> E["Admin clicks 'Generate reset link'"]
    E --> F["Old sessions end & old tokens invalidated"]
    F --> G["Admin shares 24h one-time URL via WhatsApp"]
    G --> H["Organizer opens /set-password?token=..."]
    H --> I["Sets new password → token marked used"]
    I --> J["Redirected to /login to sign in"]
```

New organizer onboarding reuses the same `/set-password?token=...` mechanism: when the admin creates an organizer on `/admin`, the server returns a one-time `SETUP` link (valid 24 hours) instead of a temporary password.

## 4. Auction flow

```mermaid
flowchart TD
    A[Start auction] --> B{Feasibility check passes?}
    B -- No --> B1[Show reason, e.g. purses can't cover base prices] --> Z[Fix setup or approvals]
    B -- Yes --> C[Round 1: draw random role set]
    C --> D[Draw random player in set]
    D --> E[Organizer enters bids]
    E --> F{Bid valid and feasible?}
    F -- No --> F1[Block with specific reason] --> E
    F -- Yes --> G[Highest bid updated live]
    G --> E
    G --> U[Organizer may undo the latest bid] --> E
    E --> H[Organizer closes player]
    H --> I{Any valid bid?}
    I -- Yes --> J[Sold to highest bidder]
    I -- No --> K[Unsold → Round 2]
    J --> T[Between players: top-up may be activated]
    K --> T
    T --> L{Players left in set?}
    L -- Yes --> D
    L -- No --> M{Sets left?}
    M -- Yes --> C
    M -- No --> N{Unsold players?}
    N -- No --> Q[Squads final]
    N -- Yes --> O[Round 2: reopen only sets with unsold players]
    O --> P[Each pending player gets one opportunity; after each sale, auto-assign any pending player only one team can take; random valid allocation for any players left, recorded]
    P --> Q
```

Top-ups are activated only between players (BR-TOP-06). Each confirmed activation credits every team once, and any previously blocked bid can then be re-entered.

## 5. Match lifecycle

```mermaid
stateDiagram-v2
    [*] --> Scheduled
    Scheduled --> Walkover: Organizer records walkover (before toss)
    Scheduled --> LineupsSet: Organizer selects lineups (bowling pattern checked)
    LineupsSet --> Live: Toss recorded, first ball (one live match per scorer login)
    Live --> CorrectionPending: Scorer proposes correction → play stops
    CorrectionPending --> Live: Organizer approves or rejects → play resumes
    Live --> Suspended: Organizer suspends
    Suspended --> Live: Resume from same ball
    Live --> Abandoned: Organizer abandons (No result)
    Suspended --> Abandoned
    Live --> SuperOver: Tied and Super Over required
    SuperOver --> CorrectionPending: Scorer proposes correction
    SuperOver --> SuperOver: Super Over tied → next Super Over
    SuperOver --> AwaitingConfirmation: Winner decided, scorer submits
    Live --> AwaitingConfirmation: Scorer submits final scorecard
    AwaitingConfirmation --> ReturnedToScorer: Organizer returns with reason
    ReturnedToScorer --> AwaitingConfirmation: Scorer corrects (organizer approves each change) and resubmits
    AwaitingConfirmation --> Official: Organizer approves
    Official --> UnderCorrection: Organizer reopens, or approves a scorer proposal
    UnderCorrection --> Official: Organizer re-approves (bracket protection applies)
    Walkover --> Official: Recording it is the organizer's approval
    Abandoned --> Official: Recording it is the organizer's approval
    Official --> [*]
```

If a correction shows an innings ended by mistake, the match returns to Live and the remaining balls are played (BR-COR-03a).

## 6. Ball entry (scorer or organizer)

1. Before the innings: choose striker, non-striker and bowler. The app blocks a bowler who bowled the previous over or has used up their allowance.
2. For each delivery, tap one main outcome: **1D**, **2D**, **Dot**, **Box Out**, **No-ball**, **Wide** or **Wicket**.
3. Add-ons appear only when allowed: completed runs on a legal ball or no-ball that didn't reach a zone, completed runs on a wide (1D/2D are hidden), 1D/2D on a no-ball, dismissal type and dismissed batter on a wicket. On a no-ball or free hit, only run-out is offered.
4. After a wicket, choose the incoming batter and who is on strike.
5. The score, the over and the free-hit indicator update straight away. Viewers receive the ball within about 3 seconds.
6. If the network fails, the ball is marked "Not saved – retrying" and is never recorded twice. A ball sent from an out-of-date screen or a second device is rejected.
7. End of over: ends change, and the scorer picks the next bowler.

## 7. Corrections

1. At any stage (live, between innings, after submission, after Official), the scorer opens a past ball → "Propose correction". The original entry is filled in; the scorer enters the change and a reason.
2. If the match is live, play stops on the field and new ball entry is blocked for that match only. The scorer sees "Waiting for organizer", the organizer gets an alert, and viewers see the current scorecard marked "Correction under review".
3. The organizer sees the original and the proposed change side by side, with the effect on score, figures, overs and the innings, and approves or rejects.
4. On approval, all later scores, figures and free-hit states are recalculated, keeping the batters and bowlers recorded on later balls. A post-Official approval reopens the result under bracket protection. Play and scoring resume if the match is live.

## 8. Official result and standings

1. The scorer submits the final scorecard → viewers see "Awaiting organizer confirmation".
2. The organizer either approves → the result becomes Official → standings, NRR and progression update; or returns it to the scorer with a reason.
3. When the last league result is Official, playoff fixtures are filled from the final table.
4. If an error is found later, the scorer proposes a correction or the organizer reopens the result. Viewers see "Under correction", and bracket protection (BR-COR-07) applies.

## 9. Withdrawal and replacement after the auction

1. The organizer marks the player Withdrawn and gives a reason.
2. The app lists pending paid applicants whose skills fit the team's role limits, with the allowed role for each.
3. The organizer approves one with that role → they join at the default base price, and the purse history shows the refund and the charge.
4. If none fits or none is available, the team continues with a reduced squad. It still fields the full playing side when it has enough players, and may field playing side − 1 only when it doesn't (BR-WDR-05).

## 10. Auction night outputs

1. Before the auction, the organizer opens the Big screen on the venue TV or projector with the viewer code (BR-DSP-01).
2. As each player is sold, the Big screen shows the banner, and the sold-player share card becomes available to post on WhatsApp (BR-EXP-03).
3. When the auction finishes, the Big screen cycles through the final squads, and the organizer downloads the squads PDF and the Excel workbook (BR-EXP-01/02).
4. After any post-auction replacement, exports are downloaded again with a new "As of" stamp (BR-EXP-05).

## 11. After every Official result

```mermaid
flowchart LR
  A[Organizer approves result] --> B[Result Official]
  B --> C[Standings and NRR recalculated]
  B --> D[Leaderboards recalculated]
  C --> E{At least 50% of league matches Official?}
  E -- No --> F[No outlook yet]
  E -- Yes --> G[Qualification outlook recalculated for every team]
  C --> H{All league results Official?}
  H -- Yes --> I[Playoff fixtures filled]
```

A reopened result follows the same path when it's re-approved (BR-COR-06).

