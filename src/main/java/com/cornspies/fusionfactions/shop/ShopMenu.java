package com.cornspies.fusionfactions.shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModMenuTypes;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.neoforged.neoforge.network.PacketDistributor;

// An open shop (D121). Its only slots are the player's inventory. The server sends what the shop deals in (ShopContentsPayload),
// again whenever that changes, and the player's money (ShopAnswerPayload).
public class ShopMenu extends AbstractContainerMenu {
    public static final int INVENTORY_X = 145;
    public static final int INVENTORY_Y = 125;

    private final Player player;
    // Of the terminal. Shops can also be opened by a command, without one.
    private final ContainerLevelAccess access;
    // The rest is known on the server only: which shop it is, and what of it the client has been told.
    private final String shop;
    private @Nullable Shop sent;
    private long sentMoney = -1L;
    // Counts what the client has been told. Whoever trades says by which of these they do.
    private int revision;
    // What a client has been told: what the shop deals in (null until it arrives), the player's money, and what came of their last
    // trade or change. The screen looks for news every tick (client.ShopScreen).
    private @Nullable ShopContentsPayload contents;
    private @Nullable ShopAnswerPayload answer;
    private long money;

    // On clients.
    public ShopMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, "", ContainerLevelAccess.NULL);
    }

    ShopMenu(int containerId, Inventory inventory, String shop, ContainerLevelAccess access) {
        super(ModMenuTypes.SHOP.get(), containerId);
        this.player = inventory.player;
        this.shop = shop;
        this.access = access;
        this.addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
    }

    // On clients. A packet about a shop that has been closed since is too late.
    static void receive(Player player, ShopContentsPayload contents) {
        if (player.containerMenu instanceof ShopMenu menu && menu.containerId == contents.containerId()) {
            menu.contents = contents;
        }
    }

    static void receive(Player player, ShopAnswerPayload answer) {
        if (player.containerMenu instanceof ShopMenu menu && menu.containerId == answer.containerId()) {
            menu.money = answer.money();
            if (answer.message().isPresent()) {
                menu.answer = answer;
            }
        }
    }

    public @Nullable ShopContentsPayload contents() {
        return this.contents;
    }

    public @Nullable ShopAnswerPayload answer() {
        return this.answer;
    }

    public long money() {
        return this.money;
    }

    // The shop that a packet of this player is about. Null: they don't have it open any more.
    static @Nullable ShopMenu open(ServerPlayer player, int containerId) {
        return player.containerMenu instanceof ShopMenu menu && menu.containerId == containerId && menu.stillValid(player) && !player.isSpectator() ? menu : null;
    }

    public int revision() {
        return this.revision;
    }

    private Shops shops(ServerPlayer player) {
        return Shops.get(player.level().getServer());
    }

    @Override
    public boolean stillValid(Player player) {
        return (!(player instanceof ServerPlayer serverPlayer) || this.shops(serverPlayer).shop(this.shop) != null)
                && stillValid(this.access, player, ModBlocks.SHOP_TERMINAL.get());
    }

    // Every tick, and after every change of a slot.
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!(this.player instanceof ServerPlayer player)) {
            return;
        }
        Shop shop = this.shops(player).shop(this.shop);
        if (shop != null && shop != this.sent) {
            this.sent = shop;
            this.revision++;
            PacketDistributor.sendToPlayer(player, new ShopContentsPayload(this.containerId, this.revision, Economy.isAllowed(player), shop.offers()));
        }
        if (Accounts.get(player.level().getServer()).money(player.getUUID()) != this.sentMoney) {
            this.answer(player, true, null);
        }
    }

    private void answer(ServerPlayer player, boolean done, @Nullable Component message) {
        this.sentMoney = Accounts.get(player.level().getServer()).money(player.getUUID());
        PacketDistributor.sendToPlayer(player, new ShopAnswerPayload(this.containerId, this.sentMoney, done, Optional.ofNullable(message)));
    }

    // Whether the player has seen the shop as it is now, and there is such an offer.
    private boolean isUpToDate(int revision, int offer) {
        return this.sent != null && this.player instanceof ServerPlayer player && this.sent == this.shops(player).shop(this.shop) && revision == this.revision
                && offer >= 0 && offer < this.sent.offers().size();
    }

    public void trade(ServerPlayer player, ShopTradePayload wish) {
        if (!this.isUpToDate(wish.revision(), wish.offer())) {
            this.answer(player, false, Component.translatable("fusionfactions.shop.error.changed"));
            return;
        }
        Trading.Result result = Trading.trade(player, this.shop, this.sent.offers().get(wish.offer()), wish.buy(), wish.times());
        this.answer(player, result.done(), result.message());
        this.broadcastChanges();
    }

    public void edit(ServerPlayer player, ShopEditPayload change) {
        boolean add = change.action() == ShopEditPayload.Action.ADD;
        if (!Economy.isAllowed(player)) {
            this.answer(player, false, Component.translatable("fusionfactions.shop.error.not_allowed"));
        } else if (add ? this.sent == null || change.revision() != this.revision : !this.isUpToDate(change.revision(), change.offer())) {
            this.answer(player, false, Component.translatable("fusionfactions.shop.error.changed"));
        } else {
            Shop shop = this.sent;
            List<ShopOffer> offers = new ArrayList<>(shop.offers());
            ShopOffer changed = null;
            if (add || change.action() == ShopEditPayload.Action.CHANGE) {
                ItemStackTemplate item = add ? this.itemToAdd(change) : offers.get(change.offer()).item();
                if (item == null || change.count() < 1) {
                    this.answer(player, false, Component.translatable("fusionfactions.shop.offer.error.item"));
                    return;
                }
                changed = new ShopOffer(item.withCount(change.count()), change.buy(), change.sell());
                Component problem = add && offers.size() >= Shop.MAX_OFFERS ? Component.translatable("fusionfactions.shop.error.full", Shop.MAX_OFFERS) : changed.problem();
                if (problem != null) {
                    this.answer(player, false, problem);
                    return;
                }
            }
            switch (change.action()) {
                case ADD -> offers.add(Math.clamp(change.offer(), 0, offers.size()), changed);
                case CHANGE -> offers.set(change.offer(), changed);
                case REMOVE -> offers.remove(change.offer());
                case UP -> Collections.swap(offers, change.offer(), Math.max(change.offer() - 1, 0));
                case DOWN -> Collections.swap(offers, change.offer(), Math.min(change.offer() + 1, offers.size() - 1));
            }
            Component error = this.shops(player).save(this.shop, shop.withOffers(offers));
            Component leak = error == null && changed != null ? this.shops(player).leak(changed.item()) : null;
            this.answer(player, error == null, error != null ? error : leak != null ? leak
                    : Component.translatable("fusionfactions.shop.saved." + (add ? "add" : change.action() == ShopEditPayload.Action.REMOVE ? "remove" : "change")));
            this.broadcastChanges();
        }
    }

    // From the player's inventory, or a recipe viewer's.
    private @Nullable ItemStackTemplate itemToAdd(ShopEditPayload change) {
        ItemStack stack = change.slot() >= 0 && change.slot() < this.slots.size() ? this.slots.get(change.slot()).getItem() : change.item();
        return stack.isEmpty() ? null : ItemStackTemplate.fromStack(stack);
    }

    // Shift-clicking an item shows what the shop pays for it instead (client.ShopScreen).
    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        return ItemStack.EMPTY;
    }
}
