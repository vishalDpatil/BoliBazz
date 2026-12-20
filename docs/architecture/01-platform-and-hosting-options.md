# BoliBazz – Platform and Hosting Options (Architecture Proposal)

Version: 0.1 draft for owner review
Date: 2026-12-12
Status: **Proposal – planning only, no code or infrastructure created.** Requirements package v1.2 is still awaiting approval; this paper answers the hosting and cost question early so it can't block Phase 2.
Related: [PRD](../requirements/01-prd.md) · [Decision log](../decision-log.md) · [Competitor review](../research/competitor-review.md)


> **Update 2026-12-13:** the proposals in this document are now decided. P-22 → C-54, P-23 → C-53, P-24 → C-56, P-25 → C-55, P-26 → C-52, P-27 → C-57, P-28 → C-58 (see the decision log). Hosting budget is a hard ₹0 (S-05). Where this document differs from the decision log, the decision log wins.

---

## 1. Constraints this proposal works to

| Constraint | Source |
|-----------|--------|
| Recurring hosting bill **₹0 preferred, hard ceiling ₹100–500 per month including overages**. Temporary sign-up credits don't count towards the ₹0 estimate. | Owner, 2026-12-12 |
| Java Spring Boot is the only fixed technology. React + TypeScript and PostgreSQL are preferences (PRD §6). | Owner, project brief |
| Prefer a single application deployment. | Owner, 2026-12-12 |
| **Spectators must be able to follow the auction and matches from anywhere on the internet**, not just at the venue. | Owner answer, 2026-12-12 (recorded as C-50) |
| Player photos and team logos: Google Drive or the database are both acceptable. | Owner, 2026-12-12 |
| Viewers see a new ball, bid or sale within about 3 s; 300 concurrent viewers per tournament; exactly-once bids, balls, top-ups and payments; daily backups with a tested restore. | PRD §6 |
| MVP scoring assumes a data connection (A-06); offline scoring (R-01) is still an open candidate. | PRD §7, competitor review |

Realistic load for one organizer: 1–2 tournaments at a time, 6–8 teams, 48–64 players, 30–60 people in the auction room, perhaps 50–300 remote viewers on a final. That's small. A single modest server handles it comfortably, so the design question is mostly about **cost traps, sleeping, and data safety**, not scale.

## 2. Recommended technology stack

### 2.1 Frontend: React + TypeScript (Vite), served by Spring Boot

Build the React app with Vite and copy the compiled files into the Spring Boot JAR (`/static`). The result is **one deployable artefact**: one JAR (or one Docker image) serves the PWA, the REST API and the live-update stream from the same address.

That gives you one URL, no CORS setup, cookies that just work, and one thing to deploy and roll back. The PWA (installable app, service worker, offline shell) comes from `vite-plugin-pwa`. Note that a PWA's service worker needs **HTTPS**, which affects the laptop option (§4.2).

I considered server-rendered Thymeleaf + htmx (even simpler, all Java). It struggles with the scorer screen, the big-screen display and the instant "why is this bid blocked" feedback, which all need rich client-side state. React is the better fit, and it's already your stated preference.

### 2.2 Database: PostgreSQL on the same server as the app

Run PostgreSQL 16 next to the Spring Boot app (two containers in one Docker Compose file, or Postgres installed on the VM). Use Flyway for schema migrations.

The auction feasibility check, exactly-once bids and ball entries all depend on proper transactions, row locks and unique constraints (idempotency keys). PostgreSQL does this well. Keeping it on the same machine removes a second vendor, a second free tier to expire, and network latency between app and database.

I don't recommend H2 or SQLite in production. They'd technically allow a single-process app, but backups, concurrent writes and later migration are all weaker, and you'd lose the Postgres preference for little gain.

### 2.3 Images: store them in PostgreSQL, not Google Drive

