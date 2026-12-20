# 03 — Backend code map (Java 21, Spring Boot 4.2)

Generated from `app/src/main/java/com/bolibazz`. One section per package; for each type: declaration, purpose (its Javadoc), nested types and public signatures.
Layering: Controller → Service (`@Transactional`) → Repository (`JdbcClient`, explicit SQL). API types are records. Constructor injection only. No Lombok, no JPA.
Pure business rules (no Spring) live in `*/rules/` packages and are unit-tested directly.


## package `com.bolibazz`

### BoliBazzApplication
`public class BoliBazzApplication`

- `public static void main(String[] args)`


## package `com.bolibazz.auction`

### AuctionBidRepository
`public class AuctionBidRepository`

Bids on one lot (LLD §B.2). The current highest bid is the highest-seq ACTIVE bid.

- `public record BidRow(UUID id, UUID tournamentId, UUID lotId, UUID teamId, int amount, int seq, String status, UUID createdBy, Instant createdAt, Instant undoneAt, UUID undoneBy)`
- `public AuctionBidRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID lotId, UUID teamId, int amount, int seq, UUID createdBy)`
- `public List<BidRow> listByLot(UUID tid, UUID lotId)`
- `public Optional<BidRow> highestActive(UUID tid, UUID lotId)`
- `public int maxSeq(UUID tid, UUID lotId)`
- `public void undo(UUID tid, UUID id, UUID undoneBy)`
- `static BidRow map(ResultSet rs, int n) throws SQLException …)`

### AuctionController
`public class AuctionController`

Organizer API for module 3 (LLD §B.5). Ownership is checked in the service on every call.

Mappings: REQUEST "/api/v1/tournaments/{tid}/auction"; POST "/start"; POST "/next"; POST "/lots/{lotId}/bids"; POST "/lots/{lotId}/undo"; POST "/lots/{lotId}/close"; POST "/topups"; POST "/reset"; GET "/history"; GET "/topups"

- `public AuctionController(AuctionService service, TopUpService topUps)`
- `public AuctionStateView get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public AuctionStateView start(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public AuctionStateView next(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestHeader("If-Match") String ifMatch, @RequestHeader("Idempotency-Key") String idempotencyKey)`
- `public ResponseEntity<AuctionStateView> bid(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch, @RequestHeader("Idempotency-Key") String idempotencyKey, @RequestBody AuctionBidRequest body)`
- `public AuctionStateView undo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch)`
- `public AuctionCloseResult close(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch, @RequestHeader("Idempotency-Key") String idempotencyKey)`
- `public AuctionStateView topUp(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestHeader("If-Match") String ifMatch, @RequestHeader("Idempotency-Key") String idempotencyKey, @RequestBody AuctionTopupRequest body)`
- `public ResponseEntity<Void> reset(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) ResetAuctionRequest body)`
- `public List<AuctionEventView> history(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestParam(defaultValue = "0") long afterSeq, @RequestParam(defaultValue = "200") int limit)`
- `public List<AuctionTopupActivationView> topups(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`

### AuctionDtos
`public final class AuctionDtos`

Organizer-facing API records for module 3 (LLD §B.5). Entities never leave the service layer.

- `public record AuctionRoleLimit(int min, int max)`
- `public record AuctionSetProgress(String role, int left, int total)`
- `public record AuctionHighestBid(UUID teamId, String teamName, int amount)`
- `public record AuctionBidView(UUID bidId, UUID teamId, String teamName, int amount, String status, Instant createdAt)`
- `public record AuctionLotView(UUID lotId, UUID applicantId, String name, String photoUrl, String role, String priceGroup, int openingPrice, AuctionHighestBid highestBid, List<AuctionBidView> bids, int nextValidBid)`
- `public record AuctionTeamView(UUID teamId, String name, String logoUrl, int pointsLeft, int filled, int squadSize, Map<String, Integer> roleCounts, Map<String, AuctionRoleLimit> roleLimits, String blockedCode, String blockedMessage)`
- `public record AuctionTopupsView(int used, int max, int pointsPerTeam)`
- `public record AuctionStateView(String status, int round, String currentRole, AuctionSetProgress setProgress, AuctionLotView lot, List<AuctionTeamView> teams, AuctionTopupsView topups, int version)`
- `public record AuctionAutomaticSale(UUID applicantId, String applicantName, UUID teamId, String teamName, int price)`
- `public record AuctionCloseResult(AuctionStateView state, List<AuctionAutomaticSale> automaticSales)`
- `public record AuctionBidResult(boolean blocked, com.bolibazz.shared.Violation violation, AuctionStateView state)`
- `public record AuctionEventView(long seq, String type, Integer round, UUID lotId, UUID applicantId, String applicantName, UUID teamId, String teamName, Integer amount, String reasonCode, String message, String actorType, UUID actorId, Instant at)`
- `public record AuctionTopupActivationView(UUID teamId, String teamName, int seq, int round, int points, int feeInr, Instant activatedAt)`
- `public record AuctionBidRequest(UUID teamId, Integer amount)`
- `public record AuctionTopupRequest(UUID teamId)`
- `public record ResetAuctionRequest(String reason, String confirmText)`

### AuctionEventRepository
`public class AuctionEventRepository`

Append-only auction history (LLD §B.2, BR-AUC-09). seq is allocated under the auction row's lock (P-43).

- `public record EventRow(UUID id, UUID tournamentId, long seq, String type, Integer round, UUID lotId, UUID applicantId, UUID teamId, Integer amount, String reasonCode, String message, boolean isPublic, String actorType, UUID actorId, UUID idempotencyKey, Instant at)`
- `public AuctionEventRepository(JdbcClient jdbc)`
- `public long nextSeq(UUID tid)`
- `public void insert(UUID id, UUID tid, long seq, String type, Integer round, UUID lotId, UUID applicantId, UUID teamId, Integer amount, String reasonCode, String message, boolean isPublic, String actorType, UUID actorId, UUID idempotencyKey)`
- `public boolean existsByIdempotencyKey(UUID tid, UUID key)`
- `public List<EventRow> listAfter(UUID tid, long afterSeq, int limit)`
- `public List<EventRow> listPublicAfter(UUID tid, long afterSeq, int limit)`
- `public long maxSeq(UUID tid)`
- `static EventRow map(ResultSet rs, int n) throws SQLException …)`

### AuctionLotRepository
`public class AuctionLotRepository`

One bidding opportunity for one player in one round (LLD §B.2).

- `public record LotRow(UUID id, UUID tournamentId, UUID applicantId, int round, String role, int openingPrice, String priceGroupName, int drawSeq, String status, Instant closedAt)`
- `public AuctionLotRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID applicantId, int round, String role, int openingPrice, String priceGroupName, int drawSeq)`
- `public Optional<LotRow> find(UUID tid, UUID id)`
- `public Optional<LotRow> findForUpdate(UUID tid, UUID id)`
- `public List<LotRow> listByRound(UUID tid, int round)`
- `public List<LotRow> listByStatus(UUID tid, String status)`
- `public List<LotRow> listByTournament(UUID tid)`
- `public Set<UUID> applicantIdsDrawnInRound(UUID tid, int round)`
- `public int maxDrawSeq(UUID tid, int round)`
- `public void close(UUID tid, UUID id, String status)`
- `static LotRow map(ResultSet rs, int n) throws SQLException …)`

### AuctionRepository
`public class AuctionRepository`

One row per tournament, created at auction start (LLD §B.2).

- `public record AuctionRow(UUID tournamentId, String status, int round, List<String> setOrder, String currentRole, UUID currentLotId, int topupsUsed, Instant startedAt, Instant finishedAt, int version)`
- `public AuctionRepository(JdbcClient jdbc)`
- `public void insert(UUID tid)`
- `public Optional<AuctionRow> find(UUID tid)`
- `public Optional<AuctionRow> findForUpdate(UUID tid)`
- `public void setOrder(UUID tid, List<String> setOrder, String currentRole)`
- `public void openLot(UUID tid, UUID lotId)`
- `public void closeLot(UUID tid)`
- `public void startRound2(UUID tid)`
- `public void finish(UUID tid)`
- `public void resetAuctionData(UUID tid)`
- `public void touch(UUID tid)`
- `public void incrementTopupsUsed(UUID tid)`
- `static AuctionRow map(ResultSet rs, int n) throws SQLException …)`

### AuctionService
`public class AuctionService`

The auction itself: start, draw, bid, undo, close (LLD Â§B.4). Every write follows the fixed sequence in the LLD: lock the tournament and the auction row, check the idempotency key, check If-Match, act, write events, bump the version.

- `public AuctionService(TournamentService tournamentService, TournamentRepository tournaments, RulesRepository rulesRepo, TeamRepository teams, ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots, AuctionBidRepository bids, SquadMemberRepository squadMembers, PurseEntryRepository purseEntries, AuctionEventRepository events, TopupActivationRepository topupActivations, AuctionStateBuilder stateBuilder, MatchRepository matches, MatchLineupRepository lineups, Audit audit, TournamentEventService streamEvents)`
- `public AuctionStateView get(SessionUser user, UUID tid)`
- `public List<AuctionEventView> history(SessionUser user, UUID tid, long afterSeq, int limit)`
- `public List<AuctionTopupActivationView> topups(SessionUser user, UUID tid)`
- `public AuctionStateView start(SessionUser user, UUID tid)`
- `public void resetAuction(SessionUser user, UUID tid, int ifMatchVersion, ResetAuctionRequest body)`
- `public AuctionStateView next(SessionUser user, UUID tid, int ifMatchVersion, UUID idempotencyKey)`
- `public AuctionBidResult bid(SessionUser user, UUID tid, UUID lotId, UUID teamId, int amount, int ifMatchVersion, UUID idempotencyKey)`
- `public AuctionStateView undoLastBid(SessionUser user, UUID tid, UUID lotId, int ifMatchVersion)`
- `public AuctionCloseResult close(SessionUser user, UUID tid, UUID lotId, int ifMatchVersion, UUID idempotencyKey)`
- `static ApiException notStarted()`
- `static ApiException lotNotFound()`

### AuctionStateBuilder
`class AuctionStateBuilder`

Builds the {@link AuctionState} snapshot (LLD Â§B.3) from the database. Shared by {@link AuctionService} (every write re-checks feasibility against the live state) and {@link AuctionViewService} (read model), so both always agree (AGENTS rule 4).


### AuctionViewService
`public class AuctionViewService`

The public (viewer-code) auction and squads views (LLD Â§B.5, P-46): an explicit allow-list, built the same way as {@link ViewerService} - no fee_inr, no applicant IDs, no contact details, no blocked bids.

- `public AuctionViewService(ViewerService viewer, RulesRepository rulesRepo, TeamRepository teams, ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots, AuctionBidRepository bids, AuctionEventRepository events, PurseEntryRepository purseEntries, SquadMemberRepository squadMembers, AuctionStateBuilder stateBuilder, ApplicantService applicantService)`
- `public PublicAuctionView auction(String code, long afterSeq)`
- `public List<PublicSquadView> squads(String code)`
- `public ImageRepository.Image lotPhoto(String code)`

### AuctionViewerController
`public class AuctionViewerController`

Public viewer endpoints for the auction and squads (LLD §B.5), following {@code ViewerController}'s rate-limiting pattern: no session, viewer code only, failed lookups rate-limited per client address.

Mappings: REQUEST "/api/v1/viewer/{code}"; GET "/auction"; GET "/squads"; GET "/auction/lot-photo"

- `public AuctionViewerController(AuctionViewService service, ViewerCodeGuard guard)`
- `public ResponseEntity<PublicAuctionView> auction(@PathVariable String code, @RequestParam(defaultValue = "0") long afterSeq, HttpServletRequest request)`
- `public ResponseEntity<List<PublicSquadView>> squads(@PathVariable String code, HttpServletRequest request)`
- `public ResponseEntity<byte[]> lotPhoto(@PathVariable String code, HttpServletRequest request)`

### PublicAuctionDtos
`public final class PublicAuctionDtos`

Viewer-facing API records for module 3 (LLD §B.5), an explicit allow-list (AGENTS rule 3, P-46): no fee_inr, no applicant IDs, no contact details, no blocked bids.

- `public record PublicAuctionSetProgress(String role, int left, int total)`
- `public record PublicAuctionHighestBid(String teamName, int amount)`
- `public record PublicAuctionBid(String teamName, int amount)`
- `public record PublicAuctionLotView(String name, String photoUrl, String role, String priceGroup, int openingPrice, PublicAuctionHighestBid highestBid)`
- `public record PublicAuctionTeamView(String name, String logoUrl, int pointsLeft, int filled, int squadSize, Map<String, Integer> roleCounts, Map<String, AuctionRoleLimit> roleLimits)`
- `public record PublicAuctionEventView(long seq, String type, String message, String teamName, String applicantName, Integer amount, Instant at)`
- `public record PublicAuctionView(String status, int round, PublicAuctionSetProgress setProgress, PublicAuctionLotView lot, List<PublicAuctionBid> lastBids, List<PublicAuctionTeamView> teams, List<PublicAuctionEventView> events, long latestSeq)`
- `public record PublicSquadMemberView(String name, String role, int price, String acquiredVia, String status, String shareCardPath)`
- `public record PublicSquadView(String teamName, String logoUrl, String teamCardPath, List<PublicSquadMemberView> members)`

### PurseEntryRepository
`public class PurseEntryRepository`

The purse ledger (LLD §B.2, P-48): points left for a team = SUM(points). Nothing stores a running balance.

- `public record EntryRow(UUID id, UUID tournamentId, UUID teamId, String kind, int points, UUID squadMemberId, UUID topupId, Instant at)`
- `public PurseEntryRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID teamId, String kind, int points, UUID squadMemberId, UUID topupId)`
- `public List<EntryRow> listByTeam(UUID tid, UUID teamId)`
- `public List<EntryRow> listByTournament(UUID tid)`
- `public Map<UUID, Integer> pointsLeftByTeam(UUID tid)`
- `static EntryRow map(ResultSet rs, int n) throws SQLException …)`

### SquadController
`public class SquadController`

Organizer API for squads and post-auction withdrawal/replacement (LLD §B.5).

Mappings: REQUEST "/api/v1/tournaments/{tid}/squads"; GET "/teams/{teamId}/purse-history"; POST "/members/{memberId}/withdraw"; GET "/members/{memberId}/replacement-candidates"; POST "/members/{memberId}/replace"

- `public SquadController(SquadService service)`
- `public List<SquadView> squads(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public List<SquadPurseEntryView> purseHistory(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId)`
- `public SquadAlreadyRecorded withdraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID memberId, @RequestBody(required = false) SquadWithdrawRequest body)`
- `public List<SquadReplacementCandidate> replacementCandidates(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID memberId)`
- `public SquadReplaceResult replace(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID memberId, @RequestHeader("Idempotency-Key") String idempotencyKey, @RequestBody SquadReplaceRequest body)`

### SquadDtos
`public final class SquadDtos`

Squad-view API records for module 3 (LLD §B.5).

- `public record SquadMemberView(UUID memberId, UUID applicantId, String name, String role, int price, String acquiredVia, String status, Integer round, UUID replacesMemberId, String jerseySize)`
- `public record SquadView(UUID teamId, String teamName, int pointsStart, int topups, int spent, int refunded, int pointsLeft, List<SquadMemberView> members)`
- `public record SquadPurseEntryView(String kind, int points, Instant at)`
- `public record SquadBlockedRole(String role, String reason)`
- `public record SquadReplacementCandidate(UUID applicantId, String name, boolean declaredBatting, boolean declaredBowling, List<String> allowedRoles, List<SquadBlockedRole> blockedRoles)`
- `public record SquadWithdrawRequest(String reason, Integer refundAmount)`
- `public record SquadReplaceRequest(UUID applicantId, String role)`
- `public record SquadAlreadyRecorded(boolean alreadyRecorded, SquadMemberView member)`
- `public record SquadReplaceResult(boolean alreadyRecorded, SquadView squad)`

### SquadMemberRepository
`public class SquadMemberRepository`

A player's place in a team's squad (LLD §B.2). applicant_id is DB-unique: sold only once (BR-AUC-07/08).

- `public record MemberRow(UUID id, UUID tournamentId, UUID teamId, UUID applicantId, String role, int price, String acquiredVia, Integer round, UUID lotId, String status, Instant acquiredAt, Instant withdrawnAt, String withdrawnReason, UUID replacesMemberId)`
- `public SquadMemberRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID teamId, UUID applicantId, String role, int price, String acquiredVia, Integer round, UUID lotId, UUID replacesMemberId)`
- `public Optional<MemberRow> find(UUID tid, UUID id)`
- `public Optional<MemberRow> findForUpdate(UUID tid, UUID id)`
- `public List<MemberRow> listByTournament(UUID tid)`
- `public List<MemberRow> listByTeam(UUID tid, UUID teamId)`
- `public Set<UUID> applicantIds(UUID tid)`
- `public void withdraw(UUID tid, UUID id, String reason)`
- `public boolean alreadyReplaced(UUID tid, UUID memberId)`
- `static MemberRow map(ResultSet rs, int n) throws SQLException …)`

