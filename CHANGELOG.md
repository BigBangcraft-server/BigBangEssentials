# Changelog

All notable changes to the BigBangEssentials project will be documented in this file.

## Unreleased

- Build Fabric and NeoForge for 1.21.1 and Forge for 1.20.1 on GitHub release publication. Attach the three JARs after a successful build and allow manual builds without publishing.

- Recognize BigBangGyms 0.5.12 for wing benefits. Keep both conquest vetoes and reject unrecognized versions.

- Add optional wardrobe cards and per-category purchase gates in the gem shop. Check permanent hat, backpack and effect receipts against the approved price and ID. Existing wing offers and EasyVIP checkout remain independent.

- In the player list, enable `combineRoleTags` with `{tag}{name}{afk}` to combine role, authorized selected tag, VIP and current Magnata. Set `hiddenTitles` to the formatted labels without colors (e.g. `["[Iniciante]"]`). Chat and overhead names retain their own formats.

- Expose optional gem gallery v2 presentation on Fabric. Preserve v1 slots, purchase validation and the vanilla view. Distinguish paused Safari redemptions from missing prices.

- Add [opt-in faster leaf decay](docs/leaf-decay.md) on Fabric servers for unsupported natural leaves outside protected areas.

- Add an opt-in server allowlist for the signed wing_01 visual pilot. No new store product or entitlement.

- Prevent fishing rods from hooking or pulling players when either player is in a Fabric noPush region, including existing lines crossing the boundary.

- Add per-ID multiplayer wing benefits with individual receipt checks, approved spawn bands and combat vetoes. Ranked fishing and payments remain unchanged.
- Stage 23 permanent head models with an optional server-side skill bonus. Both receipt backends require exactly 15 gems for a known head ID. Expanded preview, sales and bonuses remain off. Salvage and Smelting are excluded from classic XP. A separate opt-in practice rate is available only for their own local practice balances.

- Fabric staging only. Disabled backpack storage ties each paid 25-gem wardrobe bag to 54 player-bound slots. Includes stable /mochila numbering, activity checks and single-file inventory transfers. See [storage checks](docs/mochila-storage.md).

- Staging only. Add an opt-in, operator-authorized withdrawal path for permanently revoked backpacks. [Recovery protocol](docs/mochila-recovery.md). No financial operations.

- Keep the swim trial warm during the brief transition from land to active swimming. Suspend the grant until the server confirms the pose, equipment and a new receipt.

- Expire individual wing trial proofs within four game ticks or 200 ms from request dispatch and reject foreign Poké Ball impacts on private wild Pokémon. No activation change.

- Record the private Fabric integration checks for Jade and Eclipse and provide a two-wing trial filter. No runtime or sales change.

- Allow isolated wing trials to narrow the eligible models with trialWings. Existing entitlement, activity, ranking and sales checks still apply.

- Added isolated Fabric game checks for thirteen personal wing effects, receipt-backed reconnects, activity restrictions and leaderboard exclusions. No change to activation or prices.

- Isolate staging receipt and notification queues, check buyer revocations per request and verify the MySQL server certificate. Add a sandbox-only signed redelivery test and offline route checks. No change to the standard mod or VIP.

- Add an opt-in Fabric trial for Jade position weights at 16–32 blocks and Eclipse shiny odds at 16–64 blocks. Keep the ten-block default and sales unchanged. See tools/wing-perks/BANDS-FABRIC.md.

- Separate staging tool for read-only buyer receipts with client certificate authentication, package prices and HTTPS forwarding to the sandbox Orders handler. No public route or live payments.

- Opt-in Fabric sandbox for five gem packs, private Pix map, signed order notifications, reconciliation and idempotent SQL credit. Standard builds keep the preview and omit the payment module. No real payments.

- Fabric wing trial. Added owner-scoped natural position selection and shiny rolls within ten blocks. Active incense and unknown influences veto the bonus. No extra spawns or global rate changes. Disabled by default.

- Fabric trial only. Added server handling for rod wait time, swimming, plain rockets, Cobbreeding egg timers, mature crops, accidental falls, failed basic balls, wild catch rate and solo wild victory XP. The tester must be excluded when BigBangLeaderboards is installed. No live perk sales or activation.

- Fabric lab only. Added an opt-in single-player trial for sprint exhaustion, natural healing, pickaxe mining and walking. Requires a verified receipt, a safe area, PvP off and sales closed. Disabled by default. No perks advertised or granted by the storefront.

- Staging only. Trainer storefront for 15 paid wings, personal Safari boosters and combo receipts. Preserves the TAB fix. The 15 wing benefits are disabled. Head, bag and four effect slots are reserved pending authorization and pricing. Pix is preview-only and booster purchases default to disabled. The retired Andorinha grants no flight.

- Fabric 1.21.1. Send ranked TAB names and VIP suffixes through the vanilla display-name packet, refresh LuckPerms metadata and sort by scoreboard team without removing player entries.

- Fabric 1.21.1. The shop separates inventory sales from categories. Players can select types across pages, review the total and cancel or confirm. Changed offers and inventory contents clear the selection.

- Fabric 1.21.1, build 1625. Combines the native Porto sidebar and tracked missions with server-side FTB region rules, permanent wing receipts and Gyms-compatible inventory sales. Gem storefront and web credits default to disabled. Existing entitlements remain readable.

- Fabric: optional [per-connection collision rules](docs/regions-native.md) for regions on existing clients. Mixed teams are skipped to preserve unrelated collisions.

- Fabric: opt-in per-world region rules for food exhaustion, fall damage and player contact. Supports server-owned FTB claims and explicit chunk areas, admin diagnostics and atomic reloads. Use nativeCollision for server-side filtering without a regional Addons patch. See [regions](docs/regions.md).