**Recommendation: store resized photos and logos in the database.** The server crops each upload to a square and re-encodes it to about 256 × 256 WebP (roughly 15–40 KB). A 6 × 8 tournament has 48 photos + 6 logos ≈ **2 MB**. Twenty tournaments come to about 40 MB, which is trivial for Postgres.

You said Drive is acceptable. Here's why I recommend against it for the MVP:

| Concern | Google Drive | In the database |
|--------|--------------|-----------------|
| Setup | Google's own docs say **service accounts have no Drive storage quota and can't own files**. They need a Workspace shared drive (not available on personal @gmail.com accounts) or OAuth as your personal account, with token refresh handled by the app. | Nothing extra |
| Privacy (C-47) | Pending applicants' photos must stay private. Drive "anyone with link" sharing is easy to get wrong; serving private files means the app has to proxy them anyway. | The app's normal permission checks apply |
| Backup and restore | Photos live outside the database backup, so a restore can leave broken links. | One backup file contains everything |
| Laptop / offline mode | Needs internet to load photos | Works on a LAN |
| Isolation and reuse | Extra per-tournament folder rules | Rows already carry `tournament_id` |

Google Drive is still useful in this plan, as a **free off-site place to keep backup files** (§6).

### 2.4 Live updates: Server-Sent Events (SSE) plus a polling fallback

Viewers only *receive* updates. Bids and balls are *sent* by the organizer or scorer as normal HTTPS requests, each carrying an idempotency key so a repeated tap or retry can't create a second bid, ball, sale or top-up credit.

| Approach | Verdict |
|---------|---------|
| **SSE** (`text/event-stream`, Spring `SseEmitter`) | **Recommended.** One-way server-to-browser stream over normal HTTPS. Browsers reconnect automatically and send `Last-Event-ID`, so the server can replay what a viewer missed. Works through Cloudflare and most proxies. Simple to test. |
| WebSocket / STOMP | Two-way, which we don't need for viewers. More moving parts and harder to proxy. Keep it in reserve for future team-owner bidding (R-08). |
| Polling every 3–5 s | Used as the **automatic fallback** if SSE can't connect (some corporate or mobile networks, or a tunnel that doesn't support SSE). |
| Redis or a message broker | Not needed with a single app instance. An in-memory per-tournament event bus is enough. |

Design notes for Phase 2: each tournament gets a monotonically increasing **event sequence number** stored in Postgres with the change itself (bid, sale, ball, correction). Viewers reconnect with their last sequence number and receive the missing events, or a fresh snapshot if they're too far behind. A heartbeat every 20–30 s keeps idle connections alive through proxies. With Java 21 virtual threads, a few thousand open SSE connections are fine on one small server.

## 3. Free-tier terms verified (official sources, checked 2026-12-12)

The table lists what each provider's **current official documentation** says. "Mid-match risk" means something that could stop or slow the app during an auction or match.

