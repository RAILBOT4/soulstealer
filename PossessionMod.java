package com.example.possession;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PossessionMod implements ModInitializer {
    /** target = whose body it is, own = the possessor's saved self. */
    private record Session(UUID target, Snapshot own) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            dispatcher.register(Commands.literal("possess")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.argument("target", EntityArgument.player())
                            .executes(PossessionMod::possess)));

            dispatcher.register(Commands.literal("unpossess")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(PossessionMod::unpossess));
        });

        ServerTickEvents.END_SERVER_TICK.register(PossessionMod::tick);

        // Give everything back before anyone's data is saved.
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                releaseInvolving(server, handler.player.getUUID()));

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (UUID id : new ArrayList<>(SESSIONS.keySet())) {
                release(server, id);
            }
        });

        // A killing blow ends the possession and leaves the body on half a heart.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player && isInvolved(player.getUUID())) {
                player.setHealth(1.0F);
                player.clearFire();
                releaseInvolving(player.level().getServer(), player.getUUID());
                return false;
            }
            return true;
        });
    }

    private static int possess(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer me = source.getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(ctx, "target");

        if (me == target) {
            source.sendFailure(Component.literal("You can't possess yourself."));
            return 0;
        }
        if (isInvolved(me.getUUID()) || isInvolved(target.getUUID())) {
            source.sendFailure(Component.literal("One of you is already in a possession."));
            return 0;
        }
        if (!me.isAlive() || !target.isAlive() || target.isSpectator()) {
            source.sendFailure(Component.literal("That body can't be possessed right now."));
            return 0;
        }

        prepare(me);
        prepare(target);

        Snapshot own = Snapshot.capture(me);
        Snapshot body = Snapshot.capture(target);
        SESSIONS.put(me.getUUID(), new Session(target.getUUID(), own));

        // The items move rather than copy, so nothing can be duplicated.
        target.getInventory().clearContent();
        target.getEnderChestInventory().clearContent();
        target.removeAllEffects();
        target.setGameMode(GameType.SPECTATOR);

        body.apply(me);
        target.setCamera(me);

        target.sendSystemMessage(Component.literal(me.getScoreboardName() + " has possessed you!"));
        source.sendSuccess(() -> Component.literal(
                "You are now controlling " + target.getScoreboardName() + ". Use /unpossess to leave."), false);
        return 1;
    }

    private static int unpossess(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer me = source.getPlayerOrException();

        if (!SESSIONS.containsKey(me.getUUID())) {
            source.sendFailure(Component.literal("You aren't possessing anyone."));
            return 0;
        }
        release(source.getServer(), me.getUUID());
        source.sendSuccess(() -> Component.literal("You're back in your own body."), false);
        return 1;
    }

    private static void release(MinecraftServer server, UUID possessorId) {
        Session session = SESSIONS.remove(possessorId);
        if (session == null) return;

        ServerPlayer me = server.getPlayerList().getPlayer(possessorId);
        ServerPlayer target = server.getPlayerList().getPlayer(session.target());
        if (me == null || target == null) return;

        prepare(me);
        Snapshot body = Snapshot.capture(me);

        target.setCamera(target);
        session.own().apply(me);
        body.apply(target);
        target.sendSystemMessage(Component.literal("You have your body back."));
    }

    /** Closes screens so items on the cursor or crafting grid are not lost. */
    private static void prepare(ServerPlayer player) {
        player.closeContainer();
        player.inventoryMenu.removed(player);
        player.stopRiding();
    }

    private static void tick(MinecraftServer server) {
        for (Map.Entry<UUID, Session> entry : new ArrayList<>(SESSIONS.entrySet())) {
            ServerPlayer me = server.getPlayerList().getPlayer(entry.getKey());
            ServerPlayer target = server.getPlayerList().getPlayer(entry.getValue().target());
            if (me == null || target == null) continue;

            // Keep the victim watching through their own body, even after sneaking or a portal.
            if (target.getCamera() != me || target.level() != me.level()) {
                target.setCamera(target);
                target.setCamera(me);
            }
        }
    }

    private static boolean isInvolved(UUID id) {
        return SESSIONS.containsKey(id)
                || SESSIONS.values().stream().anyMatch(s -> s.target().equals(id));
    }

    private static void releaseInvolving(MinecraftServer server, UUID id) {
        for (Map.Entry<UUID, Session> entry : new ArrayList<>(SESSIONS.entrySet())) {
            if (entry.getKey().equals(id) || entry.getValue().target().equals(id)) {
                release(server, entry.getKey());
            }
        }
    }
}
