package com.cornspies.fusionfactions.shop;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

// Buying from a shop and selling to it (D121). Whatever the client asks for, everything is checked here: money, items and room.
public final class Trading {
    // How often an offer can be taken at once. No inventory holds more.
    public static final int MAX_TIMES = Inventory.INVENTORY_SIZE * 99;

    // What came of it, for the player.
    public record Result(boolean done, Component message) {
        static Result refused(String reason, Object... details) {
            return new Result(false, Component.translatable("fusionfactions.shop.error." + reason, details));
        }
    }

    static Result trade(ServerPlayer player, String shop, ShopOffer offer, boolean buy, int times) {
        ItemStack item = offer.item().create();
        long price = buy ? offer.buy() : offer.sell();
        if (item.isEmpty() || price <= 0L || times < 1 || times > MAX_TIMES) {
            return Result.refused("not_offered");
        }
        // Neither can overflow: at most 99 times 3,564 items and 10^9 times 3,564 for them.
        int count = item.getCount() * times;
        long money = price * times;
        Result refused = buy ? buy(player, item, count, money) : sell(player, item, count, money);
        if (refused != null) {
            return refused;
        }
        FusionFactions.LOGGER.info("Shop {}: {} {} {} x {} for {}, has {} now", shop, player.getScoreboardName(), buy ? "bought" : "sold", count, offer.item().item().getRegisteredName(),
                money, Accounts.get(player.level().getServer()).money(player.getUUID()));
        return new Result(true, Component.translatable("fusionfactions.shop." + (buy ? "bought" : "sold"), count, item.getHoverName(), Money.text(money)));
    }

    // Null: it's done.
    private static @Nullable Result buy(ServerPlayer player, ItemStack item, int count, long money) {
        Accounts accounts = Accounts.get(player.level().getServer());
        if (accounts.money(player.getUUID()) < money) {
            return Result.refused("money", Money.text(money));
        }
        if (room(player.getInventory(), item) < count) {
            return Result.refused("room");
        }
        accounts.take(player.getUUID(), money);
        for (int left = count; left > 0; left -= item.getMaxStackSize()) {
            ItemStack stack = item.copyWithCount(Math.min(left, item.getMaxStackSize()));
            // There was room. If a mod sees that differently, it lands at their feet.
            if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                player.drop(stack, false, Prediction.SERVER_ONLY);
            }
        }
        return null;
    }

    private static @Nullable Result sell(ServerPlayer player, ItemStack item, int count, long money) {
        Accounts accounts = Accounts.get(player.level().getServer());
        if (count(player.getInventory(), item) < count) {
            return Result.refused("items");
        }
        if (!accounts.give(player.getUUID(), money)) {
            return Result.refused("account_full");
        }
        int left = count;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (left > 0 && ItemStack.isSameItemSameComponents(stack, item)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        player.getInventory().setChanged();
        return null;
    }

    // How many of these somebody carries, apart from what they wear or hold in the other hand. Only the very same item counts:
    // a used tool isn't as good as a new one.
    public static int count(Inventory inventory, ItemStack item) {
        int count = 0;
        for (ItemStack stack : inventory.getNonEquipmentItems()) {
            if (ItemStack.isSameItemSameComponents(stack, item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    // How many more of them fit into there.
    public static int room(Inventory inventory, ItemStack item) {
        int room = 0;
        for (ItemStack stack : inventory.getNonEquipmentItems()) {
            if (stack.isEmpty()) {
                room += item.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(stack, item)) {
                room += Math.max(0, item.getMaxStackSize() - stack.getCount());
            }
        }
        return room;
    }

    private Trading() {
    }
}