| Provider | What's free (official) | Can trigger a charge | Can expire, sleep or stop mid-match |
|---------|------------------------|---------------------|-------------------------------------|
| **Oracle Cloud Always Free** (compute VM) | Arm Ampere A1: **2 OCPUs and 12 GB RAM in total** (the older 4 OCPU / 24 GB figure no longer applies), or two AMD micro VMs with 1 GB each. 200 GB block storage, 5 volume backups, 20 GB Object Storage (50,000 requests/month), **10 TB/month outbound data**. Free "for the life of the account" in your home region. | Only if you **upgrade to Pay As You Go** and then exceed Always Free limits or create resources outside the home region. An unupgraded Free Tier account can't create paid resources. A credit card is required at sign-up for identity checks (temporary authorization holds, no charge). Prepaid, virtual and PIN-only debit cards are refused. The US$300 / 30-day trial credit is excluded from this estimate. | **Idle reclamation:** Oracle may reclaim an instance if, over 7 days, 95th-percentile CPU < 20% **and** network < 20% **and** (A1 only) memory < 20%. **Abandoned accounts:** accounts idle for 30+ days may be suspended. **"Out of host capacity"** when creating A1 VMs in busy regions (creation only, not a running VM). No SLA and community support only. Upgrading can't be reversed. |
| **Render** (free web service + free Postgres) | 750 free instance hours per workspace per month. Free web service, free 1 GB Postgres. | Bandwidth over the monthly included amount is billed **if a card is on file**. Without a card, all free services are suspended for the rest of the month instead. | **Spins down after 15 min without traffic, about 1 min to wake.** May restart at any time. Ephemeral disk. **Free Postgres expires 30 days after creation; deleted after a 14-day grace period; no backups.** If the 750 hours run out, all free services are suspended until next month. |
| **Koyeb** | One free web service (512 MB RAM, 0.1 vCPU, 2 GB SSD) in Frankfurt or Washington DC. Free Postgres limited to **5 active hours** and 1 GB. | A card is required, with a **US$29 pre-authorization hold**. Sign-up defaults to the **Pro plan, charged pro-rata**, so you must downgrade to Starter. No spending limit feature. | Free instance scales to zero when idle (third-party sources say after 1 hour). 0.1 vCPU makes Spring Boot start slowly. Koyeb is being acquired by Mistral AI (2026). |
| **Fly.io** | Free plan: US$1 one-time credit (7 days) without a card; **US$5 of usage per month with a card**. | If usage goes over US$5, the org **moves to Pay As You Go and the whole month is billed from the first cent**. Spring Boot (1 GB machine US$6.70/month) + Managed Postgres Developer (US$4) is already over US$5. India egress is US$0.12/GB. | Without a card, each machine stops after 5 minutes of runtime. |
| **Neon** (Postgres only) | 100 CU-hours per project per month, 1 GB storage per project, 5 GB egress per project, 6-hour restore history, 1 manual snapshot. | No charge on Free. Overage suspends instead of billing. | **Scale-to-zero after 5 min (can't disable).** When CU-hours or egress run out, **compute is suspended until next month** (connections fail). A Spring Boot connection pool that never closes keeps the database awake 24 × 7: 744 h × 0.25 CU = 186 CU-h, which is over the 100 CU-h limit, so it would be suspended mid-month. |
| **Supabase** (Postgres only) | 2 free projects, 500 MB database, 1 GB file storage, 5 GB egress, 200 realtime connections. | No charge on Free. | **Paused after a 7-day period of low activity** (with a warning email a week before). Can be restored within 1 year. |
| **Cloudflare Tunnel** (to publish a laptop) | Named tunnels are available on all plans, including Free. **Quick Tunnels** (`trycloudflare.com`) need no account. | Named tunnel needs a domain on Cloudflare (a domain purchase is a yearly cost). | **Quick Tunnels: no uptime guarantee, max 200 in-flight requests, *no SSE support*, new URL every time.** Either kind stops when the laptop, `cloudflared`, or the venue internet stops. |
| **Google Drive** (backups only in this plan) | 15 GB with a personal Google account | None if you stay within 15 GB | Service accounts can't own files (see §2.3) |

Conclusion from the table: **Render + Neon/Supabase can be made to work but has two or three separate sleep or expiry mechanisms**, any of which can bite on match day. Fly.io and Koyeb carry real charge risk with a card on file. **Oracle Always Free is the only option where one always-on VM, the database and backups all fit at ₹0 with no sleeping**, and its main risks (idle reclamation, account abandonment) are predictable and preventable.

## 4. The two setups compared

### 4.1 Setup A – Public free-tier MVP (recommended)

**What it is:** one Oracle Cloud Always Free Arm VM in the **Mumbai or Hyderabad** home region (pick the region at sign-up; it can't change later). Docker Compose runs three containers: **Caddy** (automatic HTTPS from Let's Encrypt), the **BoliBazz Spring Boot JAR** (React PWA + API + SSE), and **PostgreSQL**. Size the production VM at 1 OCPU / 6 GB and keep the other 1 OCPU / 6 GB free for a staging copy later.

**Who can access it:** anyone on the internet with the right entry point. The organizer logs in. The scorer uses the tournament-scoped login. Players and helpers use the registration URL. Viewers enter the viewer code. A player's family in Pune can watch the 48-player auction live while the room watches the big screen.

**If the internet drops at the venue:** the server keeps running, and remote viewers stay connected but see no new events. Anyone at the venue with mobile data keeps working. The scorer's phone can't save balls until it reconnects; under A-06 it shows "last ball not saved" and retries safely (the idempotency key prevents duplicates). The auction is the same: the organizer can't record a bid until the connection is back. Mitigations: use the scorer's own mobile data rather than venue Wi-Fi, carry a second SIM or hotspot, and consider **R-01 (queue balls on the scorer's phone and sync later)**, which becomes more valuable with this setup. R-01 is still your open decision.

**Where bids and scores are saved:** in PostgreSQL on the VM's block volume in Oracle's Mumbai/Hyderabad data centre, committed the moment the request succeeds. Nightly backups go to Oracle Object Storage and to your Google Drive (§6).

**Monthly cost:** ₹0 recurring. Optional extra: your own domain name (for example `bolibazz.in`) costs a yearly fee that varies by extension and registrar; check the price at purchase. Spread over 12 months it typically fits well inside your ₹100–500 ceiling. Without a domain, a free dynamic-DNS hostname pointing at the VM's public IP also works with Caddy's HTTPS.

**What could trigger a charge, expire, sleep or stop, and the mitigation for each:**

| Risk | Mitigation |
|------|-----------|
| Upgrading to Pay As You Go (for example to escape "out of host capacity") makes charges possible | Stay on Free Tier. If A1 capacity is unavailable, retry another day or availability domain, or temporarily run on the AMD micro VM. Write "never upgrade without a cost review" in the ops checklist. |
| Creating a resource during the 30-day trial that isn't labelled "Always Free-eligible" | It gets reclaimed when the trial ends, but no charge. Only create resources with the Always Free label, and keep A1 usage within 2 OCPU / 12 GB **before** the trial ends (otherwise all A1 instances are disabled). |
| **Idle reclamation** (7 days of < 20% CPU, network and memory) between tournaments | All three must be low, so keep **memory use above 20%**: on a 6 GB VM, the JVM heap (`-Xms1536m`) plus Postgres shared buffers already exceed 1.2 GB. A daily scheduled backup and health check add activity. Monitor with Oracle's free Monitoring/Notifications (email alerts). |
| **Account abandoned after 30 idle days** | Log in to the Oracle console at least monthly (put it in the ops calendar). The nightly backup job also uses the account's Object Storage. |
| OS auto-update reboots the VM mid-match | Enable security updates but **disable automatic reboot**. Reboot manually on a non-match day. |
| Disk fills with logs or old backups | Log rotation, keep 14 daily + 8 weekly backups, and alert at 80% disk. |
| No SLA (Oracle maintenance) | Rare, but possible. Tested restore procedure (§6) and the laptop fallback (§4.3). |
| Card rejected at sign-up | Use a credit card or a debit card that works like a credit card. If none works, use fallback hosting (§5.2). |

### 4.2 Setup B – Match-day laptop over venue Wi-Fi

**What it is:** the same Docker Compose stack running on your laptop. Phones join the same network and open `http://<laptop-IP>:8080`. Remote spectators need a tunnel (Cloudflare Tunnel) to reach the laptop.

**Who can access it:** at the venue, only devices on the same network. Many venue and router Wi-Fi networks use **client isolation**, which blocks phones from reaching the laptop at all, so in practice you'd run your own router or phone hotspot. Windows' built-in Mobile Hotspot allows only a small number of devices, which isn't enough for an auction room of 30–60 people. Remote spectators can follow only through a tunnel: a **Quick Tunnel doesn't support SSE** (viewers fall back to polling), caps at 200 in-flight requests and gives a new URL each time; a **named tunnel** needs a domain on Cloudflare. **The registration URL only works while the laptop is on and connected**, so players can't self-register in the days before the tournament unless the laptop stays online.

**If the internet drops:** everyone on the local network keeps working, including the scorer, the organizer and the big screen, as long as the local Wi-Fi itself stays up. **All remote spectators are cut off** until the internet returns. This is the setup's one real strength.

**Where bids and scores are saved:** in PostgreSQL on the laptop's disk. That's a single point of failure: battery, sleep mode, a Windows Update restart, overheating in the sun, a spilled drink or theft can stop the tournament or lose data since the last backup.

**Other limitations:** on a LAN address without HTTPS, phones show "Not secure", and the PWA can't install or use its service worker. Venue internet upload speed limits how many remote viewers the tunnel can serve. Your laptop has to stay at the venue, plugged in, awake and updated-but-not-restarting for the whole event.

**Monthly cost:** ₹0 with a Quick Tunnel, plus the domain's yearly fee if you use a named tunnel.

### 4.3 Side-by-side

| Question | A – Oracle Always Free (cloud) | B – Laptop at venue |
|---------|-------------------------------|---------------------|
| Who can reach it | Anyone, anywhere, at any time | Local network; remote only through a tunnel while the laptop is on |
| Registration before match day | Works 24 × 7 | Only while the laptop is online |
| Venue internet drops | Remote viewers keep the last state; scorer and organizer pause or retry (R-01 would remove this) | Local play continues; remote viewers cut off |
| Laptop or phone failure | Nothing lost; carry on from another device | Tournament stops; data since the last backup at risk |
| Where data lives | Postgres on the Oracle VM (Mumbai/Hyderabad) | Postgres on the laptop disk |
| HTTPS / installable PWA | Yes | Not on the LAN without extra certificate work |
| Live updates | SSE, polling fallback | SSE on LAN; polling only through a Quick Tunnel |
| Recurring cost | ₹0 (optional domain fee) | ₹0 (optional domain fee) |
| Sleep or expiry traps | Idle reclamation and account inactivity, both preventable | Laptop sleep, updates, battery |
| Fits "spectators anywhere" (C-50) | **Yes** | Partly, and only while the laptop and venue internet are up |

**Fallback that uses both:** keep the laptop able to run the same stack. If the cloud is unreachable on match day, restore the latest tournament backup onto the laptop and continue locally. Afterwards, import the laptop's copy back to the cloud. Only one copy is ever "live", and the hand-over is a deliberate export/import, not two-way sync. I'd treat this as a documented emergency procedure, not an MVP feature.

## 5. Recommendation

### 5.1 Primary: Setup A on Oracle Cloud Always Free

Because spectators must follow from anywhere (C-50) and players register online before match day, the app has to be on the public internet all the time. Oracle Always Free is the only verified option that gives an always-on server with the database and backups at **₹0 recurring**, no sleeping, and enough headroom (12 GB RAM in total, 10 TB/month egress) for hundreds of viewers. A single Docker Compose deployment (Caddy + Spring Boot JAR with React inside + Postgres) matches your "single application" preference and is the same stack you'd run on the laptop for development and emergencies.

Pair it with two requirement-level follow-ups, which I'll raise as separate questions rather than decide here: adopting **R-01** (scorer keeps working through short network drops), and adding an operations checklist item for the Oracle idle and inactivity rules.

### 5.2 Fallback if Oracle sign-up fails: Render free web service + Neon free Postgres

Use this only if Oracle rejects your card or has no capacity for weeks. It stays at ₹0 **with no card on file anywhere**, so overages suspend instead of charging. The catches you'd have to live with: Render sleeps after 15 minutes idle (about 1 minute to wake; open the site 5 minutes before the auction), may restart at any time, and needs a single free service (744 h in a 31-day month just fits in 750 h). On Neon, configure the connection pool to release idle connections (`minimumIdle=0`) so the database can sleep and stays under 100 CU-hours. Never use Render's own free Postgres, because it's **deleted after 30 days + 14 days' grace**.

### 5.3 Not recommended

Fly.io and Koyeb both need a card, and both can bill you (Fly bills the whole month once usage passes US$5; Koyeb defaults new sign-ups to a paid plan). Neither fits a Spring Boot app plus database within the free allowance.

## 6. Free backup and restore

Two levels, both ₹0:

**Whole-database backup (disaster recovery).** A nightly `pg_dump` (compressed custom format, typically a few MB) runs on the VM, plus an **extra dump straight after the auction closes and after each match day**. Copies go to (1) Oracle Object Storage (20 GB Always Free), (2) your personal Google Drive using `rclone` with your own Google login, and (3) optionally your laptop. Keep 14 daily and 8 weekly copies. Restore by recreating the VM or laptop stack, then running `pg_restore`, and the app is back with every tournament.

**Per-tournament export (owner-level backup and moves).** The organizer workspace gets an **"Export tournament"** action that downloads one file (JSON + images, zipped) containing that tournament's settings, teams, players, payments, auction history, fixtures, balls, corrections and results. **"Import tournament"** restores it as a separate tournament without touching any other tournament, which respects tournament isolation (C-01). The same file powers the laptop fallback in §4.3. Because it contains private data (contacts, payments), only the owner can export it, and the file should be stored privately.

**Restore test:** in staging (Phase 4), restore last night's backup to the spare VM and confirm the 48-player auction history, Round 2 automatic sales, a corrected scorecard and the standings match exactly. Repeat before each new tournament season.

## 7. Items for your decision

| ID | Proposal |
|----|---------|
| P-22 | Frontend: React + TypeScript (Vite) PWA, built into the Spring Boot JAR as a single deployable. |
| P-23 | Database: PostgreSQL 16 on the same server as the app; Flyway migrations. |
| P-24 | Images: resized photos and logos stored in PostgreSQL. Google Drive used only as an off-site backup location. |
| P-25 | Live updates: SSE with event sequence numbers and replay on reconnect, automatic polling fallback, idempotency keys on every write. |
| P-26 | Hosting: Oracle Cloud Always Free (Mumbai or Hyderabad), Docker Compose (Caddy + app + Postgres), ₹0 recurring. Render + Neon (no card) as the fallback. Laptop stack as an emergency procedure only. |
| P-27 | Backups: nightly + post-auction + post-match-day `pg_dump` to Oracle Object Storage and Google Drive; per-tournament export/import; restore tested in staging. |

## 8. Sources (official documentation, read 2026-12-12)

- Oracle Cloud – [Always Free Resources](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm) and [Free Tier FAQ](https://www.oracle.com/cloud/free/faq/)
- Render – [Deploy for Free](https://render.com/docs/free)
- Koyeb – [Pricing FAQ](https://www.koyeb.com/docs/faqs/pricing) and [Pricing](https://www.koyeb.com/pricing)
- Fly.io – [Free Plan](https://docs.fly.io/about/free-plan) and [Resource Pricing](https://docs.fly.io/about/pricing)
- Neon – [Plans](https://neon.com/docs/introduction/plans)
- Supabase – [About billing](https://supabase.com/docs/guides/platform/billing-on-supabase) and [Project pausing](https://supabase.com/docs/guides/platform/free-project-pausing)
- Cloudflare – [Cloudflare Tunnel](https://developers.cloudflare.com/tunnel/) and [Quick Tunnels](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/)
- Google Drive API – [Resolve errors (service accounts have no storage quota)](https://developers.google.com/workspace/drive/api/guides/handle-errors) and [Shared drives overview](https://developers.google.com/workspace/drive/api/guides/about-shareddrives)

Not verified from an official source and flagged for re-checking at sign-up: the Koyeb free instance's idle period (third-party sources say 1 hour), domain registration prices, and the exact device limit of Windows Mobile Hotspot.
