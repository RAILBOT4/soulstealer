package com.example.possession;

import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Everything that makes up a player's body at one moment. */
record Snapshot(
        List<ItemStack> inventory,
        List<ItemStack> enderChest,
        int selectedSlot,
        float health,
        float absorption,
        int food,
        float saturation,
        int xpLevel,
        float xpProgress,
        int xpTotal,
        int air,
        List<MobEffectInstance> effects,
        GameType gameType,
        ServerLevel level,
        double x, double y, double z,
        float yaw, float pitch
) {
    static Snapshot capture(ServerPlayer p) {
        return new Snapshot(
                copy(p.getInventory()),
                copy(p.getEnderChestInventory()),
                p.getInventory().getSelectedSlot(),
                p.getHealth(),
                p.getAbsorptionAmount(),
                p.getFoodData().getFoodLevel(),
                p.getFoodData().getSaturationLevel(),
                p.experienceLevel,
                p.experienceProgress,
                p.totalExperience,
                p.getAirSupply(),
                p.getActiveEffects().stream().map(MobEffectInstance::new).toList(),
                p.gameMode.getGameModeForPlayer(),
                p.level(),
                p.getX(), p.getY(), p.getZ(),
                p.getYRot(), p.getXRot());
    }

    void apply(ServerPlayer p) {
        p.setGameMode(gameType);
        p.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true);

        // Inventory slots include armor and offhand.
        paste(inventory, p.getInventory());
        paste(enderChest, p.getEnderChestInventory());
        p.getInventory().setSelectedSlot(selectedSlot);
        p.connection.send(new ClientboundSetHeldSlotPacket(selectedSlot));

        p.removeAllEffects();
        for (MobEffectInstance effect : effects) {
            p.addEffect(new MobEffectInstance(effect));
        }

        p.setHealth(health);
        p.setAbsorptionAmount(absorption);
        p.getFoodData().setFoodLevel(food);
        p.getFoodData().setSaturation(saturation);
        p.experienceProgress = xpProgress;
        p.totalExperience = xpTotal;
        p.setExperienceLevels(xpLevel);
        p.setAirSupply(air);
        p.fallDistance = 0;
        p.inventoryMenu.broadcastChanges();
    }

    private static List<ItemStack> copy(Container container) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            items.add(container.getItem(i).copy());
        }
        return items;
    }

    private static void paste(List<ItemStack> items, Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            container.setItem(i, items.get(i).copy());
        }
        container.setChanged();
    }
}
