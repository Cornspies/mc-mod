package com.cornspies.fusionfactions.client;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.weapon.ReloadPayload;
import com.cornspies.fusionfactions.weapon.TriggerPayload;
import com.cornspies.fusionfactions.weapon.WeaponItem;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

// Weapon input. The trigger is vanilla's attack key (D37), so it follows the player's key binding; with
// a weapon in hand it fires instead of hitting or mining. Reload and scope zoom have their own keys.
public final class WeaponKeys {
    static final KeyMapping.Category CATEGORY = new KeyMapping.Category(FusionFactions.id("weapons"));
    // 26.3 uses SDL key codes: always use the InputConstants names, never raw numbers.
    public static final KeyMapping RELOAD = new KeyMapping("key.fusionfactions.reload", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYBOARD, InputConstants.KEY_R, CATEGORY);

    private static boolean triggerHeld;
    private static boolean triggerPulled;
    private static int triggerHeldTicks;
    // The weapon the trigger is held on; another one spins up from the start, as on the server (Trigger).
    private static Item triggerItem;
    // The attack button was clicked since the last tick, however briefly.
    private static boolean clicked;
    // The attack button is held down for something else (mining with a pickaxe): a gun that comes into the hand
    // meanwhile doesn't fire until the button is pressed again.
    private static boolean buttonTaken;
    // The hotbar slot at the end of the last tick.
    private static int lastSlot;

    public static void register(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(RELOAD);
        event.register(WeaponAim.ZOOM);
    }

    // Before vanilla looks at the attack button: it throws clicks away while the player aims. With a gun in hand a click
    // means nothing else.
    public static void beforeClientTick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        clicked = false;
        if (minecraft.gui.screen() == null && holdsWeapon(minecraft.player)) {
            while (minecraft.options.keyAttack.consumeClick()) {
                clicked = true;
            }
        }
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        while (RELOAD.consumeClick()) {
            if (holdsWeapon(player)) {
                ClientPacketDistributor.sendToServer(ReloadPayload.INSTANCE);
            }
        }

        if (player == null) {
            triggerHeld = false;
            triggerPulled = false;
            return;
        }
        Item item = player.getMainHandItem().getItem();
        boolean button = minecraft.options.keyAttack.isDown();
        buttonTaken = button && !clicked && (buttonTaken || !holdsWeapon(player));
        boolean ready = minecraft.gui.screen() == null && holdsWeapon(player) && !player.isSpectator();
        boolean down = ready && button && !buttonTaken;
        // With the "toggle" setting for the attack button, the click that switches an automatic gun off is no new pull.
        boolean switchedOff = triggerHeld && !down && item instanceof WeaponItem weapon && weapon.baseStats().automatic();
        triggerPulled = down && !triggerHeld || ready && clicked && !switchedOff;
        // Tell the server only about changes; it fires on its own ticks while the trigger is held.
        if (triggerPulled) {
            if (triggerHeld) {
                ClientPacketDistributor.sendToServer(new TriggerPayload(false));
            }
            int slot = player.getInventory().getSelectedSlot();
            if (slot != lastSlot) {
                // Vanilla tells the server about a hotbar key one tick later, and the last gun would fire.
                player.connection.send(new ServerboundSetCarriedItemPacket(slot));
            }
            ClientPacketDistributor.sendToServer(new TriggerPayload(true));
        }
        if (!down && (triggerHeld || triggerPulled)) {
            ClientPacketDistributor.sendToServer(new TriggerPayload(false));
        }
        triggerHeldTicks = triggerPulled || item != triggerItem ? 0 : triggerHeldTicks + 1;
        triggerHeld = down;
        triggerItem = item;
        lastSlot = player.getInventory().getSelectedSlot();
    }

    // With a weapon in hand, the attack button doesn't hit, mine or swing.
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && holdsWeapon(Minecraft.getInstance().player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            // Switching from a pickaxe while mining: vanilla would think it still mines and not let the player aim.
            Minecraft.getInstance().gameMode.stopDestroyBlock();
        }
    }

    private static boolean holdsWeapon(Player player) {
        return player != null && player.getMainHandItem().getItem() instanceof WeaponItem;
    }

    public static boolean triggerHeld() {
        return triggerHeld;
    }

    // The trigger was pulled this tick. It can be released again already.
    public static boolean triggerPulled() {
        return triggerPulled;
    }

    public static int triggerHeldTicks() {
        return triggerHeldTicks;
    }

    private WeaponKeys() {
    }
}