### SquadService
`public class SquadService`

Squads read model, post-auction withdrawal and replacement (LLD Â§B.4, BR-WDR-02 to 04).

- `public SquadService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams, ApplicantRepository applicants, com.bolibazz.registration.RefundRepository refunds, AuctionRepository auctions, AuctionEventRepository events, SquadMemberRepository squadMembers, PurseEntryRepository purseEntries, Audit audit, TournamentEventService streamEvents)`
- `public List<SquadView> squads(SessionUser user, UUID tid)`
- `public List<SquadPurseEntryView> purseHistory(SessionUser user, UUID tid, UUID teamId)`
- `public SquadAlreadyRecorded withdrawSold(SessionUser user, UUID tid, UUID memberId, String reason, Integer refundAmount)`
- `public List<SquadReplacementCandidate> replacementCandidates(SessionUser user, UUID tid, UUID memberId)`
- `public SquadReplaceResult replace(SessionUser user, UUID tid, UUID memberId, UUID applicantId, String roleRaw, UUID idempotencyKey)`

### TopUpService
`public class TopUpService`

Per-team top-up activation (LLD §B.4, BR-TOP-01 to 06, C-68).

- `public TopUpService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams, AuctionRepository auctions, AuctionEventRepository events, TopupActivationRepository topupActivations, PurseEntryRepository purseEntries, AuctionService auctionService, Audit audit, TournamentEventService streamEvents)`
- `public AuctionStateView activate(SessionUser user, UUID tid, UUID teamId, int ifMatchVersion, UUID idempotencyKey)`

### TopupActivationRepository
`public class TopupActivationRepository`

The per-team top-up cash record (LLD §B.2, C-68), organizer-only (BR-TOP-04).

- `public record TopupRow(UUID id, UUID tournamentId, UUID teamId, int seq, int round, int points, int feeInr, UUID activatedBy, Instant activatedAt)`
- `public TopupActivationRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID teamId, int seq, int round, int points, int feeInr, UUID activatedBy)`
- `public List<TopupRow> list(UUID tid)`
- `static TopupRow map(ResultSet rs, int n) throws SQLException …)`


## package `com.bolibazz.auction.rules`

### AllocationSolver
`public final class AllocationSolver`

BR-AUC-05 / BR-RND-04,05,07 / BR-APP-05: the exact (not heuristic) allocation-feasibility search (LLD Â§B.3). Whether every remaining player can be assigned so every team ends with exactly squadSize players, every role count lands within [min, max], and no team's cost exceeds its points left.

- `public record Feasibility(boolean ok, Violation violation)`
- `public static final class SolverBudgetExceeded extends RuntimeException`
- `private AllocationSolver()`
- `public static Feasibility feasible()`
- `public static Feasibility blocked(String code, String message)`
- `public SolverBudgetExceeded()`
- `void tick()`
- `private record ClassInfo(Role role, int price, List<UUID> ids)`
- `public static Feasibility check(AuctionState s)`
- `public static Feasibility checkAssignment(AuctionState s, UUID applicantId, UUID teamId, int price)`
- `public static List<UUID> teamsThatCanTake(AuctionState s, UUID applicantId)`
- `public static Optional<Map<UUID, UUID>> randomAllocation(AuctionState s, RandomGenerator rng)`
- `private static Map<UUID, UUID> resultOf(List<ClassInfo> classes, Map<UUID, int[]> perTeamTake, RandomGenerator rng)`
- `private static boolean couldTakeAlone(TeamState t, Remaining p, Limits limits)`
- `private static String namedReason(Remaining p)`
- `private static String fmt(long n)`
- `private static String plural(Role role)`
- `private static List<ClassInfo> classesOf(List<Remaining> remaining)`
- `private static boolean exists(List<TeamState> order, int idx, int[] avail, List<ClassInfo> classes, Limits limits, Budget budget, Map<String, Boolean> memo)`
- `private static boolean fillTeam(TeamState team, Limits limits, List<ClassInfo> classes, int[] avail, int classIdx, int placesLeft, int cost, RoleCounts added, int[] take, List<TeamState> order, int teamIdx, Budget budget, Map<String, Boolean> memo)`
- `private static boolean randomFill(List<TeamState> remainingTeams, int[] avail, List<ClassInfo> classes, Limits limits, RandomGenerator rng, Budget budget, Map<UUID, int[]> perTeamTake)`
- `private static void collectCombos(TeamState team, Limits limits, List<ClassInfo> classes, int[] avail, int classIdx, int placesLeft, int cost, RoleCounts added, int[] take, List<int[]> out, Budget budget)`
- `private static boolean withinRoleLimits(TeamState team, Limits limits, RoleCounts added)`
- `private static RoleCounts plusN(RoleCounts base, Role role, int n)`
- `private static boolean allZero(int[] avail)`
- `private static <T> void shuffle(List<T> list, RandomGenerator rng)`

### AuctionDraw
`public final class AuctionDraw`

BR-RND-01: random set draw, then random player draw within the set.

- `private AuctionDraw()`
- `public static Role nextSet(List<Role> remainingRolesWithPlayers, RandomGenerator rng)`
- `public static Remaining nextPlayer(List<Remaining> playersInSet, RandomGenerator rng)`

### AuctionState
`public record AuctionState(Limits limits, List<TeamState> teams, List<Remaining> remaining)`

A snapshot of the auction the service builds from the database (LLD Â§B.3). Pure data, reusing {@code PoolFeasibilityChecker}'s {@code Role}, {@code RoleCounts} and {@code Limits} unchanged.

- `public record TeamState(UUID id, String name, int pointsLeft, RoleCounts counts)`
- `public record Remaining(UUID applicantId, String name, Role role, int price, String groupName)`
- `public AuctionState with(UUID applicantId, UUID teamId, int price)`

### BidRules
`public final class BidRules`

BR-AUC-02,03,04: per-bid local checks (LLD Â§B.3). Each returns the first violation, if any.

- `private BidRules()`
- `public static Optional<Violation> minimum(int amount, int openingPrice, Integer currentHighestOrNull, int increment)`
- `public static Optional<Violation> teamFit(TeamState team, Role role, int amount, Limits limits)`
- `private static String plural(Role role)`


## package `com.bolibazz.export`

### AuctionWorkbookExporter
`final class AuctionWorkbookExporter`

Renders organizer-only Excel workbook (BR-EXP-02 / 04 / 05, AC-EXP-02).


### ExportController
`public class ExportController`

Organizer endpoints for PDF squads, Excel workbook, and PNG share cards (BR-EXP-01 to 05).

Mappings: REQUEST "/api/v1/tournaments/{tid}/exports"; GET "/squads.pdf"; GET "/workbook.xlsx"; GET "/jersey-orders.xlsx"; GET "/cards/players/{squadMemberId}.png"; GET "/cards/teams/{teamId}.png"

- `public ExportController(TournamentService tournaments, ExportService exports)`
- `public ResponseEntity<byte[]> squadsPdf(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public ResponseEntity<byte[]> workbook(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public ResponseEntity<byte[]> jerseyOrders(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public ResponseEntity<byte[]> playerCard(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID squadMemberId)`
- `public ResponseEntity<byte[]> teamCard(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId)`

### ExportLabels
`final class ExportLabels`

Shared formatting helpers for export renderers.

- `static String initials(String name)`
- `static String roleLabel(String role)`
- `static String acquiredLabel(String via)`

### ExportService
`public class ExportService`

Team-wise squads PDF, organizer-only Excel workbook, sold-player share cards, and team squad cards (BR-EXP-01 to 06, C-46, P-16, E-47, E-48). Never includes contact details, fees, refunds, pending applicants, or top-up INR cash amounts (BR-EXP-04, AC-EXP-04).

- `public ExportService(TournamentRepository tournaments, RulesRepository rulesRepo, TeamRepository teams, ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots, SquadMemberRepository squadMembers, PurseEntryRepository purseEntries, SquadPdfExporter pdfExporter, AuctionWorkbookExporter workbookExporter, ShareCardRenderer cardRenderer)`
- `public byte[] squadsPdf(UUID tid)`
- `public byte[] auctionWorkbook(UUID tid)`
- `public byte[] jerseyOrdersWorkbook(UUID tid)`
- `public byte[] playerShareCard(UUID tid, UUID squadMemberId)`
- `public byte[] teamCard(UUID tid, UUID teamId)`
- `public byte[] teamCardByPosition(UUID tid, int position)`

### PublicExportController
`public class PublicExportController`

Public viewer export endpoints (P-16, BR-EXP-06): squads PDF and share cards only. The Excel workbook stays organizer-only and is deliberately omitted here.

Mappings: REQUEST "/api/v1/viewer/{code}/exports"; GET "/squads.pdf"; GET "/cards/players/{squadMemberId}.png"; GET "/cards/teams/{position}.png"

- `public PublicExportController(ViewerCodeGuard guard, ExportService exports)`
- `public ResponseEntity<byte[]> squadsPdf(@PathVariable String code, HttpServletRequest request)`
- `public ResponseEntity<byte[]> playerCard(@PathVariable String code, @PathVariable UUID squadMemberId, HttpServletRequest request)`
- `public ResponseEntity<byte[]> teamCard(@PathVariable String code, @PathVariable int position, HttpServletRequest request)`

### ShareCardRenderer
`final class ShareCardRenderer`

Renders sold-player and team-squad PNG share cards (BR-EXP-03 / 05 / 06, E-47).


### SquadPdfExporter
`final class SquadPdfExporter`

Renders team-wise squads PDF (BR-EXP-01 / 05 / 06, E-48).



## package `com.bolibazz.fixtures`

### FixtureController
`public class FixtureController`

Organizer API for fixtures and lineups (LLD §B.5). Ownership is checked in the service on every call.

Mappings: REQUEST "/api/v1/tournaments/{tid}/fixtures"; POST "/regenerate"; PATCH "/{matchId}"; POST "/{matchId}/walkover"; GET "/{matchId}/lineups/{teamId}/eligible-players"; POST "/{matchId}/lineups/{teamId}"

- `public FixtureController(FixtureService fixtures, LineupService lineups)`
- `public List<MatchView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public RegenerateResult regenerate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public MatchView updateSchedule(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) MatchScheduleRequest body)`
- `public MatchView walkover(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) WalkoverRequest body)`
- `public List<EligiblePlayerView> eligiblePlayers(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @PathVariable UUID teamId)`
- `public LineupSubmitResult submitLineup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @PathVariable UUID teamId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) LineupSubmitRequest body)`

### FixtureDtos
`public final class FixtureDtos`

Organizer-facing API records for module 4 (LLD §B.5). Entities never leave the service layer.

- `public record MatchTeamRef(UUID teamId, String name)`
- `public record MatchView(UUID id, String stage, Integer round, String slotLabel, MatchTeamRef homeTeam, String homePlaceholder, MatchTeamRef awayTeam, String awayPlaceholder, boolean bye, LocalDate date, LocalTime time, String court, String status, MatchTeamRef winnerTeam, String walkoverReason, MatchTeamRef repeatBowlerTeam, int version)`
- `public record RegenerateResult(List<MatchView> matches, int added, int removed)`
- `public record MatchScheduleRequest(LocalDate date, LocalTime time, String court)`
- `public record WalkoverRequest(UUID presentTeamId, String reason)`
- `public record EligiblePlayerView(UUID squadMemberId, String name, String role, String photoUrl)`
- `public record LineupSubmitRequest(List<UUID> squadMemberIds)`
- `public record LineupSubmitResult(MatchView match, int accepted, int requiredSize, boolean repeatBowlerNeeded)`

### FixtureService
`public class FixtureService`

Fixture generation, editing and walkover (LLD §B.4).

- `public FixtureService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams, MatchRepository matches, MatchLineupRepository lineups, Audit audit)`
- `public List<MatchView> list(SessionUser user, UUID tid)`
- `public List<MatchView> listForTournament(UUID tid)`
- `public RegenerateResult regenerate(SessionUser user, UUID tid)`
- `public MatchView updateSchedule(SessionUser user, UUID tid, UUID matchId, MatchScheduleRequest body, int expectedVersion)`
- `public MatchView recordWalkover(SessionUser user, UUID tid, UUID matchId, WalkoverRequest body, int expectedVersion)`
- `public MatchView walkoverFromScoring(UUID tid, UUID matchId, UUID presentTeamId, String reason)`
- `public void advanceWinner(UUID tid, UUID matchId, UUID winnerTeamId)`
- `public void replaceWinner(UUID tid, UUID matchId, UUID newWinnerTeamId)`
- `public void fillPlaceholder(UUID tid, UUID matchId, UUID teamId)`
- `static ApiException matchNotFound()`

### FixtureViewService
`public class FixtureViewService`

Public fixture list by viewer code (LLD §B.4/B.5): same shape as the organizer view, allow-listed.

- `public FixtureViewService(ViewerService viewerService, TeamRepository teams, MatchRepository matches)`
- `public PublicFixturesView fixtures(String code)`

### FixtureViewerController
`public class FixtureViewerController`

Public viewer endpoint for fixtures (LLD §B.5), following {@code AuctionViewerController}'s pattern.

Mappings: REQUEST "/api/v1/viewer/{code}"; GET "/fixtures"

- `public FixtureViewerController(FixtureViewService service, ViewerCodeGuard guard)`
- `public ResponseEntity<PublicFixturesView> fixtures(@PathVariable String code, HttpServletRequest request)`

### LineupService
`public class LineupService`

Lineup selection, headcount and bowling-pattern feasibility (LLD §B.4, BR-MAT-01/05/05a, BR-WDR-05/07).

- `public LineupService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams, MatchRepository matches, MatchLineupRepository lineups, SquadMemberRepository squadMembers, ApplicantRepository applicants, FixtureService fixtureService, Audit audit)`
- `public List<EligiblePlayerView> eligiblePlayers(SessionUser user, UUID tid, UUID matchId, UUID teamId)`
- `public LineupSubmitResult submit(SessionUser user, UUID tid, UUID matchId, UUID teamId, List<UUID> squadMemberIds, int expectedVersion)`

### MatchLineupRepository
`public class MatchLineupRepository`

`match_lineup` rows: a team's playing side for a fixture (LLD §B.2).

- `public record LineupRow(UUID id, UUID tournamentId, UUID matchId, UUID teamId, UUID squadMemberId, Instant submittedAt)`
- `public MatchLineupRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID matchId, UUID teamId, UUID squadMemberId)`
- `public List<LineupRow> byMatch(UUID tid, UUID matchId)`
- `public List<LineupRow> byMatchAndTeam(UUID tid, UUID matchId, UUID teamId)`
- `public void deleteForTeam(UUID tid, UUID matchId, UUID teamId)`
- `public boolean existsForTournament(UUID tid)`
- `static LineupRow map(ResultSet rs, int n) throws SQLException …)`

### MatchRepository
`public class MatchRepository`

`match` rows: one per fixture, covering league, knockout and playoff stages alike (LLD §B.2, P-52).

- `public record MatchRow(UUID id, UUID tournamentId, String stage, Integer roundRobinRound, Integer knockoutRound, String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder, String awayPlaceholder, boolean bye, LocalDate scheduledDate, LocalTime scheduledTime, String court, String status, UUID winnerTeamId, String walkoverReason, UUID repeatBowlerTeamId, Instant lineupLockedAt, int version)`
- `public MatchRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, String stage, Integer roundRobinRound, Integer knockoutRound, String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder, String awayPlaceholder, boolean bye)`
- `public Optional<MatchRow> find(UUID tid, UUID id)`
- `public Optional<MatchRow> findForUpdate(UUID tid, UUID id)`
- `public List<MatchRow> list(UUID tid)`
- `public boolean anyNonScheduled(UUID tid)`
- `public int deleteScheduled(UUID tid)`
- `public boolean updateSchedule(UUID tid, UUID id, LocalDate date, LocalTime time, String court, int expectedVersion)`
- `public boolean recordWalkover(UUID tid, UUID id, String status, UUID winnerTeamId, String reason, int expectedVersion)`
- `public boolean writeHomeWinner(UUID tid, UUID id, UUID winnerTeamId)`
- `public boolean writeAwayWinner(UUID tid, UUID id, UUID winnerTeamId)`
- `public List<MatchRow> findByPlaceholder(UUID tid, String placeholderText)`
- `public boolean setLineupLocked(UUID tid, UUID id)`
- `public void setRepeatBowlerTeam(UUID tid, UUID id, UUID teamId)`
- `static MatchRow map(ResultSet rs, int n) throws SQLException …)`

### PublicFixtureDtos
`public final class PublicFixtureDtos`

