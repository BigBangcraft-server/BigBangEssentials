# Public Gems integration API

The supported cross-mod contract is `BigBangEssentialsApi.gemsIntegration()` and the types in `com.pedrodalben.bigbangessentials.api.gems`.

`GemsProviderSnapshot` separates configured, enabled, database-ready, capabilities, and provider state. A provider is usable only in `READY`. `WAITING_FOR_DATABASE` and `TEMPORARILY_UNAVAILABLE` are retryable; `DISABLED`, `FAILED`, and `SHUTTING_DOWN` must be surfaced to the caller.

`reserveAsync`, `renewAsync`, `captureAsync`, `releaseAsync`, `balanceAsync`, and reservation lookup return `CompletableFuture`. Implementations may use the database executor, but callers must never block the Minecraft server thread. Requests require bounded source/purpose identifiers and stable idempotency keys. A repeated key with the same fingerprint returns the original result; a different fingerprint returns `IDEMPOTENCY_CONFLICT`.

The API version remains `1`: this is an additive, source-compatible facade. Consumers must not import `GemsManager`, `DatabaseGemsService`, persistence classes, or internal database configuration.

For MySQL 8 deployments, the bundled Connector/J configuration explicitly permits public-key retrieval for non-TLS authentication. Production deployments should still use verified TLS where available.

## Permanent cosmetics and event awards

The [wing collection contract](../modules/gems/INTEGRACAO_ASAS.md) adds a read-only API for cosmetic ownership. Prefer `GemsApi.wingsAsync(UUID)` and revalidate the player session on the server thread before updating the client. An entitlement only identifies a permanent appearance. It confers no flight privileges.

Only the server shop initiates cosmetic purchases. Its successful debit is also the durable ownership record. A reservation capture followed by an independent grant would leave a crash window. Never run a second grant, reservation or compensation command from the rendering mod.

Trusted server event integrations can call `com.pedrodalben.bigbangessentials.economy.gems.shop.GemShop.awardEventAsync(UUID, long, String)` with a persisted, globally unique award reference. Validate eligibility on the server and reuse the same award reference on retry. Do not take the amount or reference from a client packet.
