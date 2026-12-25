package com.cornspies.fusionfactions.shop;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.config.ShopConfig;
import com.mojang.serialization.Codec;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// How much money every player has (D120), saved to data/fusionfactions/accounts.dat. It's a number and not an item, so nobody loses
// it with their life or their base, and it can't be duplicated.
public final class Accounts extends SavedData {
    // More than anybody will ever have, and far away from where the numbers would overflow.
    public static final long MAX = 1_000_000_000_000_000L;

    private static final Codec<Accounts> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).fieldOf("accounts")
            .xmap(Accounts::new, data -> data.accounts).codec();

    static final SavedDataType<Accounts> TYPE = new SavedDataType<>(FusionFactions.id("accounts"), () -> new Accounts(Map.of()), CODEC);

    private final Map<UUID, Long> accounts;

    private Accounts(Map<UUID, Long> accounts) {
        this.accounts = new HashMap<>(accounts);
    }

    public static Accounts get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    // Everyone gets their account when they join for the first time.
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        MinecraftServer server = event.getEntity().level().getServer();
        if (server != null) {
            Accounts accounts = get(server);
            if (!accounts.has(event.getEntity().getUUID())) {
                accounts.set(event.getEntity().getUUID(), ShopConfig.startingMoney());
            }
        }
    }

    // The game saves what players carry when they leave, and nearly everything else only every few minutes. Money goes along with
    // what they carry: after a crash in between, somebody could otherwise have what they bought and the money for it.
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MinecraftServer server = event.getEntity().level().getServer();
        if (server != null && get(server).isDirty()) {
            server.getDataStorage().scheduleSave();
        }
    }

    public boolean has(UUID player) {
        return this.accounts.containsKey(player);
    }

    public long money(UUID player) {
        return this.accounts.getOrDefault(player, ShopConfig.startingMoney());
    }

    public void set(UUID player, long amount) {
        this.accounts.put(player, Math.clamp(amount, 0L, MAX));
        this.setDirty();
    }

    // False, and nothing changes, if it's more than an account can hold.
    public boolean give(UUID player, long amount) {
        if (amount < 0L || amount > MAX - this.money(player)) {
            return false;
        }
        this.set(player, this.money(player) + amount);
        return true;
    }

    // False, and nothing changes, if they don't have that much.
    public boolean take(UUID player, long amount) {
        if (amount < 0L || amount > this.money(player)) {
            return false;
        }
        this.set(player, this.money(player) - amount);
        return true;
    }
}