Viewer-facing API records for module 4 (LLD §B.5), an explicit allow-list (AGENTS rule 3): schedule, pairing or placeholder, court, status - no squad member IDs, no organizer-only fields.

- `public record PublicMatchTeamRef(String name)`
- `public record PublicMatchView(UUID id, String stage, Integer round, String slotLabel, PublicMatchTeamRef homeTeam, String homePlaceholder, PublicMatchTeamRef awayTeam, String awayPlaceholder, boolean bye, LocalDate date, LocalTime time, String court, String status, PublicMatchTeamRef winnerTeam, String walkoverReason, boolean lineupSet)`
- `public record PublicFixturesView(List<PublicMatchView> matches)`


## package `com.bolibazz.fixtures.rules`

### BowlingPatternChecker
`public final class BowlingPatternChecker`

Bowling-pattern feasibility at lineup submission (BR-MAT-05, new BR-MAT-05a / C-69, LLD §B.3, P-54). A pure function of lineup size and the tournament's pattern fields - no SQL. Preview and save call the same method (AGENTS rule 4).

- `public enum Outcome`
- `public record Result(Outcome outcome, String reason)`
- `private BowlingPatternChecker()`
- `public boolean blocked()`
- `public boolean needsRepeatBowler()`
- `public static Result check(int lineupSize, int oversPerSide, BowlingPatternType patternType, List<Integer> customPattern)`

### KnockoutBracketGenerator
`public final class KnockoutBracketGenerator`

Knockout-only bracket: recorded random draw, byes to one team per round when the remaining count is odd, full bracket fixed at setup (BR-FIX-01/05, C-23, C-24, LLD §B.3). A later round's teams aren't known until module 5 decides a winner, so those slots carry a placeholder label instead of a team ID (P-53).

- `public record Slot(int round, String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder, String awayPlaceholder, boolean bye)`
- `public record Bracket(List<Slot> slots)`
- `private KnockoutBracketGenerator()`
- `private record Feeder(UUID teamId, String placeholder)`
- `static Feeder team(UUID id)`
- `static Feeder placeholder(String text)`
- `public static Bracket draw(List<UUID> teamIds, RandomGenerator rng)`
- `private static void shuffle(List<UUID> list, RandomGenerator rng)`

### LineupHeadcountChecker
`public final class LineupHeadcountChecker`

Headcount rules for a lineup (BR-WDR-05/07, AC-MAT-01, AC-WDR-04/05/07, LLD §B.3): full playing side when enough players are available; one short accepted only when short by exactly one; anything short of that is a walkover (the team is too depleted to field a side).

- `public enum Outcome`
- `public record Result(Outcome outcome, int requiredSize, String reason)`
- `private LineupHeadcountChecker()`
- `public boolean walkoverRequired()`
- `public static Result check(int available, int required)`

### PlayoffShapeGenerator
`public final class PlayoffShapeGenerator`

Fixed placeholder structure for a league-plus-playoffs format (BR-FIX-03, LLD §B.3). Deterministic per format: no randomness, no real team IDs (filling placeholders from the final table is deferred, P-49).

- `public record PlaceholderSlot(String slotLabel, String homePlaceholder, String awayPlaceholder)`
- `public record Result(List<PlaceholderSlot> slots, Violation violation)`
- `private PlayoffShapeGenerator()`
- `public boolean valid()`
- `public static Result shape(PlayoffFormat format, int teamCount)`
- `private static Optional<Violation> minimumTeams(PlayoffFormat format, int teamCount)`

### RoundRobinGenerator
`public final class RoundRobinGenerator`

League fixtures via the circle method (BR-FIX-02, LLD §B.3). Pure Java, no Spring, no SQL.

- `public record Pairing(int round, UUID homeTeamId, UUID awayTeamId)`
- `private RoundRobinGenerator()`
- `public static List<Pairing> singleRoundRobin(List<UUID> teamIds)`
- `public static List<Pairing> doubleRoundRobin(List<UUID> teamIds)`


## package `com.bolibazz.identity`

### AccountStateFilter
`public class AccountStateFilter extends OncePerRequestFilter`

Re-checks the signed-in account against the database on every API request: a password reset, password change or disable (credential_version bump) ends old sessions at once (AC-ACC-10), and a temporary password blocks everything except changing it (403 PASSWORD_CHANGE_REQUIRED).

- `public AccountStateFilter(UserRepository users, ScorerRepository scorers, ProblemWriter problems)`
- `protected boolean shouldNotFilter(HttpServletRequest request)`
- `protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException …)`

### AdminBootstrap
`public class AdminBootstrap implements ApplicationRunner`

Creates the platform admin on first start from BOLIBAZZ_ADMIN_USERNAME / BOLIBAZZ_ADMIN_INITIAL_PASSWORD.

- `public AdminBootstrap(AuthService auth, @Value("$ …)`
- `public void run(ApplicationArguments args)`

### AdminController
`public class AdminController`

Platform admin only (enforced in SecurityConfig): invite-only organizer accounts (C-51).

Mappings: REQUEST "/api/v1/admin/organizers"; POST "/{id}/disable"; POST "/{id}/enable"; POST "/{id}/reset-password"

- `public record CreateOrganizerRequest(String username, String displayName, String phone)`
- `public AdminController(AuthService auth, UserRepository users)`
- `public List<UserRepository.OrganizerRow> list()`
- `public AuthService.CreatedAccount create(@AuthenticationPrincipal SessionUser admin, @RequestBody CreateOrganizerRequest body)`
- `public org.springframework.http.ResponseEntity<Void> disable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id)`
- `public org.springframework.http.ResponseEntity<Void> enable(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id)`
- `public AuthService.CreatedAccount reset(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID id)`

### AuthController
`public class AuthController`

Mappings: REQUEST "/api/v1/auth"; POST "/login"; POST "/scorer/login"; POST "/logout"; GET "/me"; POST "/change-password"

- `public record LoginRequest(String username, String password)`
- `public record ChangePasswordRequest(String currentPassword, String newPassword)`
- `public record Me(UUID id, String username, String displayName, List<String> roles, boolean mustChangePassword, UUID tournamentId)`
- `public record ScorerLoginResponse(UUID tournamentId, String tournamentName, boolean mustChangePassword)`
- `public record LoginResponse(Me user, boolean mustChangePassword)`
- `public AuthController(AuthService auth, UserRepository users, SecurityContextRepository contexts, @Qualifier("signInLimiter") FailureRateLimiter signInLimiter, ScorerService scorers, ScorerRepository scorerRows)`
- `public LoginResponse login(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response)`
- `public ScorerLoginResponse scorerLogin(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response)`
- `public ResponseEntity<Void> logout(HttpServletRequest request)`
- `public Me me(@AuthenticationPrincipal Object principal, HttpServletRequest request)`
- `public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Object principal, @RequestBody ChangePasswordRequest body, HttpServletRequest request, HttpServletResponse response)`
- `static Me toMe(UserAccount a)`

### AuthService
`public class AuthService`

- `public record CreatedAccount(UUID id, String username, String temporaryPassword)`
- `public AuthService(UserRepository users, PasswordEncoder encoder, Audit audit, PasswordCheck passwords)`
- `public UserAccount authenticate(String username, String password, String client)`
- `public int changePassword(UUID userId, String currentPassword, String newPassword)`
- `public CreatedAccount createOrganizer(UUID adminId, String username, String displayName, String phone)`
- `public CreatedAccount resetPassword(UUID adminId, UUID organizerId)`
- `public void setOrganizerStatus(UUID adminId, UUID organizerId, boolean active)`
- `public boolean bootstrapAdmin(String username, String initialPassword)`

### PasswordCheck
`public class PasswordCheck`

Password check with lock-out per device (C-65): 5 wrong passwords for one username from one client address lock that pair for 15 minutes. The real user on another phone or network still signs in. Unknown usernames are counted the same way, so the answers never reveal which usernames exist. shortcut: counters live in memory, so a restart clears them; fine for one server (C-52), move to the database if the app ever runs on more than one server.

- `public PasswordCheck(PasswordEncoder encoder, Clock clock)`
- `public void verify(String device, String password, String hash)`
- `public static ApiException badCredentials()`

### Passwords
`public final class Passwords`

Password policy (LLD §2): at least 10 characters, no forced symbols, not a common password.

- `public static Optional<Violation> check(String password, String username)`
- `public static String temporary()`

### ScorerUser
`public record ScorerUser(UUID id, UUID tournamentId, String username, int credentialVersion)`

A scorer session: one tournament only (BR-ACC-03). Checked against the database on every request.

- `public String getName()`

### SessionUser
`public record SessionUser(UUID id, String username, boolean platformAdmin, int credentialVersion)`

What the server keeps in the session for a signed-in account. Checked against the database on every request.

- `public String getName()`

### UserAccount
`public record UserAccount(UUID id, String username, String displayName, String phone, String passwordHash,`


### UserRepository
`public class UserRepository`

- `public record OrganizerRow(UUID id, String username, String displayName, String status, boolean platformAdmin, Instant lastSignInAt, int tournaments)`
- `public UserRepository(JdbcClient jdbc)`
- `public Optional<UserAccount> findByUsername(String username)`
- `public Optional<UserAccount> findById(UUID id)`
- `public boolean anyPlatformAdmin()`
- `public void insert(UUID id, String username, String displayName, String phone, String hash, boolean admin)`
- `public void recordSignIn(UUID id)`
- `public int changePassword(UUID id, String hash, boolean mustChange)`
- `public void setStatus(UUID id, String status)`
- `public List<OrganizerRow> listOrganizers()`
- `public java.util.Map<UUID, String> usernamesById()`
- `static UserAccount map(ResultSet rs, int n) throws SQLException …)`
- `static Instant instant(ResultSet rs, String col) throws SQLException …)`


## package `com.bolibazz.registration`

### ApplicantController
`public class ApplicantController`

Organizer API for module 2 (LLD 07 §6). Ownership is checked in the service on every call.

Mappings: REQUEST "/api/v1/tournaments/{tid}/applicants"; GET "/{id}"; PATCH "/{id}"; PUT value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE; DELETE "/{id}/photo"; GET "/{id}/photo"; POST "/{id}/verify-payment"; POST "/{id}/approve"; PATCH "/{id}/price-group"; POST "/{id}/reject"; POST "/{id}/release"; POST "/{id}/withdraw"; GET "/pool"; GET "/replacement-list"; GET "/refunds"; POST "/bulk-approve"

- `public ApplicantController(ApplicantService service)`
- `public List<ApplicantView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestParam(required = false) List<String> status)`
- `public ApplicantView get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id)`
- `public ApplicantView update(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestHeader("If-Match") String ifMatch, @RequestBody UpdateApplicantRequest body)`
- `public ApplicantView setPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestParam("file") MultipartFile file) throws IOException …)`
- `public ApplicantView removePhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id)`
- `public ResponseEntity<byte[]> photo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id)`
- `public AlreadyRecorded verifyPayment(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id)`
- `public ApplicantView approve(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestBody ApproveRequest body)`
- `public ApplicantView priceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestHeader("If-Match") String ifMatch, @RequestBody SetPriceGroupRequest body)`
- `public AlreadyRecorded reject(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestBody(required = false) CloseRequest body)`
- `public AlreadyRecorded release(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestBody(required = false) RefundRequest body)`
- `public AlreadyRecorded withdraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id, @RequestBody(required = false) RefundRequest body)`
- `public PoolFeasibilityChecker.PoolStatus pool(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public List<ReplacementCandidate> replacementList(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public List<RefundView> refunds(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public BulkApproveResult bulkApprove(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`

### ApplicantDtos
`public final class ApplicantDtos`

API records for module 2 (LLD 07 §5, §6). Entities never leave the service layer.

- `public record RegistrationInfo(String tournamentName, int registrationFeeInr, boolean photoRequired)`
- `public record RegisterResult(UUID applicantId, String message)`
- `public record ApplicantView(UUID id, String name, String phone, boolean declaredBatting, boolean declaredBowling, String submittedBy, String status, String photoUrl, String approvedRole, UUID priceGroupId, String closedReason, Instant createdAt, int version, String jerseySize)`
- `public record BulkApproveResult(int verifiedCount, int approvedCount, int skippedCount)`
- `public record UpdateApplicantRequest(String name, String phone, Boolean declaredBatting, Boolean declaredBowling, String jerseySize)`
- `public record ApproveRequest(String role, UUID priceGroupId)`
- `public record SetPriceGroupRequest(UUID priceGroupId)`
- `public record CloseRequest(String reason)`
- `public record RefundRequest(Integer refundAmount, String reason)`
- `public record AlreadyRecorded(boolean alreadyRecorded, ApplicantView applicant)`
- `public record ReplacementCandidate(UUID id, String name, boolean declaredBatting, boolean declaredBowling, List<String> eligibleRoles)`
- `public record RefundView(UUID id, UUID applicantId, String applicantName, String reasonCode, int proposedAmount, int recordedAmount, String reasonText, Instant recordedAt)`

### ApplicantRepository
`public class ApplicantRepository`

Applications, one row per lifecycle (LLD 07 §3.1). Every method takes the tournament ID (BR-ACC-02).

- `public record ApplicantRow(UUID id, UUID tournamentId, String name, String phone, boolean declaredBatting, boolean declaredBowling, String submittedBy, UUID photoImageId, String status, Instant paymentVerifiedAt, UUID paymentVerifiedBy, String approvedRole, Instant approvedAt, UUID approvedBy, UUID priceGroupId, Instant closedAt, UUID closedBy, String closedReason, Instant createdAt, int version, String jerseySize)`
- `public ApplicantRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, String name, String phone, boolean declaredBatting, boolean declaredBowling, String submittedBy, String jerseySize)`
- `public Optional<ApplicantRow> find(UUID tid, UUID id)`
- `public Optional<ApplicantRow> findForUpdate(UUID tid, UUID id)`
- `public List<ApplicantRow> list(UUID tid, List<String> statuses)`
- `public PoolFeasibilityChecker.RoleCounts approvedCounts(UUID tid)`
- `public boolean updateDetails(UUID tid, UUID id, String name, String phone, boolean declaredBatting, boolean declaredBowling, String jerseySize, int expectedVersion)`
- `public void setPhoto(UUID tid, UUID id, UUID photoImageId)`
- `public boolean verifyPayment(UUID tid, UUID id, UUID verifiedBy)`
- `public void approve(UUID tid, UUID id, String role, UUID priceGroupId, UUID approvedBy)`
- `public boolean setPriceGroup(UUID tid, UUID id, UUID priceGroupId, int expectedVersion)`
- `public boolean reject(UUID tid, UUID id, UUID closedBy, String reason)`
- `public boolean release(UUID tid, UUID id, UUID closedBy, String reason)`
- `public boolean withdraw(UUID tid, UUID id, UUID closedBy, String reason)`
- `static ApplicantRow map(ResultSet rs, int n) throws SQLException …)`

### ApplicantService
`public class ApplicantService`