- Development only. The existing Gems wallet now opens a server-side shop at `/gemas` with available balance, history, categories and purchase confirmation. The 15 permanent wing cosmetics (`wing_01` through `wing_15`) start at 50 gems each. The names match the Addons collection. The shop checks the live Addons wing channel before offering a skin and again before charging. Older clients receive an update prompt and retain access to the wallet and other products. The free Andorinha follows the same flight rules.
- A successful debit doubles as the permanent ownership receipt. Concurrent MySQL retries read the current receipt after locking the account. Web delivery is restricted to a sandbox contract and local fixtures. No real sale or deployment.

- Builds 1612 and 1613 are incompatible with the required BigBangGyms AdminShopGate mixin. Do not install them. The fix restores the single four-argument transaction method for ordinary purchases and sales as well as confirmed inventory sales. The per-product queue remains shared and each confirmed sale retains its own immutable quote.
- Inventory sales add a server-side review to the money shop and `/sellall`. Confirm one group or all eligible groups at the displayed price. Uses the existing shop permission and product restrictions.
- The two recognized shop layouts get a backup before the new button is added. Custom menus remain unchanged. Existing Worth commands and client versions are unaffected.

- PokéMarket separates search filters from listings, preserves the selected page when returning from purchase review, and shows match counts and valid page controls. Optional phone layout hints also separate navigation from destinations and market records.
- The server backs up recognized original browse, detail and species menus before migrating. Review custom YAML separately. No purchase protocol or database schema changes.

## [1.0.2.7] - 2026-06-28

### Added (P0 Remediation)
- **12/12 Crash failpoints:** Extended `GemsPersistenceFailpoint` to 12 constants covering the full mutation lifecycle (BEFORE_AFTER_WRITE_TEMP, BEFORE_AFTER_ATOMIC_MOVE, BEFORE_AFTER_CACHE_SWAP, BEFORE_AFTER_APPEND_LEDGER, BEFORE_AFTER_IDEMPOTENCY_REGISTRY_UPDATE, BEFORE_AFTER_EVENT_PUBLISH).
- **Comprehensive crash injection tests:** `GemCrashInjectionTest` now tests all 12 failpoints with full restart+recovery verification. No gem loss or duplication detected in any scenario.
- **All 12 concurrency scenarios:** `GemReservationConcurrencyTest` expanded from 4 to 12 scenarios, including concurrent reserve+debit, reserve+admin take, renew+expire, shutdown+reserve, shutdown+capture, and idempotency key collision in parallel.
- **IdempotencyRecords persisted in GemsState:** Every mutation now writes an `IdempotencyPersistedRecord` to `nextState.idempotencyRecords` before disk save. Idempotency survives crashes even without ledger.
- **PendingAuditEntries for ledger recovery:** Every mutation records a `PendingAuditEntry` in state before disk save. If ledger append fails, the next boot's `recover()` reconciles the pending entry.
- **`checkIdempotencyWithStateFallback()`:** New method checks in-memory registry first, then falls back to persisted `idempotencyRecords` in `currentState`. Release and renew now use it.
- **`GemReleaseRequest.idempotencyKey`:** Added `idempotencyKey`, `source`, `purpose`, `externalReference`, `metadata` fields.
- **`GemRenewRequest.idempotencyKey`:** Added `idempotencyKey`, `lease`, `source`, `purpose`, `externalReference`, `metadata` fields.
- **Admin reset uses config.startingBalance:** `executeAdminReset` now reads `getConfig().balances.startingBalance` instead of hardcoded `fallbackStarting = 0`.
- **Command execution tests:** `GemBalanceServiceTest` expanded with 10 new tests exercising real command logic via `GemsManager`.
- **Total tests:** 148 (17 new).

### Changed
- **Mutation order updated:** All operations now write `idempotencyRecords` and `pendingAuditEntries` to state before disk save. Ledger append is moved after cache swap.
- **Recovery protocol enhanced:** Boot recovery now reconciles `pendingAuditEntries`, rebuilds idempotency registry from 3 sources (state → ledger → active reservations).
- **Release and Renew are now fully idempotent by key** in addition to existing status-based idempotency.

### Fixed
- Idempotency loss on crash between state save and ledger append (A12 HIGH).
- Release without idempotencyKey preventing safe crash retry (A6 MEDIUM).
- Renew without idempotencyKey preventing safe crash retry (A8 MEDIUM → promoted to MEDIUM in P0).
- Insufficient crash injection coverage (A4, A5 HIGH).
- Incomplete concurrency test coverage (A7 MEDIUM).
- Admin reset ignoring config.startingBalance (A9 MEDIUM).

## [1.0.2.6] - 2026-06-27

### Added
- **Gems Wallet Crash Injection framework:** Injected `checkFailpoint(...)` hooks throughout transaction phases.
- **GemCrashInjectionTest:** Integrated a suite of JUnit tests utilizing failpoints to assert correct recovery behaviors.
- **Gems Concurrency validation:** Expanded `GemReservationConcurrencyTest` to verify concurrent capture/release, concurrent multiple captures, and concurrent multiple releases.

### Changed
- **Copy-on-Write (CoW) Persistence Pattern:** Refactored state mutations in `GemsManager` to utilize a Copy-on-Write clone-and-swap pattern, eliminating any possibility of memory/disk cache divergence during write failures.
- **Brigadier Admin Commands safety:** Required explicit literal `"confirm"` suffix on manual release commands to prevent accidental operator clicks.
- **Idempotency Key Conflict handling:** Strict payload validation check added for duplicate idempotency key requests, returning `IDEMPOTENCY_CONFLICT` on mismatched payloads.

### Fixed
- Cache/Disk state divergence in Gems Manager transactions.
- Lack of confirmation for manual reservation release.
- Missing parameter count on concurrent release requests.
