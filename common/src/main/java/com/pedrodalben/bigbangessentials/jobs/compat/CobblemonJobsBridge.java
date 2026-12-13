package com.pedrodalben.bigbangessentials.jobs.compat;

import com.pedrodalben.bigbangessentials.jobs.JobAction;
import com.pedrodalben.bigbangessentials.jobs.JobActionContext;
import com.pedrodalben.bigbangessentials.jobs.JobActionType;
import com.pedrodalben.bigbangessentials.jobs.pipeline.JobActionPublisher;
import com.pedrodalben.bigbangessentials.jobs.researcher.CaptureCorrelationService;
import com.pedrodalben.bigbangessentials.util.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class CobblemonJobsBridge implements OptionalJobsIntegration {
    private static final Logger LOGGER = LoggerFactory.getLogger(CobblemonJobsBridge.class);
    private static final String MOD_ID = "cobblemon";

    private volatile IntegrationStatus status;
    private final AtomicBoolean initialized = new AtomicBoolean(false);
    private volatile Object subscriptionHandle;
    private volatile Object berrySubscriptionHandle;

    @Override
    public String integrationId() { return "cobblemon_base"; }

    @Override
    public String requiredModId() { return MOD_ID; }

    @Override
    public String[] supportedActionTypes() {
        return new String[]{"POKEMON_CAPTURED", "DEX_ENTRY_ADDED", "HARVEST_CROP"};
    }

    @Override
    public synchronized IntegrationStatus probeApi() {
        if (initialized.get()) return status;
        if (!isModAvailable()) {
            status = IntegrationStatus.quick(integrationId(), IntegrationState.MOD_NOT_INSTALLED, MOD_ID,
                    "Cobblemon mod not found in runtime environment",
                    List.of(), List.of("POKEMON_CAPTURED", "DEX_ENTRY_ADDED", "HARVEST_CROP"));
            return status;
        }

        try {
            String modVersion = Platform.getModVersion(MOD_ID);
            Class<?> eventClass = Class.forName("com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent");
            Class.forName("com.cobblemon.mod.common.api.events.berry.BerryHarvestEvent");
            status = new IntegrationStatus(
                    integrationId(), IntegrationState.API_FOUND, MOD_ID,
                    modVersion != null ? modVersion : "1.5+",
                    "1.5.x - 1.8.x",
                    "Cobblemon detected. PokemonCapturedEvent and BerryHarvestEvent found. Awaiting event subscription.",
                    List.of("POKEMON_CAPTURED", "DEX_ENTRY_ADDED", "HARVEST_CROP"), List.of(),
                    eventClass.getName(), "unknown", "NOT_SUBSCRIBED", "REFLECTIVE",
                    0L, 0L, 0L, 0L, 0L, null, 0L, null, true
            );
        } catch (ClassNotFoundException e) {
            status = new IntegrationStatus(
                    integrationId(), IntegrationState.API_CLASS_NOT_FOUND, MOD_ID, "unknown", "1.5.x - 1.8.x",
                    "Required Cobblemon event class not found in Cobblemon API",
                    List.of(), List.of("POKEMON_CAPTURED", "DEX_ENTRY_ADDED", "HARVEST_CROP"),
                    "com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent", "N/A",
                    "FAILED", "NONE", 0L, 0L, 0L, 0L, 0L, null, 0L, null, false
            );
        } catch (Exception e) {
            status = new IntegrationStatus(
                    integrationId(), IntegrationState.ERROR, MOD_ID, "unknown", "1.5.x - 1.8.x",
                    "Error probing Cobblemon API: " + e.getMessage(),
                    List.of(), List.of("POKEMON_CAPTURED", "DEX_ENTRY_ADDED"),
                    "N/A", "N/A", "FAILED", "NONE", 0L, 0L, 0L, 0L, 0L, e.getMessage(), System.currentTimeMillis(),
                    e.getMessage(), false
            );
        }
        return status;
    }

    @Override
    public synchronized SubscriptionResult subscribeEvents() {
        if (initialized.get()) {
            return new SubscriptionResult(false, "cobblemon_base", "N/A", true, "NONE",
                    "Already subscribed. Skipping duplicate registration.", null, false, subscriptionHandle);
        }
        if (status == null || (status.state() != IntegrationState.API_FOUND && !status.isHealthy())) {
            return new SubscriptionResult(false, "N/A", "N/A", false, "NONE",
                    "Cannot subscribe: integration not in healthy state", null, false, null);
        }

        try {
            Class<?> eventClass = Class.forName("com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent");
            Class<?> berryEventClass = Class.forName("com.cobblemon.mod.common.api.events.berry.BerryHarvestEvent");

            SubscriptionResult result = reflectiveSubscribe(eventClass, this::handleCaptureEvent);
            SubscriptionResult berryResult = result.success()
                    ? reflectiveSubscribe(berryEventClass, this::handleBerryHarvestEvent)
                    : result;
            if (result.success() && berryResult.success()
                    && result.listenerRegistered() && berryResult.listenerRegistered()) {
                subscriptionHandle = result.subscriptionHandle();
                berrySubscriptionHandle = berryResult.subscriptionHandle();
                initialized.set(true);
                status = status.withSubscriptionResult(berryResult);
                LOGGER.info("[Jobs Compat] Subscribed to Cobblemon PokemonCapturedEvent and BerryHarvestEvent for Jobs.");
            } else {
                SubscriptionResult failedResult = result.success() ? berryResult : result;
                status = new IntegrationStatus(
                        integrationId(), IntegrationState.ERROR, MOD_ID,
                        status.detectedVersion(), "1.5.x - 1.8.x",
                        "Failed to subscribe: " + failedResult.technicalMessage(),
                        List.of(), List.of("POKEMON_CAPTURED", "DEX_ENTRY_ADDED", "HARVEST_CROP"),
                        eventClass.getName(), failedResult.eventBusName(),
                        "FAILED", failedResult.adapterStrategy(),
                        0L, 0L, 0L, 0L, 0L,
                        failedResult.technicalMessage(), System.currentTimeMillis(),
                        failedResult.technicalMessage(), false
                );
                if (result.success()) tryUnsubscribe(result.subscriptionHandle());
                LOGGER.error("[Jobs Compat] Failed to subscribe to Cobblemon events: {}", failedResult.technicalMessage());
            }
            return result.success() ? berryResult : result;
        } catch (Exception e) {
            report(status.withHandlerError("Subscription exception: " + e.getMessage()));
            return SubscriptionResult.failed("PokemonCapturedEvent", "Exception during subscription: " + e.getMessage(), e);
        }
    }

    private void report(IntegrationStatus next) {
        status = next;
        var registry = PokemonIntegrationRegistry.getInstance();
        if (registry.getIntegration(integrationId()) == this) registry.updateStatus(integrationId(), next);
    }

    private void handleCaptureEvent(Object event) {
        try {
            if (status == null) return;
            Class<?> eventClass = event.getClass();
            Method getPokemonMethod = eventClass.getMethod("getPokemon");
            Method getPlayerMethod = eventClass.getMethod("getPlayer");

            Object pokemon = getPokemonMethod.invoke(event);
            Object playerEntity = getPlayerMethod.invoke(event);

            if (!(playerEntity instanceof ServerPlayer player)) {
                report(status.withHandlerError("Player entity not a ServerPlayer"));
                return;
            }

            UUID pokemonUuid = extractUuidOrReject(pokemon);
            if (pokemonUuid == null) {
                report(status.withHandlerError("Pokemon has no UUID — rejected capture"));
                return;
            }

            String species = extractSpecies(pokemon);
            String form = extractForm(pokemon);
            boolean isShiny = extractShiny(pokemon);
            boolean isLegendary = extractLegendary(pokemon);
            String ballUsed = extractBall(pokemon);
            String biome = extractBiome(player);
            boolean isTraded = extractTraded(pokemon);
            boolean isAdminSpawned = extractAdminSpawned(pokemon);

            CaptureCorrelationService.getInstance().processCapture(
                    player, pokemonUuid, species, form, isShiny, isLegendary,
                    ballUsed, biome, isTraded, isAdminSpawned, "cobblemon"
            );
            report(status.withEventReceived(true));
        } catch (Exception ex) {
            LOGGER.error("[Jobs Compat] Error handling Cobblemon capture event", ex);
            if (status != null) {
                report(status.withHandlerError("Handler exception: " + ex.getMessage()));
            }
        }
    }

    private void handleBerryHarvestEvent(Object event) {
        try {
            Object playerEntity = event.getClass().getMethod("getPlayer").invoke(event);
            Object berry = event.getClass().getMethod("getBerry").invoke(event);
            Object worldObject = event.getClass().getMethod("getWorld").invoke(event);
            Object posObject = event.getClass().getMethod("getPos").invoke(event);
            Object stateObject = event.getClass().getMethod("getState").invoke(event);

            if (!(playerEntity instanceof ServerPlayer player)
                    || !(worldObject instanceof Level world)
                    || !(posObject instanceof BlockPos pos)
                    || !(stateObject instanceof BlockState state)
                    || berry == null) {
                if (status != null) report(status.withHandlerError("Invalid BerryHarvestEvent payload"));
                return;
            }

            Object identifier = berry.getClass().getMethod("getIdentifier").invoke(berry);
            if (identifier == null || identifier.toString().isBlank()) return;

            String targetId = identifier.toString();
            String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            JobActionContext context = JobActionContext.builder()
                    .dimension(world.dimension().location().toString())
                    .position(pos.getX() + "," + pos.getY() + "," + pos.getZ())
                    .blockId(blockId)
                    .blockStateString(state.toString())
                    .cropMature(true)
                    .eventSource("COBBLEMON_BERRY_HARVEST")
                    .build();

            JobAction action = JobAction.create(player.getUUID(), JobActionType.HARVEST_CROP,
                    "COBBLEMON_BERRY_HARVEST", targetId, context);
            JobActionPublisher.getInstance().publish(player, action);
            report(status.withEventReceived(true));
        } catch (Exception ex) {
            LOGGER.error("[Jobs Compat] Error handling Cobblemon BerryHarvestEvent", ex);
            if (status != null) report(status.withHandlerError("Berry harvest handler exception: " + ex.getMessage()));
        }
    }

    @Override
    public synchronized void shutdown() {
        if (!initialized.compareAndSet(true, false)) return;
        tryUnsubscribe(subscriptionHandle);
        tryUnsubscribe(berrySubscriptionHandle);
        subscriptionHandle = null;
        berrySubscriptionHandle = null;
        if (status != null) status = status.withState(IntegrationState.SHUTDOWN);
    }

    @Override
    public IntegrationStatus getStatus() {
        return status != null ? status : probeApi();
    }

    private SubscriptionResult reflectiveSubscribe(Class<?> eventClass, Consumer<Object> handler) {
        try {
            Class<?> eventBusClass = Class.forName("com.cobblemon.mod.common.api.events.CobblemonEvents");
            Field eventField = findEventBusField(eventBusClass, eventClass);
            if (eventField == null) {
                return SubscriptionResult.eventBusNotFound(eventClass.getName());
            }

            Object eventBus = eventField.get(null);
            if (eventBus == null) {
                return SubscriptionResult.failed(eventClass.getName(), "Event bus field is null", null);
            }

            String eventBusName = eventBus.getClass().getName();

            Method subscribeMethod = eventBus.getClass().getMethod("subscribe", Consumer.class);
            // Each ObservableSubscription owns its registration, including rollback on partial setup.
            subscribeMethod.getReturnType().getMethod("unsubscribe");
            Object handle = subscribeMethod.invoke(eventBus, handler);

            return SubscriptionResult.success(eventClass.getName(), eventBusName,
                    "REFLECTIVE_COBBLEMON_EVENTS", true, handle);
        } catch (Exception e) {
            return SubscriptionResult.failed(eventClass.getName(),
                    "Reflective subscription failed: " + e.getMessage(), e);
        }
    }

    private Field findEventBusField(Class<?> eventBusClass, Class<?> eventClass) {
        for (Field field : eventBusClass.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            try {
                Object bus = field.get(null);
                if (bus == null) continue;
                java.lang.reflect.Type genericType = field.getGenericType();
                if (genericType instanceof java.lang.reflect.ParameterizedType pt) {
                    java.lang.reflect.Type[] actuals = pt.getActualTypeArguments();
                    if (actuals.length > 0 && actuals[0].getTypeName().equals(eventClass.getName())) {
                        return field;
                    }
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private void tryUnsubscribe(Object handle) {
        if (handle == null) return;
        try {
            handle.getClass().getMethod("unsubscribe").invoke(handle);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("[Jobs Compat] Failed to unsubscribe Cobblemon listener", e);
        }
    }

    private UUID extractUuidOrReject(Object pokemon) {
        try {
            Method getUuid = pokemon.getClass().getMethod("getUuid");
            Object result = getUuid.invoke(pokemon);
            if (result instanceof UUID uuid) return uuid;
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private String extractSpecies(Object pokemon) {
        try {
            Object species = pokemon.getClass().getMethod("getSpecies").invoke(pokemon);
            if (species != null) {
                Object name = species.getClass().getMethod("getResourceIdentifier").invoke(species);
                return name != null ? name.toString().toLowerCase() : "unknown";
            }
        } catch (Exception ignored) {}
        return "unknown";
    }

    private String extractForm(Object pokemon) {
        try {
            Object form = pokemon.getClass().getMethod("getForm").invoke(pokemon);
            if (form != null) {
                Object name = form.getClass().getMethod("getName").invoke(form);
                return name != null ? name.toString().toLowerCase() : "";
            }
        } catch (Exception ignored) {}
        return "";
    }

    private String extractBall(Object pokemon) {
        try {
            Object ball = pokemon.getClass().getMethod("getCaughtBall").invoke(pokemon);
            if (ball != null) {
                Object nameObj = ball.getClass().getMethod("getName").invoke(ball);
                return nameObj != null ? nameObj.toString().toLowerCase() : "poke_ball";
            }
        } catch (Exception ignored) {}
        return "poke_ball";
    }

    private boolean extractShiny(Object pokemon) {
        try {
            return Boolean.TRUE.equals(pokemon.getClass().getMethod("getShiny").invoke(pokemon));
        } catch (Exception ignored) {}
        return false;
    }

    private boolean extractLegendary(Object pokemon) {
        try {
            return Boolean.TRUE.equals(pokemon.getClass().getMethod("isLegendary").invoke(pokemon));
        } catch (Exception ignored) {}
        return false;
    }

    private boolean extractTraded(Object pokemon) {
        try {
            Object tradeHistory = pokemon.getClass().getMethod("getTradeHistory").invoke(pokemon);
            if (tradeHistory instanceof java.util.Collection<?> col) {
                return !col.isEmpty();
            }
        } catch (Exception ignored) {}
        return false;
    }

    private boolean extractAdminSpawned(Object pokemon) {
        try {
            Object persistentData = pokemon.getClass().getMethod("getPersistentData").invoke(pokemon);
            if (persistentData instanceof net.minecraft.nbt.CompoundTag tag) {
                return tag.getBoolean("admin_spawned") || tag.getBoolean("is_command_spawn");
            }
        } catch (Exception ignored) {}
        return false;
    }

    private String extractBiome(ServerPlayer player) {
        try {
            return player.level().getBiome(player.blockPosition())
                    .unwrapKey()
                    .map(k -> k.location().toString())
                    .orElse("unknown");
        } catch (Exception e) {
            return "unknown";
        }
    }
}