Registration, cash payment, approval, price groups, withdrawal and refunds (LLD 07). Public registration methods take a token or viewer code, never a session; organizer methods resolve ownership through {@link TournamentService#owned} exactly as module 1 does, so isolation (BR-ACC-02) is identical everywhere.

- `public ApplicantService(TournamentService tournamentService, TournamentRepository tournaments, RulesRepository rules, PriceGroupRepository priceGroups, ApplicantRepository applicants, RefundRepository refunds, ImageRepository images, Audit audit)`
- `public RegistrationInfo registrationInfo(String token)`
- `public RegisterResult register(String token, String rawName, String rawPhone, boolean declaredBatting, boolean declaredBowling, String rawSubmittedBy, String rawJerseySize, byte[] photo)`
- `public ImageRepository.Image approvedPhoto(UUID tournamentId, UUID applicantId)`
- `public List<ApplicantView> list(SessionUser user, UUID tid, List<String> statuses)`
- `public ApplicantView get(SessionUser user, UUID tid, UUID id)`
- `public ApplicantView update(SessionUser user, UUID tid, UUID id, UpdateApplicantRequest body, int expectedVersion)`
- `public ApplicantView setPhoto(SessionUser user, UUID tid, UUID id, byte[] bytes)`
- `public ApplicantView removePhoto(SessionUser user, UUID tid, UUID id)`
- `public ImageRepository.Image photo(SessionUser user, UUID tid, UUID id)`
- `public AlreadyRecorded verifyPayment(SessionUser user, UUID tid, UUID id)`
- `public ApplicantView approve(SessionUser user, UUID tid, UUID id, ApproveRequest body)`
- `public BulkApproveResult bulkApprove(SessionUser user, UUID tid)`
- `public ApplicantView setPriceGroup(SessionUser user, UUID tid, UUID id, SetPriceGroupRequest body, int expectedVersion)`
- `public AlreadyRecorded reject(SessionUser user, UUID tid, UUID id, String reason)`
- `public AlreadyRecorded release(SessionUser user, UUID tid, UUID id, RefundRequest body)`
- `public AlreadyRecorded withdraw(SessionUser user, UUID tid, UUID id, RefundRequest body)`
- `public PoolFeasibilityChecker.PoolStatus pool(SessionUser user, UUID tid)`
- `public List<ReplacementCandidate> replacementList(SessionUser user, UUID tid)`
- `public List<RefundView> refunds(SessionUser user, UUID tid)`
- `static String cleanJerseySize(String raw)`
- `static Role parseRole(String raw)`
- `static String label(Role role)`
- `static void requireSkill(boolean declaredBatting, boolean declaredBowling)`
- `static String cleanName(String raw)`
- `static String cleanPhone(String raw)`
- `static ApiException notFound()`
- `static ApiException photoNotFound()`
- `static ApiException invalidToken()`

### RefundRepository
`public class RefundRepository`

One refund per applicant (BR-FEE-01 to 03), private to the organizer.

- `public record RefundRow(UUID id, UUID tournamentId, UUID applicantId, String reasonCode, int proposedAmount, int recordedAmount, String reasonText, UUID recordedBy, Instant recordedAt)`
- `public RefundRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tid, UUID applicantId, String reasonCode, int proposedAmount, int recordedAmount, String reasonText, UUID recordedBy)`
- `public List<RefundRow> list(UUID tid)`
- `public java.util.Optional<RefundRow> findByApplicant(UUID tid, UUID applicantId)`
- `static RefundRow map(ResultSet rs, int n) throws SQLException …)`

### RegistrationController
`public class RegistrationController`

Public registration endpoints (LLD 07 §5). No session, no account: the registration token is the only key, same pattern as the viewer code. Every submission is rate-limited per client address so one phone can't flood the form.

Mappings: REQUEST "/api/v1/register"; GET "/{token}"; POST value = "/{token}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE

- `public RegistrationController(ApplicantService applicants, @Qualifier("registrationLimiter") FailureRateLimiter limiter, @Qualifier("viewerCodeLimiter") FailureRateLimiter lookupLimiter)`
- `public ApplicantDtos.RegistrationInfo info(@PathVariable String token, HttpServletRequest request)`
- `public ResponseEntity<ApplicantDtos.RegisterResult> submit(@PathVariable String token, @RequestParam String name, @RequestParam String phone, @RequestParam(defaultValue = "false") boolean declaredBatting, @RequestParam(defaultValue = "false") boolean declaredBowling, @RequestParam(defaultValue = "SELF") String submittedBy, @RequestParam(defaultValue = "M") String jerseySize, @RequestParam(value = "photo", required = false) MultipartFile photo, HttpServletRequest request) throws IOException …)`


## package `com.bolibazz.registration.rules`

### PoolFeasibilityChecker
`public final class PoolFeasibilityChecker`

BR-APP-02, 03, 04: pool capacity and role feasibility. Pure Java, no Spring or database code, so {@code ApplicantService} (approval) and the pool-banner endpoint always agree, and module 3 reuses this unchanged for the full recheck at auction start and before every bid (LLD 07 Â§4).

- `public enum Role`
- `public record RoleCounts(int batsman, int bowler, int allRounder)`
- `public record RoleLimit(int min, int max)`
- `public record Limits(int teamCount, int squadSize, RoleLimit bat, RoleLimit bowl, RoleLimit ar)`
- `public record Check(boolean allowed, Violation violation)`
- `public record RoleStatus(int approved, int min, int max)`
- `public record PoolStatus(int requiredPool, int approvedCount, Map<Role, RoleStatus> byRole)`
- `public int of(Role role)`
- `public int total()`
- `public RoleCounts plus(Role role)`
- `public int requiredPool()`
- `public RoleLimit of(Role role)`
- `static Check ok()`
- `private static Check blocked(String code, String message, Map<String, Object> params)`
- `private PoolFeasibilityChecker()`
- `public static Limits limitsOf(Rules r)`
- `public static Check canApprove(Role role, RoleCounts current, Limits limits)`
- `public static java.util.List<Role> eligibleRoles(boolean declaredBatting, boolean declaredBowling)`
- `public static PoolStatus status(RoleCounts current, Limits limits)`


## package `com.bolibazz.scoring`

### CorrectionRequestRepository
`public class CorrectionRequestRepository`

`correction_request` rows: proposals against a delivery, as a before/after snapshot (LLD §B.2, P-59).

- `public record CorrectionRow(UUID id, UUID tournamentId, UUID matchId, UUID deliveryId, String originalSnapshot, String proposedChange, String reason, String proposedBy, String status, boolean requiresVoidApproval, Boolean voidApproved, UUID decidedBy, Instant decidedAt, Instant createdAt)`
- `public CorrectionRequestRepository(JdbcClient jdbc, JsonMapper json)`
- `public void insert(UUID id, UUID tid, UUID matchId, UUID deliveryId, Object originalSnapshot, Object proposedChange, String reason, String proposedBy)`
- `public Optional<CorrectionRow> find(UUID tid, UUID id)`
- `public Optional<CorrectionRow> findForUpdate(UUID tid, UUID id)`
- `public Optional<CorrectionRow> pendingForMatch(UUID tid, UUID matchId)`
- `public void markRequiresVoidApproval(UUID tid, UUID id, boolean requires)`
- `public void decide(UUID tid, UUID id, String status, Boolean voidApproved, UUID decidedBy)`
- `static CorrectionRow map(ResultSet rs, int n) throws SQLException …)`

### CorrectionService
`public class CorrectionService`

Corrections and official-result review (LLD §B.4, BR-COR-01 to 08). A live-match proposal does not change {@code match.status} (contract R7); only {@link #reopenOfficialResult} sets {@code UNDER_CORRECTION}.

- `public CorrectionService(CorrectionRequestRepository corrections, DeliveryRepository deliveries, ScoringMatchRepository matches, FixtureService fixtures, StandingsService standings, RulesRepository rulesRepo, MatchLineupRepository lineups, IdempotencyRepository idempotency, Audit audit, JsonMapper json, TournamentEventService events)`
- `public CorrectionRequestView propose(UUID tid, UUID matchId, UUID idempotencyKey, UUID deliveryId, Map<String, Object> proposedChange, String reason, String proposedBy, Audit.Actor actor, UUID actorId)`
- `public CorrectionRequestView decide(UUID tid, UUID correctionId, boolean approve, Boolean approveVoid, Audit.Actor actor, UUID actorId)`
- `public CorrectionRequestView decide(UUID tid, UUID matchId, UUID correctionId, boolean approve, Boolean approveVoid, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow reopenOfficialResult(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow replaceWinner(UUID tid, UUID matchId, int expectedVersion, UUID newWinnerTeamId, Audit.Actor actor, UUID actorId)`

### DeliveryRepository
`public class DeliveryRepository`

`delivery` rows: one per legal or illegal ball, every innings and every Super Over (LLD §B.2, P-58).

- `public record DeliveryRow(UUID id, UUID tournamentId, UUID matchId, String innings, int overNumber, int ballInOver, int sequence, UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId, String outcome, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType, boolean repeatBowlerConfirmed, boolean voided, Instant createdAt, String enteredBy)`
- `public DeliveryRepository(JdbcClient jdbc)`
- `public int nextSequence(UUID tid, UUID matchId, String innings)`
- `public void insert(UUID id, UUID tid, UUID matchId, String innings, int overNumber, int ballInOver, int sequence, UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId, String outcome, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType, boolean repeatBowlerConfirmed, String enteredBy)`
- `public Optional<DeliveryRow> find(UUID tid, UUID id)`
- `public List<DeliveryRow> byMatch(UUID tid, UUID matchId)`
- `public List<DeliveryRow> byMatchAndInnings(UUID tid, UUID matchId, String innings)`
- `public void markVoidedFrom(UUID tid, UUID matchId, String innings, int fromSequence)`
- `public void applyCorrection(UUID tid, UUID deliveryId, String outcome, int runsBatter, int runsExtra, boolean isLegal, UUID dismissedSquadMemberId, String dismissalType)`
- `static DeliveryRow map(ResultSet rs, int n) throws SQLException …)`

### PublicScoringDtos
`public final class PublicScoringDtos`

Viewer-facing API records (LLD §B.5, contract §5), an explicit allow-list (AGENTS rule 3): the same shapes as {@link ScoringDtos} minus {@code version} and {@code pendingCorrection} - viewers get a status string instead of the correction's own detail. Extended in Module 6 for Big Screen Match mode (P-15) and full scorecard (A-07, AC-LDR-06).

- `public record PublicMatchScoringView(UUID matchId, String status, String statusMessage, String currentInnings, UUID battingTeamId, String battingTeamName, String bowlingTeamName, String homeTeamName, String awayTeamName, int oversLimit, ScoreView score, Integer target, UUID striker, String strikerName, UUID nonStriker, String nonStrikerName, UUID bowler, String bowlerName, boolean freeHitPending, List<String> lastSixBalls, List<MatchBatterLine> battingCard, List<MatchBowlerLine> bowlingCard, TopPerformer topPerformer)`
- `public record PublicDeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence, String control, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType, boolean voided)`

### ScorerScoringController
`public class ScorerScoringController`

Scorer scoring API (R1): a scorer is not a {@code SessionUser} and can't reach {@code /api/v1/tournaments/**}, so this lives under the existing {@code /api/v1/scorer/**} (ROLE_SCORER). The tournament id comes from the scorer's own session ({@link ScorerUser#tournamentId()}), never a path/body value - a match outside it is 404, same as organizer isolation (AGENTS rule 2). Every method below calls the exact same service methods as {@link ScoringController}, including the same {@code If-Match} requirement (AGENTS rule 7).

Mappings: REQUEST "/api/v1/scorer/matches/{matchId}/scoring"; GET "/deliveries"; GET "/roster"; POST "/toss"; POST "/balls"; POST "/end-innings"; POST "/close-innings-1"; POST "/repeat-bowler-confirmation"; POST "/walkover"; POST "/suspend"; POST "/resume"; POST "/abandon"; POST "/super-over/start"; POST "/submit"; POST "/super-over/outcome"; POST "/corrections"

- `public ScorerScoringController(ScoringService scoring, SuperOverService superOvers, CorrectionService corrections, ScoringViewService views)`
- `public MatchScoringView view(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId)`
- `public List<DeliveryView> deliveries(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId)`
- `public List<RosterEntry> roster(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId)`
- `public MatchScoringView toss(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody TossRequest body, HttpSession session)`
- `public MatchScoringView ball(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("Idempotency-Key") UUID idempotencyKey, @RequestBody BallRequest body, HttpSession session)`
- `public MatchScoringView endInnings(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView closeInnings1(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView repeatBowlerConfirmation(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody RepeatBowlerConfirmationRequest body)`
- `public MatchScoringView walkover(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) WalkoverRequest body)`
- `public MatchScoringView suspend(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) ReasonRequest body)`
- `public MatchScoringView resume(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView abandon(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body)`
- `public MatchScoringView superOverStart(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverStartRequest body)`
- `public MatchScoringView submit(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView superOverOutcome(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverOutcomeRequest body)`
- `public CorrectionRequestView propose(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId, @RequestHeader("Idempotency-Key") UUID idempotencyKey, @RequestBody CorrectionProposeRequest body)`

### ScoringController
`public class ScoringController`

Organizer scoring API (LLD §B.5, contract §3: {@code /matches/{matchId}/scoring/**} plus {@code /standings}). Ownership is checked via {@code TournamentService.owned} on every call. Every lifecycle-changing write takes {@code If-Match: <match.version>} (AGENTS rule 7) - except {@code /balls}, whose own ball-number sequence check plus Idempotency-Key already guard a stale screen; requiring the client to refetch the match version after every single ball would make rapid-fire scoring unusable for no extra safety.

Mappings: REQUEST "/api/v1/tournaments/{tid}"; GET "/matches/{matchId}/scoring"; GET "/matches/{matchId}/scoring/deliveries"; GET "/matches/{matchId}/scoring/roster"; POST "/matches/{matchId}/scoring/toss"; POST "/matches/{matchId}/scoring/overs"; POST "/matches/{matchId}/scoring/balls"; POST "/matches/{matchId}/scoring/end-innings"; POST "/matches/{matchId}/scoring/close-innings-1"; POST "/matches/{matchId}/scoring/repeat-bowler-confirmation"; POST "/matches/{matchId}/scoring/walkover"; POST "/matches/{matchId}/scoring/suspend"; POST "/matches/{matchId}/scoring/resume"; POST "/matches/{matchId}/scoring/abandon"; POST "/matches/{matchId}/scoring/super-over/start"; POST "/matches/{matchId}/scoring/submit"; POST "/matches/{matchId}/scoring/return"; POST "/matches/{matchId}/scoring/confirm"; POST "/matches/{matchId}/scoring/corrections"; POST "/matches/{matchId}/scoring/corrections/{id}/decide"; POST "/matches/{matchId}/scoring/reopen"; POST "/matches/{matchId}/scoring/reopen/winner"; POST "/matches/{matchId}/scoring/super-over/outcome"

- `public ScoringController(TournamentService tournaments, ScoringService scoring, SuperOverService superOvers, CorrectionService corrections, ScoringViewService views)`
- `public MatchScoringView view(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId)`
- `public List<DeliveryView> deliveries(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId)`
- `public List<RosterEntry> roster(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId)`
- `public MatchScoringView toss(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody TossRequest body)`
- `public MatchScoringView overs(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody OversRequest body)`
- `public MatchScoringView ball(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("Idempotency-Key") UUID idempotencyKey, @RequestBody BallRequest body)`
- `public MatchScoringView endInnings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView closeInnings1(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView repeatBowlerConfirmation(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody RepeatBowlerConfirmationRequest body)`
- `public MatchScoringView walkover(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) WalkoverRequest body)`
- `public MatchScoringView suspend(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) ReasonRequest body)`
- `public MatchScoringView resume(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView abandon(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body)`
- `public MatchScoringView superOverStart(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverStartRequest body)`
- `public MatchScoringView submit(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public MatchScoringView returnScorecard(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body)`
- `public MatchScoringView confirm(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch)`
- `public CorrectionRequestView propose(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("Idempotency-Key") UUID idempotencyKey, @RequestBody CorrectionProposeRequest body)`
- `public CorrectionRequestView decide(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @PathVariable UUID id, @RequestBody CorrectionDecideRequest body)`
- `public MatchScoringView reopen(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body)`
- `public MatchScoringView replaceWinner(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody ReplaceWinnerRequest body)`
- `public MatchScoringView superOverOutcome(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverOutcomeRequest body)`

### ScoringDtos
`public final class ScoringDtos`

Organizer/scorer-facing API records (LLD §B.5, contract §5). Entities never leave the service layer.

- `public record ScoreView(int runs, int wickets, int legalBalls)`
- `public record CorrectionRequestView(UUID id, UUID deliveryId, Map<String, Object> original, Map<String, Object> proposed, String reason, String proposedBy, String status, boolean requiresVoidApproval, String classification)`
- `public record MatchScoringView(UUID matchId, String status, String currentInnings, UUID battingTeamId, ScoreView score, Integer target, UUID striker, UUID nonStriker, UUID bowler, boolean freeHitPending, boolean repeatBowlerConfirmationNeeded, CorrectionRequestView pendingCorrection, int version, int oversLimit)`
- `public record DeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence, String control, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType, boolean voided, String enteredBy)`
- `public record StandingsRow(UUID teamId, String teamName, int played, int won, int lost, int tied, int noResult, int points, double nrr)`
- `public record TossRequest(UUID wonByTeamId, String decision)`
- `public record BallRequest(int ballNumber, String control, Integer runs, String dismissal, UUID dismissedSquadMemberId, UUID strikerAfter, UUID nonStrikerAfter, UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId)`
- `public record OversRequest(Integer overs)`
- `public record RepeatBowlerConfirmationRequest(int overNumber, boolean confirmed)`
- `public record ReasonRequest(String reason)`
- `public record SuperOverStartRequest(List<UUID> teamABatters, UUID teamABowler, List<UUID> teamBBatters, UUID teamBBowler)`
- `public record CorrectionProposeRequest(UUID deliveryId, Map<String, Object> proposedChange, String reason)`
- `public record CorrectionDecideRequest(boolean approve, Boolean approveVoid)`
- `public record ReplaceWinnerRequest(UUID newWinnerTeamId)`
- `public record SuperOverOutcomeRequest(int roundNumber, UUID winnerTeamId, boolean tiedAgain)`

### ScoringMatchRepository
`public class ScoringMatchRepository`

The scoring columns on `match` (LLD §B.2 "match additions"), kept separate from fixtures' {@code MatchRepository} so slice B never touches slice A's... no, module 4's fixtures code (contract §3: "so slice B leaves fixtures/MatchRepository untouched").

- `public record ScoringMatchRow(UUID id, UUID tournamentId, String stage, String slotLabel, UUID homeTeamId, UUID awayTeamId, String status, UUID winnerTeamId, UUID repeatBowlerTeamId, UUID tossWonByTeamId, String tossDecision, String currentInnings, boolean freeHitPending, String tieResolution, Integer repeatBowlerConfirmedOver, String resultType, int version, String officialSnapshotJson, Integer oversOverride, String scoringSessionId, Integer scoringCredentialVersion)`
- `public int oversLimit(com.bolibazz.tournament.rules.Rules rules)`
- `public ScoringMatchRepository(JdbcClient jdbc)`
- `public Optional<ScoringMatchRow> find(UUID tid, UUID matchId)`
- `public Optional<ScoringMatchRow> findForUpdate(UUID tid, UUID matchId)`
- `public Optional<ScoringMatchRow> findForScorer(UUID scorerTournamentId, UUID matchId)`
- `public boolean recordToss(UUID tid, UUID matchId, UUID wonByTeamId, String decision, String battingTeamFirstInnings, int expectedVersion)`
- `public boolean setStatus(UUID tid, UUID matchId, String status, int expectedVersion)`
- `public boolean setStatusAndCurrentInnings(UUID tid, UUID matchId, String status, String currentInnings, int expectedVersion)`
- `public boolean setStatusAndResult(UUID tid, UUID matchId, String status, String resultType, UUID winnerTeamId, int expectedVersion)`
- `public void setCurrentInnings(UUID tid, UUID matchId, String innings)`
- `public boolean setOversOverride(UUID tid, UUID matchId, int overs, int expectedVersion)`
- `public void setScoringClaim(UUID tid, UUID matchId, String sessionId, Integer credentialVersion)`
- `public Optional<String> otherScorerLiveMatch(UUID tid, UUID matchId, int credentialVersion)`
- `public void setFreeHitPending(UUID tid, UUID matchId, boolean pending)`
- `public void setTieResolution(UUID tid, UUID matchId, String tieResolution)`
- `public List<ScoringMatchRow> listOfficial(UUID tid)`
- `public List<ScoringMatchRow> listOfficialLeague(UUID tid)`
- `public void setOfficialSnapshot(UUID tid, UUID matchId, String snapshotJson)`
- `public List<ScoringMatchRow> listByStage(UUID tid, String stage)`
- `public void setRepeatBowlerConfirmedOver(UUID tid, UUID matchId, Integer overNumber)`
- `public void clearRepeatBowlerConfirmedOver(UUID tid, UUID matchId)`
- `public void setResultAndTieResolution(UUID tid, UUID matchId, String resultType, String tieResolution, UUID winnerTeamId)`
- `public void enterSuperOverWaitingForNomination(UUID tid, UUID matchId)`
- `static ScoringMatchRow map(ResultSet rs, int n) throws SQLException …)`

### ScoringService
`public class ScoringService`

Toss, ball-by-ball scoring, innings/match lifecycle (LLD §B.4). Scorer and organizer share every method here - both {@code ScoringController} and {@code ScorerScoringController} call the same service (R1); the tournament id is already resolved by the caller (organizer's {@code TournamentService.owned}, scorer's own {@code tournamentId()}).

- `public record ScorerDevice(String sessionId, Integer credentialVersion)`
- `public ScoringService(ScoringMatchRepository matches, DeliveryRepository deliveries, CorrectionRequestRepository corrections, IdempotencyRepository idempotency, FixtureService fixtures, StandingsService standings, SquadMemberRepository squadMembers, RulesRepository rulesRepo, MatchLineupRepository lineups, Audit audit, TournamentEventService events)`
- `public ScoringMatchRow setOvers(UUID tid, UUID matchId, int expectedVersion, Integer overs, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow startMatch(UUID tid, UUID matchId, int expectedVersion, TossRequest body, Audit.Actor actor, UUID actorId, ScorerDevice device)`
- `public ScoringMatchRow recordBall(UUID tid, UUID matchId, UUID idempotencyKey, BallRequest body, Audit.Actor actor, UUID actorId, ScorerDevice device)`
- `public ScoringMatchRow closeInnings1Again(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow endInnings(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow confirmRepeatBowler(UUID tid, UUID matchId, int expectedVersion, int overNumber, boolean confirmed, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow walkover(UUID tid, UUID matchId, int expectedVersion, UUID presentTeamId, String reason, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow suspend(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow resume(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow abandon(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow submitScorecard(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow returnScorecard(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow confirmResult(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId)`
- `public static Ball toBall(DeliveryRow r)`
- `static void requireVersion(ScoringMatchRow m, int expectedVersion)`
- `static ApiException matchNotFound()`

### ScoringViewService
`public class ScoringViewService`

Read models for the scorer/organizer screen and the public viewer (LLD §B.4). Both share the same shape minus {@code version}/{@code pendingCorrection} (contract §5); the viewer gets a status string instead.

- `public record RosterEntry(UUID squadMemberId, String name, UUID teamId)`
- `public ScoringViewService(ScoringMatchRepository matches, DeliveryRepository deliveries, CorrectionRequestRepository corrections, SquadMemberRepository squadMembers, ApplicantRepository applicants, RulesRepository rulesRepo, TeamRepository teams, LeaderboardService leaderboards)`
- `public MatchScoringView view(UUID tid, UUID matchId)`
- `public List<DeliveryView> deliveries(UUID tid, UUID matchId)`
- `static UUID[] nextEnds(DeliveryRow last)`
- `public List<RosterEntry> roster(UUID tid, UUID matchId)`
- `public PublicMatchScoringView publicView(UUID tid, UUID matchId)`
- `public List<PublicDeliveryView> publicDeliveries(UUID tid, UUID matchId)`
- `static UUID battingTeamId(ScoringMatchRow m, String innings)`
- `static UUID bowlingTeamId(ScoringMatchRow m, String innings)`

### ScoringViewerController
`public class ScoringViewerController`

Public viewer endpoints for live scoring and standings (LLD §B.5, contract §3/§5): same shapes as the organizer screen, built through an explicit allow-list ({@link ScoringViewService#publicView}, AGENTS rule 3).

Mappings: REQUEST "/api/v1/viewer/{code}"; GET "/matches/{matchId}/scoring"; GET "/matches/{matchId}/scoring/deliveries"

- `public ScoringViewerController(ViewerCodeGuard guard, ScoringViewService views)`
- `public ResponseEntity<PublicMatchScoringView> view(@PathVariable String code, @PathVariable UUID matchId, HttpServletRequest request)`
- `public ResponseEntity<List<PublicDeliveryView>> deliveries(@PathVariable String code, @PathVariable UUID matchId, HttpServletRequest request)`

### SuperOverRepository
`public class SuperOverRepository`

`super_over` rounds: nominated batters/bowler per team, chained until a winner (LLD §B.2, BR-SO-03).

- `public record SuperOverRow(UUID id, UUID tournamentId, UUID matchId, int roundNumber, List<UUID> teamABatters, List<UUID> teamBBatters, UUID teamABowler, UUID teamBBowler, UUID winnerTeamId)`
- `public SuperOverRepository(JdbcClient jdbc, JsonMapper json)`
- `public void insert(UUID id, UUID tid, UUID matchId, int roundNumber, List<UUID> teamABatters, List<UUID> teamBBatters, UUID teamABowler, UUID teamBBowler)`
- `public List<SuperOverRow> byMatch(UUID tid, UUID matchId)`
- `public Optional<SuperOverRow> latest(UUID tid, UUID matchId)`
- `public void setWinner(UUID tid, UUID id, UUID winnerTeamId)`

### SuperOverService
`public class SuperOverService`

Super Overs (LLD §B.4, BR-SO-01 to 05): nominated batters/bowler per team, chained rounds until a winner. Scoring itself reuses {@link ScoringService#recordBall} with {@code innings = "SO" + round} for team A's turn and {@code "SO" + round + "B"} for team B's (P-58's single-`delivery`-table reuse, extended per-round to the two team-innings a Super Over needs - not spelled out letter-for-letter in the LLD, see shortcut note below).

- `public SuperOverService(ScoringMatchRepository matches, SuperOverRepository superOvers, DeliveryRepository deliveries, SquadMemberRepository squadMembers, Audit audit, TournamentEventService events)`
- `public ScoringMatchRow start(UUID tid, UUID matchId, int expectedVersion, SuperOverStartRequest body, Audit.Actor actor, UUID actorId)`
- `public ScoringMatchRow recordOutcome(UUID tid, UUID matchId, int expectedVersion, int roundNumber, UUID winnerTeamId, boolean tiedAgain, Audit.Actor actor, UUID actorId)`


## package `com.bolibazz.scoring.rules`

### Ball
`public record Ball(`

The engine's input: one delivery, mirroring the {@code delivery} table columns (LLD v0.2 §B.2). Not a repository type - no tournament/match ids, since every class here is scoped to the list it's given. {@code runsBatter}/{@code runsExtra}/{@code legal} are the already-derived values (DeliveryOutcome.derive's output, persisted), not the raw scorer button press.

- `public int totalRuns()`
- `public boolean isWicket()`

### BowlerEligibility
`public final class BowlerEligibility`

Bowler eligibility (BR-MAT-02/04/05a, C-69). Any lineup player may bowl (BR-MAT-02 - lineup membership itself is checked elsewhere, not here); this class only enforces the no-consecutive-overs rule and the repeat-bowler confirmation gate.

- `private BowlerEligibility()`
- `public static boolean canBowl(UUID bowlerId, List<Ball> deliveries)`
- `public static boolean repeatBowlerOverNeedsConfirmation( UUID repeatBowlerTeamId, UUID bowlingTeamId, int overNumber, List<Integer> pattern)`

### Control
`public enum Control`

The scorer's delivery controls (BR-SCO-01). There's no 6 button (AC-SCO-01).


### CorrectionImpact
`public final class CorrectionImpact`

Correction impact classification and recalculation (BR-COR-03/03a, C-70, C-71, LLD v0.2 §B.4). Both methods fold over deliveries in sequence order (the real ordering, including illegal balls) - the same fold the live screen's preview and the correction's save path both call (AGENTS rule 4).

- `public enum Classification`
- `private CorrectionImpact()`
- `public static Classification classify( List<Ball> original, Ball corrected, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone)`
- `public static MatchFigures recalculate(List<Ball> deliveries)`
- `private static List<Ball> sortedBySequence(List<Ball> balls)`
- `private static List<Ball> replace(List<Ball> balls, Ball replacement)`
- `private static int firstInningsOverIndex( List<Ball> sorted, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone)`

### DeliveryOutcome
`public final class DeliveryOutcome`

Pure per-delivery outcome computation (BR-SCO-01 to 17, LLD v0.2 §B.2). {@code runs} means different things per control: the fixed award for ONE/TWO, or physically completed running runs (already passed through {@link RunCounting#scoredRuns} by the caller when pairs-only applies) for DOT/NO_BALL/WIDE/WICKET. {@code dismissalType} is null unless this ball produced a wicket (e.g. "RUN_OUT", "STUMPED", "BOWLED"). Preview and save call this same method (AGENTS rule 4).

- `public record Derived( boolean legalBall, int teamRuns, int batterRuns, int extraRuns, boolean strikeChanges, boolean wicketFalls, boolean wicketToBowler, boolean freeHitNext )`
- `private DeliveryOutcome()`
- `public static Derived derive(Control control, Integer runs, String dismissalType, boolean freeHitActive)`
- `? new Derived(true, 0, 0, 0, false, false, false, false) // BR-SCO-03: ordinary legal ball, wicket credited to the bowler. : new Derived(true, 0, 0, 0, false, true, true, false)`
- `yield new Derived(false, 1 + r, r, 1, r % 2 == 1, wicket, false, true)`
- `yield new Derived(false, 1 + r, 0, 1 + r, r % 2 == 1, wicket, wicketToBowler, freeHitActive)`
- `yield new Derived(true, r, r, 0, false, true, wicketToBowler, false)`

### InningsCompletion
`public final class InningsCompletion`

Innings-completion and solo-last-batter rules (BR-MAT-08/09, BR-WDR-06).

- `private InningsCompletion()`
- `public static boolean isInningsOver( List<Ball> deliveries, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone)`
- `public static UUID nextBatterOnStrike( UUID strikerId, UUID nonStrikerId, UUID dismissedBatterId, boolean soloBatterRemaining)`

### MatchFigures
`public record MatchFigures(`

Recalculated per-innings figures (BR-SCO-17, C-14). Output of {@link CorrectionImpact#recalculate}.

- `public record BatterFigures(int runs, int ballsFaced)`
- `public record BowlerFigures(int legalBalls, int runsConceded, int wickets, int dots)`

### MatchResultCalculator
`public final class MatchResultCalculator`

Pure-Java normal-match result and tie-policy resolution once innings 2 finishes (BR-MAT-10, BR-SO-04/05). No Spring or SQL.

- `public record Outcome(String resultType, String tieResolution, UUID winnerTeamId, boolean needsSuperOver)`
- `private MatchResultCalculator()`
- `public static Outcome resolve( int innings1Runs, int innings2Runs, UUID firstBattingTeamId, UUID secondBattingTeamId, TiePolicy tiePolicy, String stage, boolean canPlayFurther)`
- `public static List<Integer> bowlingPattern(Rules rules)`

### OfficialMatchResult
`public record OfficialMatchResult(`

One Official league/playoff/knockout result, as StandingsEngine needs it (BR-STD-01 to 06, C-74). Runs and legal balls are the normal-innings figures only - a Super-Over-decided match still uses these (AC-SO-06), excluding only the Super Over's own deliveries. {@code teamAAllOut}/{@code teamBAllOut} resolve BR-STD-04's "an innings that ends early because only one batter is left counts as the full quota" versus "a successful chase uses balls actually faced": when all out, the caller passes the full allotted overs as the legal-balls figure instead of the actual (shorter) count. <p> {@code resultType} is one of NORMAL, ABANDONED, SUPER_OVER, SHARED_POINT, WALKOVER (the migration's fixed set, R6). {@code bothTeamsAbsent} is a judgment-call addition (not a sixth result_type value) to distinguish BR-INT-06 ("both absent", 0 points each) from an ordinary ABANDONED no-result (BR-INT-03, 1 point each) without widening that enum - flag this if the owner wants a dedicated result_type instead.

- `public boolean excludedFromNrr()`
- `public double nrrBalls(boolean teamA)`

### OverHistory
`public final class OverHistory`

Finds the most recent completed over's bowler, for the no-consecutive-overs check (BR-MAT-04).

- `private OverHistory()`
- `public static UUID lastOverBowler(List<Ball> deliveries)`

### RunCounting
`public final class RunCounting`

Pairs-only run counting (BR-MAT-09, C-25). Applies only to physically completed running runs (including on wides and no-balls); the caller never applies this to 1D/2D awards or penalty runs, which always count in full - this method just rounds a completed-run count down to the nearest even number when pairs-only is on.

- `private RunCounting()`
- `public static int scoredRuns(int completedRuns, boolean pairsOnly)`

### SuperOverEligibility
`public final class SuperOverEligibility`

Super Over nomination rules across repeated tied Super Overs (BR-SO-01/02/03).

- `public record SuperOverRound(int roundNumber, UUID teamId, UUID bowlerId, List<UUID> dismissedBatterIds)`
- `private SuperOverEligibility()`
- `public static boolean canBowl(UUID bowlerId, List<SuperOverRound> rounds)`
- `public static boolean canBat(UUID batterId, List<SuperOverRound> rounds)`


## package `com.bolibazz.shared`

### ApiException
`public class ApiException extends RuntimeException`

A refused request. Rendered as RFC 9457 Problem Details by {@link ProblemHandler}.

- `public ApiException(HttpStatus status, String code, String message)`
- `public ApiException(HttpStatus status, String code, String message, List<Violation> violations, Map<String, Object> extra)`
- `public static ApiException notFound(String code, String message)`
- `public static ApiException unprocessable(String code, String message)`
- `public HttpStatus status()`
- `public String code()`
- `public List<Violation> violations()`
- `public Map<String, Object> extra()`

### AppConfig
`public class AppConfig`


### Audit
`public class Audit`

Append-only audit trail. Runs inside the caller's transaction, so a failed change leaves no record.

- `public enum Actor`
- `public Audit(JdbcClient jdbc, JsonMapper json)`
- `public void record(UUID tournamentId, Actor actorType, UUID actorId, String action, String entity, UUID entityId, Object before, Object after)`

### ClientAddress
`public final class ClientAddress`

The client's address for rate limiting. Uses the servlet remote address only; behind Caddy this becomes the real client address once `server.forward-headers-strategy=native` is set for the trusted proxy (module 7).

- `public static String of(HttpServletRequest request)`

### FailureRateLimiter
`public class FailureRateLimiter`

Small in-memory fixed-window limiter keyed by client address. Enough for one server (C-52); it resets on restart, which is acceptable for brute-force protection of codes and sign-ins.

- `public FailureRateLimiter(int limit, long windowMillis, Clock clock)`
- `public boolean isBlocked(String key)`
- `public void recordAttempt(String key)`
- `public void reset()`

### Ids
`public final class Ids`

UUID version 7 (time-ordered, RFC 9562): IDs can't be guessed or counted, and index well.

- `public static UUID newId()`

### ImageResponses
`public final class ImageResponses`

Shared response builder for stored images (team logos and applicant photos).

- `public static ResponseEntity<byte[]> privateCached(ImageRepository.Image img)`
- `public static ResponseEntity<byte[]> of(ImageRepository.Image img, CacheControl cache)`

### ProblemHandler
`public class ProblemHandler`


### ProblemWriter
`public class ProblemWriter`

Writes the standard Problem Details body from servlet filters (outside Spring MVC).

- `public ProblemWriter(JsonMapper json)`
- `public void write(HttpServletResponse response, int status, String code, String detail) throws IOException …)`

### Problems
`public final class Problems`

Builds the one error shape used everywhere: { type, title, status, code, detail, violations }.

- `public static ProblemDetail of(HttpStatusCode status, String code, String detail, List<Violation> violations, Map<String, Object> extra)`
- `public static ProblemDetail of(HttpStatusCode status, String code, String detail)`

### RequestHeaders
`public final class RequestHeaders`

Shared HTTP header parsers for optimistic concurrency ({@code If-Match}) and idempotency ({@code Idempotency-Key}).

- `public static int parseVersion(String ifMatch)`
- `public static UUID parseIdempotencyKey(String key)`

### SecurityConfig
`public class SecurityConfig`


### SpaController
`public class SpaController`

Serves the React app for its client-side routes (e.g. /t/{id}/setup, /v/{code}). API paths are excluded.

Mappings: GET {"/", "/{first:(?!api$|v3$|swagger-ui$|assets$|icons$

- `public String index()`

### Violation
`public record Violation(String field, String code, String message, Map<String, Object> params)`

One rule problem, tied to a field. {@code message} is the plain-English text shown on screen.

- `public static Violation of(String field, String code, String message)`


## package `com.bolibazz.standings`

### LeaderboardService
`public class LeaderboardService`

Computes Most runs, Most wickets, and MVP leaderboards plus per-match player cards (BR-LDR-01 to 05, A-07). Uses frozen {@link OfficialMatchSnapshot}s during {@code UNDER_CORRECTION} (AC-LDR-04, E-49).

- `public LeaderboardService(ScoringMatchRepository matches, DeliveryRepository deliveries, SquadMemberRepository squadMembers, ApplicantRepository applicants, TeamRepository teams, RulesRepository rulesRepo, StandingsService standings)`
- `public LeaderboardsView leaderboards(UUID tid)`
- `public MatchPlayerCards matchCards(UUID tid, ScoringMatchRow m)`

### OfficialMatchSnapshot
`public record OfficialMatchSnapshot(`

Frozen Official match state stored in {@code match.official_snapshot} (P-64) so reopening an Official result ({@code UNDER_CORRECTION}) preserves prior Official standings, leaderboards, and outlook until re-approved (C-20, AC-LDR-04, E-49).

- `public record SnapshotBall( UUID id, String innings, int overNumber, int ballInOver, int sequence, UUID bowlerId, UUID strikerId, UUID nonStrikerId, String control, int runsBatter, int runsExtra, boolean legal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType )`
- `public static SnapshotBall fromBall(Ball b)`
- `public Ball toBall()`
- `public List<Ball> toBalls()`

### PublicStandingsController
`public class PublicStandingsController`

Public viewer endpoints for detailed standings, qualification outlook, and leaderboards (Module 6 LLD Â§B.5).

Mappings: REQUEST "/api/v1/viewer/{code}"; GET "/standings"; GET "/standings/detail"; GET "/outlook"; GET "/leaderboards"

- `public PublicStandingsController(ViewerCodeGuard guard, StandingsService standings, QualificationOutlookService outlook, LeaderboardService leaderboards)`
- `public ResponseEntity<List<StandingsRow>> standings(@PathVariable String code, HttpServletRequest request)`
- `public ResponseEntity<StandingsDetailView> standingsDetail(@PathVariable String code, HttpServletRequest request)`
- `public ResponseEntity<QualificationOutlookView> outlook(@PathVariable String code, HttpServletRequest request)`
- `public ResponseEntity<LeaderboardsView> leaderboards(@PathVariable String code, HttpServletRequest request)`

### QualificationOutlookService
`public class QualificationOutlookService`

Computes the tournament qualification outlook from Official league results (BR-QUA-01 to 08, C-49).

- `public QualificationOutlookService(RulesRepository rulesRepo, TeamRepository teams, ScoringMatchRepository matches, StandingsService standings)`
- `public QualificationOutlookView outlook(UUID tid)`

### StandingsAndOutlookController
`public class StandingsAndOutlookController`

Organizer endpoints for detailed standings, recorded random draws, qualification outlook, and leaderboards.

Mappings: REQUEST "/api/v1/tournaments/{tid}"; GET "/standings"; GET "/standings/detail"; POST "/standings/draw"; GET "/outlook"; GET "/leaderboards"

- `public StandingsAndOutlookController(TournamentService tournaments, StandingsService standings, QualificationOutlookService outlook, LeaderboardService leaderboards)`
- `public List<StandingsRow> standings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public StandingsDetailView detailedStandings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public StandingsDetailView recordDraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody RecordDrawRequest body)`
- `public QualificationOutlookView outlook(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public LeaderboardsView leaderboards(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`

### StandingsDrawRepository
`public class StandingsDrawRepository`

Organizer-recorded random draws breaking level standings ties (BR-STD-06, V010).

- `public record DrawRow(UUID id, UUID tournamentId, String tiedGroupKey, String orderedTeamIdsJson, String resultsFingerprint, String reason, UUID recordedBy, Instant recordedAt)`
- `public StandingsDrawRepository(JdbcClient jdbc)`
- `public List<DrawRow> listByTournament(UUID tid)`
- `public void upsert(UUID id, UUID tid, String tiedGroupKey, String orderedTeamIdsJson, String resultsFingerprint, String reason, UUID recordedBy)`
- `public void deleteAll(UUID tid)`

### StandingsDtos
`public final class StandingsDtos`

API DTOs for detailed standings, recorded draws, qualification outlook, and leaderboards (Module 6 LLD §B.5).

- `public record StandingsMatchNrrView( UUID matchId, String opponentName, String resultType, String outcomeCode, int runsScored, double ballsFaced, boolean allOutQuotaApplied, int runsConceded, double ballsBowled, boolean excludedFromNrr )`
- `public record StandingsDetailedRowView( int rank, UUID teamId, String teamName, String shortCode, String logoUrl, int played, int won, int lost, int tied, int noResult, int points, double nrr, int soWins, int soLosses, int woWins, int woLosses, String tiedGroupKey, boolean drawApplied, List<StandingsMatchNrrView> nrrDetails )`
- `public record StandingsTiedGroupView(String tiedGroupKey, List<UUID> teamIds, List<String> teamNames)`
- `public record StandingsDetailView( List<StandingsDetailedRowView> rows, boolean hasUnresolvedTie, boolean hasUnresolvedCutoffTie, List<StandingsTiedGroupView> unresolvedTiedGroups )`
- `public record RecordDrawRequest(String tiedGroupKey, List<UUID> orderedTeamIds, String reason)`
- `public record TeamOutlookView( UUID teamId, String teamName, String shortCode, String status, String statusLabel, int currentPoints, int remainingMatches, int maxPossiblePoints, Integer winsNeededToGuarantee, boolean mayComeDownToNrr, String summary, List<String> dependencies, NrrMarginHint nrrMarginHint )`
- `public record QualificationOutlookView( boolean active, String inactiveReason, int officialMatches, int totalMatches, int requiredMatches, int cutoff, List<TeamOutlookView> teams )`
- `public record BattingLeaderView( int rank, UUID squadMemberId, String playerName, String teamName, int matches, int runs, int ballsFaced, int ones, int twos, double strikeRate, List<PlayerMatchLine> matchLines )`
- `public record BowlingLeaderView( int rank, UUID squadMemberId, String playerName, String teamName, int matches, int wickets, int legalBalls, int runsConceded, int dots, int wides, int noBalls, double economy, List<PlayerMatchLine> matchLines )`
- `public record MvpLeaderView( int rank, UUID squadMemberId, String playerName, String teamName, int matches, int mvpPoints, int runs, int wickets, int dots, List<PlayerMatchLine> matchLines )`
- `public record LeaderboardsView( List<BattingLeaderView> mostRuns, List<BowlingLeaderView> mostWickets, List<MvpLeaderView> mvp )`

### StandingsService
`public class StandingsService`

Points, NRR, tie-breakers, recorded draws, official snapshots, and playoff-placeholder filling (Module 5 LLD Â§B.4 C-74 + Module 6 LLD Â§B.4).

- `public StandingsService(ScoringMatchRepository matches, DeliveryRepository deliveries, MatchLineupRepository lineups, RulesRepository rulesRepo, TeamRepository teams, TournamentRepository tournaments, TournamentService tournamentService, FixtureService fixtures, StandingsDrawRepository draws, TournamentEventService events, Audit audit, JsonMapper json)`
- `public void snapshotMatch(UUID tid, UUID matchId)`
- `public void ensureSnapshotBeforeReopen(UUID tid, UUID matchId)`
- `public void onResultOfficial(UUID tid, UUID matchId)`
- `public List<StandingsRow> table(UUID tid)`
- `public StandingsDetailView detailedTable(UUID tid, String viewerCode)`
- `public StandingsDetailView recordDraw(SessionUser user, UUID tid, RecordDrawRequest req)`
- `public DetailedStandings computeDetailed(UUID tid, Rules rules)`
- `public OfficialMatchSnapshot readSnapshot(ScoringMatchRow m)`


## package `com.bolibazz.standings.rules`

### DinicFlow
`final class DinicFlow`

Dinic max-flow solver used by {@link QualificationOutlookEngine} for subgraph feasibility.

- `void addEdge(int from, int to, int cap)`
- `int maxFlow(int s, int t)`
- `private boolean bfs(int s, int t, int[] q)`
- `private int dfs(int v, int t, int pushed)`

### LeaderboardCalculator
`public final class LeaderboardCalculator`

Pure-Java tournament leaderboards and match-level player scorecards (BR-LDR-01 to 05, C-48, P-18, P-19, A-07). No Spring or SQL.

- `public record MvpConfig(int pointsPerRun, int pointsPerWicket, int pointsPerDot)`
- `public record PlayerIdentity(UUID squadMemberId, String name, UUID teamId, String teamName)`
- `public record MatchBallInput( UUID matchId, String matchLabel, String stage, String resultType, List<Ball> mainInningsDeliveries )`
- `public record PlayerMatchLine( UUID matchId, String matchLabel, int runs, int ballsFaced, int ones, int twos, boolean out, String dismissalSummary, int legalBallsBowled, int runsConceded, int wickets, int dots, int wides, int noBalls, int mvpPoints )`
- `public record BattingLeaderRow( int rank, UUID squadMemberId, String playerName, UUID teamId, String teamName, int matches, int runs, int ballsFaced, int ones, int twos, double strikeRate, List<PlayerMatchLine> matchLines )`
- `public record BowlingLeaderRow( int rank, UUID squadMemberId, String playerName, UUID teamId, String teamName, int matches, int wickets, int legalBalls, int runsConceded, int dots, int wides, int noBalls, double economy, List<PlayerMatchLine> matchLines )`
- `public record MvpLeaderRow( int rank, UUID squadMemberId, String playerName, UUID teamId, String teamName, int matches, int mvpPoints, int runs, int wickets, int dots, List<PlayerMatchLine> matchLines )`
- `public record TopPerformer(UUID squadMemberId, String playerName, UUID teamId, String teamName, int mvpPoints, int runs, int wickets, int dots)`
- `public record MatchPlayerCards( List<MatchBatterLine> batters, List<MatchBowlerLine> bowlers, TopPerformer topPerformer )`
- `public record MatchBatterLine(UUID squadMemberId, String playerName, UUID teamId, int runs, int ballsFaced, int ones, int twos, boolean out, String dismissalSummary)`
- `public record MatchBowlerLine(UUID squadMemberId, String playerName, UUID teamId, int legalBalls, int runsConceded, int wickets, int wides, int noBalls, int dots)`
- `public record Leaderboards( List<BattingLeaderRow> mostRuns, List<BowlingLeaderRow> mostWickets, List<MvpLeaderRow> mvp )`
- `private LeaderboardCalculator()`
- `public static MvpConfig defaults()`
- `public static Leaderboards calculate( List<MatchBallInput> officialMatches, Map<UUID, PlayerIdentity> players, MvpConfig mvpConfig)`
- `public static MatchPlayerCards matchCards( List<Ball> mainInningsDeliveries, Map<UUID, PlayerIdentity> players, MvpConfig mvpConfig, boolean includeTopPerformer)`
- `private static Map<UUID, PlayerMatchAccumulator> accumulateMatch(List<Ball> deliveries, MvpConfig mvpConfig)`
- `private static String formatDismissal(String type)`
- `int mvpPoints(MvpConfig c)`
- `PlayerMatchLine toLine(UUID matchId, String matchLabel)`

### OutlookExplanations
`final class OutlookExplanations`

Human-readable explanations, other-match dependencies, and P-20 NRR margin hints for {@link QualificationOutlookEngine}.

- `private OutlookExplanations()`
- `static Integer computeWinsNeeded( int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup, int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers)`
- `static boolean isNrrRelevant(int x, int n, int[] curPts, int[] remCount, PointsConfig cfg, List<String> tieBreakers)`
- `static List<String> computeDependencies( int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup, int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers, List<DetailedTeamRow> rows, Map<UUID, String> teamNames)`
- `static NrrMarginHint computeNrrHint(int x, List<DetailedTeamRow> rows, int oversPerSide, int cutoff)`
- `private static double nrrWithAdded( TeamStandingsRow t, int addForRuns, int addForBalls, int addAgainstRuns, int addAgainstBalls)`
- `static String buildSummary( Format format, int cutoff, int rem, Integer winsNeeded, boolean mayComeDownToNrr, List<String> dependencies)`
- `private static String nameOf(UUID id, Map<UUID, String> names)`

### QualificationOutlookEngine
`public final class QualificationOutlookEngine`

Pure-Java qualification outlook engine (BR-QUA-01 to 08, C-49, P-20, P-21, E-50 to E-52). Uses a max-flow / subgraph-feasibility solver so 32-team double round-robins (992 matches, C-63) evaluate in milliseconds instead of exponential brute force. No Spring or SQL.

- `public enum OutlookStatus`
- `public record RemainingMatch(UUID matchId, UUID teamAId, UUID teamBId)`
- `public record NrrMarginHint(int referenceScore, int minWinMarginRuns, String chaseWithinOvers)`
- `public record TeamOutlook( UUID teamId, OutlookStatus status, String statusLabel, int currentPoints, int remainingMatches, int maxPossiblePoints, Integer winsNeededToGuarantee, boolean mayComeDownToNrr, String summary, List<String> dependencies, NrrMarginHint nrrMarginHint )`
- `public record OutlookReport( boolean active, String inactiveReason, int officialMatches, int totalMatches, int requiredMatches, int cutoff, List<TeamOutlook> teams )`
- `private QualificationOutlookEngine()`
- `public static OutlookReport evaluate( Format format, PlayoffFormat playoffFormat, int outlookThresholdPct, int oversPerSide, PointsConfig pointsConfig, List<String> tieBreakers, DetailedStandings currentStandings, List<RemainingMatch> remainingMatches, int totalLeagueMatches, int officialLeagueMatches, Map<UUID, String> teamNames)`
- `static boolean canTeamQualify( int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup, int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers)`
- `private static boolean searchPassSubset( int n, int allowedPass, int[] basePts, int[] ceiling, int[] otherRem, List<int[]> otherEdges, List<Integer> canExceed, boolean[] alreadyUncapped, int winPts, int tiePts, int lossPts, boolean tieUsesLess)`
- `private static boolean searchAllowedSubsets( int startIdx, int chosen, int maxPass, List<Integer> ordered, boolean[] uncapped, int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, int[] otherRem, int winPts, int tiePts, int lossPts, boolean tieUsesLess)`
- `private static int flowDeficit( int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, int[] otherRem, boolean[] uncapped, int winPts, int lossPts)`
- `private static boolean canSatisfyWithTieFallback( int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, boolean[] uncapped, int winPts, int tiePts, int lossPts)`
- `static boolean isTeamGuaranteed( int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup, int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers)`
- `static boolean isTeamGuaranteedWithFixedResults( int x, int xPlannedWins, int xPlannedLosses, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup, int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers)`
- `private static boolean canPushKTeams( int kNeeded, List<Integer> candidates, Map<Integer, Integer> needMap, List<int[]> otherEdges, PointsConfig cfg)`
- `private static boolean searchPushSubset( int startIdx, int depth, int kNeeded, int[] chosen, List<Integer> candidates, Map<Integer, Integer> needMap, List<int[]> otherEdges, int spread, int tieSurplus)`
- `private static boolean subsetFeasible( int[] chosen, Map<Integer, Integer> needMap, List<int[]> otherEdges, int spread, int tieSurplus)`
- `private static boolean assignInternalEdges( int idx, List<int[]> edges, Map<Integer, Integer> pos, int[] remNeed, int spread, int tieSurplus)`
- `private static int indexOf(List<String> list, String item)`

### StandingsEngine
`public final class StandingsEngine`

League standings and NRR (BR-STD-01 to 06, C-10, C-12, C-13, C-74) and playoff-placeholder filling (BR-FIX-03/04, C-74). Points always rank first; {@code tieBreakerOrder} is then applied in order, among only the teams still level at each step (BR-STD-03); an unresolved level after every criterion (including a trailing {@code "RANDOM_DRAW"}) is returned in a stable order - BR-STD-06 leaves that to the organizer's recorded draw, which this pure engine doesn't perform.

- `public record PointsConfig(int win, int tie, int noResult, int loss)`
- `public record MatchNrrDetail( UUID matchId, UUID opponentId, String resultType, String outcomeCode, int runsScored, double ballsFaced, boolean allOutQuotaApplied, int runsConceded, double ballsBowled, boolean excludedFromNrr )`
- `public record DetailedTeamRow( TeamStandingsRow summary, int rank, int soWins, int soLosses, int woWins, int woLosses, String tiedGroupKey, boolean drawApplied, List<MatchNrrDetail> nrrDetails )`
- `public record DetailedStandings( List<DetailedTeamRow> rows, boolean hasUnresolvedTie, Map<String, List<UUID>> unresolvedTiedGroups )`
- `private StandingsEngine()`
- `public static List<TeamStandingsRow> table( List<OfficialMatchResult> results, PointsConfig config, List<String> tieBreakerOrder)`
- `public static DetailedStandings detailedTable( List<UUID> allTeamIds, List<OfficialMatchResult> results, PointsConfig config, List<String> tieBreakerOrder, Map<String, List<UUID>> recordedDraws)`
- `public static boolean hasUnresolvedCutoffTie(DetailedStandings standings, int cutoff)`
- `public static String tiedGroupKey(List<TeamStandingsRow> bucket)`
- `public static Map<UUID, UUID> fillPlayoffPlaceholders(List<TeamStandingsRow> table, String playoffFormat)`
- `private static double runRate(int runsTotal, double ballsTotal)`
- `private static List<List<TeamStandingsRow>> partitionByTieBreakers( List<TeamStandingsRow> group, List<String> criteria, List<OfficialMatchResult> results)`
- `private static int headToHeadWins(UUID teamId, List<TeamStandingsRow> group, List<OfficialMatchResult> results)`

### TeamStandingsRow
`public record TeamStandingsRow(`

One team's standings row (BR-STD-01/05). Ranking order is the order {@link StandingsEngine#table} returns.


### TieResolution
`public enum TieResolution`

How a tied match is resolved (BR-MAT-10, BR-SO-04/05).


### TieResolver
`public final class TieResolver`

Tie-policy resolution (BR-MAT-10, BR-SO-04/05). {@code tiePolicy} is {@code "DEFAULT"} or {@code "SUPER_OVER_FOR_EVERY_TIE"} (BR-MAT-10) and only changes LEAGUE behaviour: a knockout or playoff tie always tries a Super Over first, regardless of the league tie policy. {@code stage} is {@code "LEAGUE"}, {@code "PLAYOFF"} or {@code "KNOCKOUT"}.

- `private TieResolver()`
- `public static TieResolution resolve(String tiePolicy, String stage, boolean canPlayFurther)`


## package `com.bolibazz.tournament`

### AdminTournamentController
`public class AdminTournamentController`

Platform admin only (SecurityConfig): every tournament, no private data; permanent delete (C-64).

Mappings: REQUEST "/api/v1/admin/tournaments"; POST "/{tid}/delete"

- `public AdminTournamentController(LifecycleService lifecycle)`
- `public List<LifecycleService.AdminTournament> list(@RequestParam(required = false) UUID ownerId)`
- `public LifecycleService.AdminDeleteResult delete(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID tid, @RequestBody LifecycleService.AdminDeleteRequest body)`

### Codes
`public final class Codes`

Viewer codes and registration tokens. Viewer codes avoid look-alike characters (no 0/O/1/I/L).

- `public static String newViewerCode()`
- `public static String newRegistrationToken()`
- `public static Optional<String> normalizeViewerCode(String input)`

### DatabaseBackup
`public class DatabaseBackup`

Full database backup before a permanent delete (C-64). Runs the command in BOLIBAZZ_BACKUP_COMMAND, where {file} is replaced by the target file, e.g. {@code pg_dump --format=custom --file={file} postgresql://...}. With no command set, permanent delete is refused: nothing is deleted without a backup. shortcut: the command is split on spaces (no quoting); fine for pg_dump with a URL, revisit if paths need spaces.

- `public DatabaseBackup(@Value("$ …)`
- `public String run()`

### IdempotencyRepository
`public class IdempotencyRepository`

Idempotency keys for create requests: a retried or double-tapped "Create" returns the first result.

- `public record Entry(String requestHash, UUID tournamentId)`
- `public IdempotencyRepository(JdbcClient jdbc)`
- `public boolean claim(UUID actorId, UUID key, String requestHash)`
- `public Optional<Entry> find(UUID actorId, UUID key)`
- `public void complete(UUID actorId, UUID key, UUID tournamentId, int status)`

### ImageRepository
`public class ImageRepository`

Images stored in PostgreSQL (C-56). Every method takes the tournament ID (BR-ACC-02).

- `public record Image(UUID id, String mime, int width, int height, String sha256, byte[] content)`
- `public ImageRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID tournamentId, String kind, Image img)`
- `public Optional<Image> find(UUID tournamentId, UUID id)`
- `public void delete(UUID tournamentId, UUID id)`

### LifecycleService
`public class LifecycleService`

Archive, unarchive and delete (C-64).

- `public record AdminTournament(UUID id, String name, UUID ownerId, String ownerUsername, String status, String stage, Instant createdAt)`
- `public record AdminDeleteRequest(String confirmName, String reason)`
- `public record AdminDeleteResult(String exportFile, String backupFile)`
- `public LifecycleService(TournamentService tournaments, TournamentRepository rows, RulesRepository rules, PriceGroupRepository groups, TeamRepository teams, ImageRepository images, ScorerRepository scorers, ApplicantRepository applicants, UserRepository users, DatabaseBackup backup, JdbcClient jdbc, JsonMapper json, Audit audit, ViewerStreamHub streamHub, TransactionTemplate tx, @Value("$ …)`
- `public TournamentDetail setArchived(SessionUser user, UUID tid, boolean archived)`
- `public void deleteByOrganizer(SessionUser user, UUID tid)`
- `public List<AdminTournament> listAll(UUID ownerId)`
- `public AdminDeleteResult deleteByAdmin(UUID adminId, UUID tid, AdminDeleteRequest body)`

### LogoImages
`public final class LogoImages`

Turns an uploaded logo into a clean 256 x 256 image (LLD 4.5): type checked from the bytes, not the file name; centre-cropped; re-encoded, which drops all metadata (camera, location). shortcut: output is PNG, not WebP (Java has no built-in WebP encoder); ~20-60 KB per logo, fine for 32 teams.

- `public static ImageRepository.Image process(byte[] bytes)`
- `static int exifOrientation(byte[] bytes)`
- `static BufferedImage rotate(BufferedImage src, int orientation)`
- `static String sha256(byte[] b)`

### PriceGroupRepository
`public class PriceGroupRepository`

- `public record PriceGroup(UUID id, String name, int price, int version)`
- `public PriceGroupRepository(JdbcClient jdbc)`
- `public List<PriceGroup> list(UUID tournamentId)`
- `public void insert(UUID id, UUID tournamentId, String name, int price)`
- `public boolean update(UUID tournamentId, UUID id, String name, int price, int expectedVersion)`
- `public boolean delete(UUID tournamentId, UUID id)`

### RulesRepository
`public class RulesRepository`

- `public record Versioned(Rules rules, int version)`
- `public RulesRepository(JdbcClient jdbc)`
- `public void insert(UUID tournamentId, Rules r)`
- `public Optional<Versioned> find(UUID tournamentId)`
- `public boolean update(UUID tournamentId, Rules r, int expectedVersion)`
- `static Rules map(ResultSet rs) throws SQLException …)`

### ScorerController
`public class ScorerController`

Scorer API (role SCORER only). Strictly scoped to {@link ScorerUser#tournamentId()} (BR-ACC-03).

Mappings: REQUEST "/api/v1/scorer"; GET "/me"; GET "/fixtures"

- `public record ScorerHome(UUID tournamentId, String tournamentName, String username, String viewerCode)`
- `public ScorerController(ScorerService scorers, FixtureService fixtures)`
- `public ScorerHome me(@AuthenticationPrincipal ScorerUser scorer)`
- `public List<MatchView> fixtures(@AuthenticationPrincipal ScorerUser scorer)`

### ScorerRepository
`public class ScorerRepository`

The single scorer login of a tournament (BR-ACC-03, C-39).

- `public record ScorerRow(UUID id, UUID tournamentId, String username, String passwordHash, boolean mustChangePassword, String status, int credentialVersion)`
- `public ScorerRepository(JdbcClient jdbc)`
- `public Optional<ScorerRow> find(UUID tournamentId)`
- `public Optional<ScorerRow> findById(UUID id)`
- `public Optional<ScorerRow> findByUsername(String username)`
- `public boolean usernameTaken(String username)`
- `public void insert(UUID id, UUID tournamentId, String username, String hash)`
- `public int setPassword(UUID id, String hash, boolean mustChange)`
- `public void setStatus(UUID id, String status)`

### ScorerService
`public class ScorerService`

One scorer login per tournament, created and managed by the organizer (BR-ACC-03, BR-ACC-06, C-39).

- `public record Credentials(String username, String temporaryPassword)`
- `public record ScorerSignIn(ScorerRow scorer, String tournamentName)`
- `public ScorerService(TournamentService tournaments, TournamentRepository tournamentRows, ScorerRepository scorers, PasswordEncoder encoder, PasswordCheck passwords, Audit audit)`
- `public Credentials create(SessionUser user, UUID tid, String requestedUsername)`
- `public Credentials resetPassword(SessionUser user, UUID tid)`
- `public void setActive(SessionUser user, UUID tid, boolean active)`
- `public ScorerSignIn authenticate(String username, String password, String client)`
- `public int changePassword(UUID scorerId, String currentPassword, String newPassword)`
- `public String tournamentName(UUID tid)`
- `public String viewerCode(UUID tid)`

### SetupExtrasService
`public class SetupExtrasService`

Price groups (BR-SET-04) and team logos (LLD 4.5).

- `public record PriceGroupRequest(String name, Integer price)`
- `public SetupExtrasService(TournamentService tournaments, PriceGroupRepository groups, RulesRepository rules, TeamRepository teams, ImageRepository images, Audit audit)`
- `public List<PriceGroup> listGroups(SessionUser user, UUID tid)`
- `public PriceGroup addGroup(SessionUser user, UUID tid, PriceGroupRequest body)`
- `public PriceGroup updateGroup(SessionUser user, UUID tid, UUID groupId, PriceGroupRequest body, int expectedVersion)`
- `public void deleteGroup(SessionUser user, UUID tid, UUID groupId)`
- `public TeamView setLogo(SessionUser user, UUID tid, UUID teamId, byte[] upload)`
- `public TeamView removeLogo(SessionUser user, UUID tid, UUID teamId)`
- `public ImageRepository.Image logo(SessionUser user, UUID tid, UUID teamId)`
- `public ImageRepository.Image logoOf(UUID tid, TeamRepository.TeamRow team)`

### Snapshots
`public class Snapshots`

Reusable settings (C-59, BR-SET-10): rules, price groups and optionally team names, codes and logos. Never players, payments, scores or access credentials (AC-SET-03).

- `public record Logo(String mime, int width, int height, String sha256, byte[] content)`
- `public record TeamSpec(int position, String name, String shortCode, Logo logo)`
- `public record GroupSpec(String name, int price)`
- `public record Snapshot(Rules rules, List<GroupSpec> priceGroups, List<TeamSpec> teams)`
- `public Map<String, Integer> groupPrices()`
- `public Snapshots(RulesRepository rules, PriceGroupRepository groups, TeamRepository teams, ImageRepository images, JsonMapper json)`
- `public static Snapshot defaults()`
- `public Snapshot ofTournament(UUID tid, boolean includeTeams)`
- `public String rulesJson(Rules r)`
- `public String groupsJson(List<GroupSpec> g)`
- `public String teamsJson(List<TeamSpec> t)`
- `public Snapshot fromTemplate(String rulesJson, String groupsJson, String teamsJson, boolean includeTeams)`

### TeamRepository
`public class TeamRepository`

Team rows. Every method takes the tournament ID (BR-ACC-02).

- `public record TeamRow(UUID id, UUID tournamentId, int position, String name, String shortCode, int version, UUID logoImageId, String logoSha)`
- `public boolean hasDefaultName()`
- `public TeamRepository(JdbcClient jdbc)`
- `public List<TeamRow> list(UUID tournamentId)`
- `public Optional<TeamRow> find(UUID tournamentId, UUID teamId)`
- `public void insert(UUID id, UUID tournamentId, int position, String name, String shortCode)`
- `public void insert(UUID id, UUID tournamentId, int position, String name, String shortCode, UUID logoImageId)`
- `public void deleteAbove(UUID tournamentId, int position)`
- `public void setLogo(UUID tournamentId, UUID teamId, UUID imageId)`
- `public boolean rename(UUID tournamentId, UUID teamId, String name, String shortCode, int expectedVersion)`

### TemplateController
`public class TemplateController`

My settings templates (LLD 4.3a). Another organizer's template is "not found".

Mappings: REQUEST "/api/v1/templates"; GET "/{id}"; PATCH "/{id}"; DELETE "/{id}"

- `public record RenameRequest(String name)`
- `public TemplateController(TemplateService templates)`
- `public List<TemplateService.TemplateSummary> list(@AuthenticationPrincipal SessionUser user)`
- `public TemplateService.TemplateSummary get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id)`
- `public TemplateService.TemplateSummary rename(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id, @RequestBody RenameRequest body)`
- `public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id)`

### TemplateRepository
`public class TemplateRepository`

Settings templates, owned by an organizer. Every method takes the owner ID.

- `public record TemplateRow(UUID id, String name, String rules, String priceGroups, String teams, Instant updatedAt, int version)`
- `public TemplateRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID ownerId, String name, String rules, String groups, String teams)`
- `public List<TemplateRow> list(UUID ownerId)`
- `public Optional<TemplateRow> find(UUID ownerId, UUID id)`
- `public boolean nameTaken(UUID ownerId, String name, UUID excluding)`
- `public boolean rename(UUID ownerId, UUID id, String name)`
- `public boolean delete(UUID ownerId, UUID id)`

### TemplateService
`public class TemplateService`

Named settings templates (C-59). Deleting a template never affects tournaments created from it.

- `public record TemplateSummary(UUID id, String name, String summary, boolean includesTeams, Instant updatedAt)`
- `public record SaveRequest(String name, Boolean includeTeams)`
- `public TemplateService(TournamentService tournaments, TemplateRepository templates, Snapshots snapshots, Audit audit)`
- `public TemplateSummary saveFromTournament(SessionUser user, UUID tid, SaveRequest body)`
- `public List<TemplateSummary> list(SessionUser user)`
- `public TemplateSummary get(SessionUser user, UUID id)`
- `public TemplateSummary rename(SessionUser user, UUID id, String newName)`
- `public void delete(SessionUser user, UUID id)`
- `static ApiException notFound()`

### TournamentController
`public class TournamentController`

Organizer API for module 1 (LLD §4.3 to §4.6). Ownership is checked in the service on every call.

Mappings: REQUEST "/api/v1/tournaments"; GET "/{tid}"; PATCH "/{tid}"; GET "/{tid}/progress"; GET "/{tid}/rules"; POST "/{tid}/rules/preview"; PUT "/{tid}/rules"; GET "/{tid}/teams"; PATCH "/{tid}/teams/{teamId}"; GET "/{tid}/access"; POST "/{tid}/access/viewer-code/regenerate"; POST "/{tid}/archive"; POST "/{tid}/unarchive"; DELETE "/{tid}"; POST "/{tid}/save-as-template"; GET "/{tid}/price-groups"; POST "/{tid}/price-groups"; PATCH "/{tid}/price-groups/{groupId}"; DELETE "/{tid}/price-groups/{groupId}"; PUT value = "/{tid}/teams/{teamId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE; DELETE "/{tid}/teams/{teamId}/logo"; GET "/{tid}/teams/{teamId}/logo"; POST "/{tid}/access/scorer"; POST "/{tid}/access/scorer/reset-password"; POST "/{tid}/access/scorer/disable"; POST "/{tid}/access/scorer/enable"

- `public record ScorerCreateRequest(String username)`
- `public TournamentController(TournamentService service, SetupExtrasService extras, ScorerService scorers, TemplateService templates, LifecycleService lifecycle)`
- `public List<TournamentSummary> list(@AuthenticationPrincipal SessionUser user, @RequestParam(required = false) String status)`
- `public ResponseEntity<TournamentDetail> create(@AuthenticationPrincipal SessionUser user, @RequestHeader("Idempotency-Key") String idempotencyKey, @RequestBody CreateTournamentRequest body)`
- `public TournamentDetail get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public TournamentDetail rename(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody RenameRequest body)`
- `public Progress progress(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public ResponseEntity<RulesView> rules(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public Preview preview(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody Rules draft)`
- `public ResponseEntity<RulesView> saveRules(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestHeader("If-Match") String ifMatch, @RequestParam(defaultValue = "false") boolean confirmTeamRemoval, @RequestBody Rules draft)`
- `public List<TeamView> teams(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public TeamView updateTeam(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId, @RequestHeader("If-Match") String ifMatch, @RequestBody TeamUpdateRequest body)`
- `public AccessView access(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public AccessView regenerate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public TournamentDetail archive(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public TournamentDetail unarchive(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public TemplateService.TemplateSummary saveAsTemplate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody TemplateService.SaveRequest body)`
- `public List<PriceGroupRepository.PriceGroup> priceGroups(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public PriceGroupRepository.PriceGroup addPriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody SetupExtrasService.PriceGroupRequest body)`
- `public PriceGroupRepository.PriceGroup updatePriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID groupId, @RequestHeader("If-Match") String ifMatch, @RequestBody SetupExtrasService.PriceGroupRequest body)`
- `public ResponseEntity<Void> deletePriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID groupId)`
- `public TeamView setLogo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId, @RequestParam("file") MultipartFile file) throws IOException …)`
- `public TeamView removeLogo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId)`
- `public ResponseEntity<byte[]> logo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId)`
- `public ScorerService.Credentials createScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody(required = false) ScorerCreateRequest body)`
- `public ScorerService.Credentials resetScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public AccessView disableScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`
- `public AccessView enableScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid)`

### TournamentDtos
`public final class TournamentDtos`

API records for module 1 (LLD §4). Entities never leave the service layer.

- `public record Source(String type, UUID id)`
- `public record CreateTournamentRequest(String name, Source source, Boolean includeTeams)`
- `public record RenameRequest(String name)`
- `public record NextStep(String label, String link)`
- `public record TournamentSummary(UUID id, String name, String status, String stage, NextStep nextStep)`
- `public record TournamentDetail(UUID id, String name, String status, String stage, Instant createdAt, LockPolicy.Milestones milestones, int version)`
- `public record RulesView(Rules rules, int version, Map<String, LockPolicy.Lock> locks, Impact impact, List<Violation> warnings)`
- `public record Preview(Impact impact, List<Violation> violations, List<Violation> warnings, Map<String, List<Object>> changes)`
- `public record TeamView(UUID id, int position, String name, String shortCode, int version, String logoUrl)`
- `public record TeamUpdateRequest(String name, String shortCode)`
- `public record ScorerView(String username, String status)`
- `public record AccessView(String viewerCode, String registrationUrl, ScorerView scorer)`
- `public record ProgressItem(String key, String label, boolean done, String detail, String link)`
- `public record Progress(List<ProgressItem> items, NextStep nextStep)`

### TournamentRepository
`public class TournamentRepository`

Tournament rows. Every read of an organizer's tournament takes the owner ID as well (BR-ACC-02): there is deliberately no "find by ID alone" method.

- `public TournamentRepository(JdbcClient jdbc)`
- `public void insert(UUID id, UUID ownerId, String name, String viewerCode, String registrationToken, UUID copiedFrom)`
- `public Optional<TournamentRow> findOwned(UUID id, UUID ownerId)`
- `public Optional<TournamentRow> findOwnedForUpdate(UUID id, UUID ownerId)`
- `public List<TournamentRow> listByOwner(UUID ownerId, String status)`
- `public Optional<TournamentRow> findByViewerCode(String code)`
- `public Optional<TournamentRow> findByRegistrationToken(String token)`
- `public Optional<String> findName(UUID id)`
- `public boolean nameTaken(UUID ownerId, String name, UUID excludingId)`
- `public boolean viewerCodeExists(String code)`
- `public boolean registrationTokenExists(String token)`
- `public void updateViewerCode(UUID id, UUID ownerId, String code)`
- `public void rename(UUID id, UUID ownerId, String name)`
- `public void markFirstPaymentVerified(UUID id)`
- `public void markAuctionStarted(UUID id)`
- `public void clearAuctionStarted(UUID id)`
- `public void markFirstOfficialLeagueResult(UUID id)`
- `public void markFirstOfficialResult(UUID id)`
- `public void setStatus(UUID id, UUID ownerId, String status)`
- `public void delete(UUID id)`
- `public List<TournamentRow> listAll(UUID ownerId)`
- `public Optional<TournamentRow> findAny(UUID id)`
- `public Optional<TournamentRow> findAnyForUpdate(UUID id)`
- `static TournamentRow map(ResultSet rs, int n) throws SQLException …)`

### TournamentRow
`public record TournamentRow(UUID id, UUID ownerId, String name, String status, String viewerCode,`

- `public boolean archived()`
- `public String stage()`

### TournamentService
`public class TournamentService`

Organizer-side tournament operations. Every method starts by resolving the tournament through {@link #owned(SessionUser, UUID)}: someone else's tournament is reported as "not found" (404), never 403, so its existence isn't revealed (LLD §3.5).

- `public TournamentService(TournamentRepository tournaments, RulesRepository rules, TeamRepository teams, IdempotencyRepository idempotency, PriceGroupRepository groups, ImageRepository images, TemplateRepository templates, ScorerRepository scorers, Snapshots snapshots, Audit audit, ViewerStreamHub streamHub, @Value("$ …)`
- `public TournamentDetail create(SessionUser user, CreateTournamentRequest body, UUID idempotencyKey)`
- `public List<TournamentSummary> list(SessionUser user, String status)`
- `public TournamentDetail get(SessionUser user, UUID tid)`
- `public TournamentDetail rename(SessionUser user, UUID tid, String newName)`
- `public Progress progress(SessionUser user, UUID tid)`
- `public RulesView getRules(SessionUser user, UUID tid)`
- `public Preview preview(SessionUser user, UUID tid, Rules draft)`
- `public RulesView saveRules(SessionUser user, UUID tid, Rules draft, int expectedVersion, boolean confirmTeamRemoval)`
- `public List<TeamView> teams(SessionUser user, UUID tid)`
- `public TeamView updateTeam(SessionUser user, UUID tid, UUID teamId, TeamUpdateRequest body, int expectedVersion)`
- `public AccessView access(SessionUser user, UUID tid)`
- `public AccessView regenerateViewerCode(SessionUser user, UUID tid)`
- `public TournamentRow owned(SessionUser user, UUID tid)`
- `public TournamentRow ownedForUpdate(SessionUser user, UUID tid)`
- `public static ApiException notFound()`
- `static String letters(int n)`
- `static TournamentDetail detail(TournamentRow t)`
- `static LockPolicy.Milestones milestones(TournamentRow t)`
- `static TeamView teamView(TeamRow t)`
- `public static void requireNotArchived(TournamentRow t)`
- `static ApiException nameTaken(String name)`
- `static String cleanName(String raw)`


## package `com.bolibazz.tournament.rules`

### Impact
`public record Impact(`

Derived numbers shown in the Impact panel (LLD §5.3). Fields are null when the inputs they need are missing, or when they don't apply to the format (for example league matches in a knockout-only tournament).

- `public record Range(int min, int max)`
- `public record RolePool(Range batsman, Range bowler, Range allRounder)`

### ImpactCalculator
`public final class ImpactCalculator`

Pure calculation of the impact numbers (LLD §5.3). Shared by preview and save, so both always agree.

- `private ImpactCalculator()`
- `public static Impact calculate(Rules r)`
- `public static Integer bowlersNeeded(Rules r)`
- `static int knockoutRounds(int teams)`
- `public static Map<String, List<Object>> changes(Impact saved, Impact draft)`
- `private static void diff(Map<String, List<Object>> out, String key, Object before, Object after)`
- `private static boolean allPresent(Object... values)`

### LockPolicy
`public final class LockPolicy`

Lock matrix (LLD §6, BR-SET-11c). Milestone timestamps are set once by later modules and never cleared.

- `public record Milestones(Instant auctionStartedAt, Instant firstTossAt, Instant firstPaymentVerifiedAt, Instant firstOfficialLeagueResultAt, Instant firstOfficialResultAt)`
- `public record Lock(boolean locked, String reason)`
- `private LockPolicy()`
- `public static Map<String, Lock> locks(Milestones m)`
- `public static List<Violation> check(Rules saved, Rules draft, Milestones m)`
- `public static Map<String, Object> values(Rules r)`
- `private static void add(Map<String, Lock> out, Set<String> fields, Instant at, String event)`

### Rules
`public record Rules(`

All tournament settings (BR-SET-01 to 08, LLD §3.3). Boxed types so a missing value is reported as a violation instead of silently becoming 0. Plain Java: no Spring or database code.

- `public enum Format`
- `public enum BowlingPatternType`
- `public enum SoloRunCounting`
- `public enum TiePolicy`
- `public enum RoundRobin`
- `public enum PlayoffFormat`
- `public enum Refund`
- `public static Rules defaults()`
- `public Rules withTeamCount(int n)`

### RulesValidator
`public final class RulesValidator`

Blocking rules V-01 to V-09 and warnings W-01, W-05 (LLD §5). Pure Java, so the preview and the save enforce exactly the same thing. V-10 (locks) and V-11 (team names) are checked by the service.

- `public record Result(List<Violation> violations, List<Violation> warnings)`
- `public boolean valid()`
- `private RulesValidator()`
- `public static Result validate(Rules r)`
- `public static Result validate(Rules r, Map<String, Integer> groupPrices)`
- `private static boolean required(Rules r, List<Violation> v)`
- `private static void teams(Rules r, List<Violation> v)`
- `private static void squadAndMatch(Rules r, List<Violation> v)`
- `private static void roles(Rules r, List<Violation> v)`
- `private static boolean role(List<Violation> v, String prefix, String label, int min, int max)`
- `private static void money(Rules r, Map<String, Integer> groups, List<Violation> v, List<Violation> w)`
- `private static boolean positive(List<Violation> v, String field, String label, int value)`
- `private static void topups(Rules r, List<Violation> v)`
- `private static void bowling(Rules r, List<Violation> v, List<Violation> w)`
- `private static void league(Rules r, List<Violation> v)`
- `static String fmt(long n)`


## package `com.bolibazz.viewer`

### PostgresStreamBroadcaster
`public class PostgresStreamBroadcaster`

Multi-instance SSE relay backed by PostgreSQL {@code LISTEN / NOTIFY}. Publishes committed tournament events to all app instances and feeds local {@link ViewerStreamHub} emitters.

- `public record Envelope(UUID tid, StreamEvent event)`
- `public PostgresStreamBroadcaster(DataSource dataSource, JdbcClient jdbc, ViewerStreamHub hub, JsonMapper json)`
- `public void broadcast(UUID tid, StreamEvent event)`

### TournamentEventRepository
`public class TournamentEventRepository`

Per-tournament ordered event log for SSE replay (C-55, V010).

- `public record EventRow(UUID id, UUID tournamentId, long seq, String scope, UUID matchId, String eventType, String payloadJson, Instant createdAt)`
- `public TournamentEventRepository(JdbcClient jdbc)`
- `public long nextSeq(UUID tid)`
- `public void insert(UUID id, UUID tid, long seq, String scope, UUID matchId, String eventType, String payloadJson)`
- `public List<EventRow> listAfter(UUID tid, long afterSeq, int limit)`
- `public long latestSeq(UUID tid)`

### TournamentEventService
`public class TournamentEventService`

Records per-tournament live events in DB and notifies {@link ViewerStreamHub} only after commit (C-55). Payloads never carry private data (AGENTS rule 3).

- `public TournamentEventService(TournamentEventRepository repo, ViewerStreamHub hub, PostgresStreamBroadcaster broadcaster, JsonMapper json)`
- `public void publish(UUID tid, String scope, UUID matchId, String eventType, Map<String, Object> payload)`
- `public void afterCommit()`
- `public SseEmitter subscribe(UUID tid, Long afterSeq)`

### ViewerCodeGuard
`public class ViewerCodeGuard`

Centralizes per-client rate limiting for failed viewer-code lookups. Only wrong codes are limited; valid codes are always served so spectators sharing venue Wi-Fi aren't blocked.

- `public ViewerCodeGuard(ViewerService viewerService, @Qualifier("viewerCodeLimiter") FailureRateLimiter limiter)`
- `public UUID resolve(String code, HttpServletRequest request)`
- `public <T> T run(HttpServletRequest request, Supplier<T> action)`

### ViewerController
`public class ViewerController`

Public viewer endpoints. No session, no account: the viewer code is the only key, so regenerating it cuts off old links at once (AC-ACC-05). Failed lookups are rate-limited per client address.

Mappings: REQUEST "/api/v1/viewer"; POST "/resolve"; GET "/{code}"; GET "/{code}/teams/{position}/logo"; GET "/{code}/applicants/{id}/photo"

- `public record ResolveRequest(String code)`
- `public ViewerController(ViewerService viewer, ViewerCodeGuard guard, ApplicantService applicants)`
- `public ViewerService.Resolved resolve(@RequestBody ResolveRequest body, HttpServletRequest request)`
- `public ResponseEntity<ViewerService.PublicSummary> summary(@PathVariable String code, HttpServletRequest request)`
- `public ResponseEntity<byte[]> logo(@PathVariable String code, @PathVariable int position, HttpServletRequest request)`
- `public ResponseEntity<byte[]> applicantPhoto(@PathVariable String code, @PathVariable UUID id, HttpServletRequest request)`

### ViewerService
`public class ViewerService`

Read-only public access by viewer code (BR-ACC-04/05/07). Responses are built from an explicit allow-list of public fields: no owner, contact details, fees, refunds, registration token or top-up cash amounts.

- `public record Resolved(UUID tournamentId, String tournamentName)`
- `public record PublicTeam(int position, String name, String shortCode, String logoUrl)`
- `public record PublicSummary(String tournamentName, String status, String stage, String format, String roundRobin, String playoffFormat, int teamCount, int squadSize, int playingSide, int oversPerSide, int purse, int basePrice, int minIncrement, Impact impact, List<PublicTeam> teams, Instant asOf)`
- `public ViewerService(TournamentRepository tournaments, RulesRepository rules, TeamRepository teams, SetupExtrasService extras)`
- `public Resolved resolve(String rawCode)`
- `public PublicSummary summary(String rawCode)`
- `public ImageRepository.Image logo(String rawCode, int position)`
- `static ApiException invalidCode()`

### ViewerStreamController
`public class ViewerStreamController`

Public SSE live-update endpoint (C-55, 02-technical-architecture §6): replays missed events by {@code Last-Event-ID} or {@code ?afterSeq=} and keeps connections open on virtual threads.

Mappings: REQUEST "/api/v1/viewer/{code}"; GET path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE

- `public ViewerStreamController(ViewerCodeGuard guard, TournamentEventService events)`
- `public SseEmitter stream( @PathVariable String code, @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId, @RequestParam(value = "afterSeq", required = false) Long afterSeq, HttpServletRequest request)`

### ViewerStreamHub
`public class ViewerStreamHub`

In-memory SSE hub per tournament (C-55, 02-technical-architecture §6): replays missed events or sends {@code SNAPSHOT_REQUIRED}, pushes committed updates, and sends a 25 s heartbeat comment.

- `public record StreamEvent(long seq, String scope, UUID matchId, String eventType, Map<String, Object> payload, Instant at)`
- `public ViewerStreamHub()`
- `public void shutdown()`
- `public SseEmitter subscribe(UUID tid, long afterSeq, long latestSeq, List<StreamEvent> backlog, boolean snapshotRequired)`
- `public void disconnectAll(UUID tid)`
- `public void publish(UUID tid, StreamEvent ev)`
