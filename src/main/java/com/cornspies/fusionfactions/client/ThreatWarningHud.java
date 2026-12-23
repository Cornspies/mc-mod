package com.cornspies.fusionfactions.client;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.weapon.ThreatPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// The lock warning (D62, DESIGN.md §6b.7) for a player with warning gear, from the server's ThreatPayloads: a warning
// at the top of the screen, an arrow around the crosshair pointing towards each threat, and a tone that gets faster
// from "seeking" to "locked" to "rocket incoming". A threat the server stops reporting fades after a moment.
public final class ThreatWarningHud {
    // The server repeats a threat every 4 ticks; one missing for this long is over.
    private static final int EXPIRE_TICKS = 12;
    private static final int ARROW_RADIUS = 34;
    private static final int SEEKING_COLOR = 0xFFFFB000;
    private static final int DANGER_COLOR = 0xFFFF3030;
    private static final int TEXT_Y = 40;

    private record Threat(ThreatPayload.Kind kind, Vec3 from, long expires) {
    }

    // By the entity id of the shooter or rocket.
    private static final Map<Integer, Threat> THREATS = new HashMap<>();
    private static long ticks;
    private static int toneTimer;

    public static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(ThreatPayload.TYPE, ThreatWarningHud::handle);
    }

    private static void handle(ThreatPayload payload, IPayloadContext context) {
        boolean worse = worst() == null || worst().ordinal() < payload.kind().ordinal();
        THREATS.put(payload.source(), new Threat(payload.kind(), payload.from(), ticks + EXPIRE_TICKS));
        if (worse) {
            toneTimer = 0;
        }
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        THREATS.clear();
    }

    private static ThreatPayload.Kind worst() {
        ThreatPayload.Kind worst = null;
        for (Threat threat : THREATS.values()) {
            if (worst == null || threat.kind().ordinal() > worst.ordinal()) {
                worst = threat.kind();
            }
        }
        return worst;
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused()) {
            return;
        }
        ticks++;
        THREATS.values().removeIf(threat -> threat.expires() < ticks);
        ThreatPayload.Kind worst = worst();
        if (worst == null || minecraft.player == null || toneTimer-- > 0) {
            return;
        }
        switch (worst) {
            case SEEKING -> {
                LockOnHud.play(minecraft, ModSounds.WARNING_SEEKING, 1.0F);
                toneTimer = 14;
            }
            case LOCKED -> {
                LockOnHud.play(minecraft, ModSounds.WARNING_LOCKED, 1.0F);
                toneTimer = 5;
            }
            case INCOMING -> {
                LockOnHud.play(minecraft, ModSounds.WARNING_INCOMING, 1.0F);
                toneTimer = 2;
            }
        }
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        ThreatPayload.Kind worst = worst();
        if (player == null || worst == null || minecraft.gui.hud.isHidden()) {
            return;
        }
        // Incoming rockets flash.
        boolean visible = worst != ThreatPayload.Kind.INCOMING || (ticks / 3) % 2 == 0;
        if (visible) {
            graphics.centeredText(minecraft.font, Component.translatable("hud.fusionfactions.warning." + worst.name().toLowerCase(Locale.ROOT)),
                    graphics.guiWidth() / 2, TEXT_Y, color(worst));
        }
        float partialTick = graphics.deltaTracker().getGameTimeDeltaPartialTick(true);
        for (Threat threat : THREATS.values()) {
            drawArrow(graphics, player, threat, partialTick);
        }
    }

    private static int color(ThreatPayload.Kind kind) {
        return kind == ThreatPayload.Kind.SEEKING ? SEEKING_COLOR : DANGER_COLOR;
    }

    // The arrow points towards the threat, seen from above: up is straight ahead.
    private static void drawArrow(GuiGraphicsExtractor graphics, Player player, Threat threat, float partialTick) {
        int color = color(threat.kind());
        Vec3 to = threat.from().subtract(player.getEyePosition(partialTick));
        float bearing = (float) Math.toDegrees(Mth.atan2(-to.x, to.z));
        float relative = Mth.wrapDegrees(bearing - player.getViewYRot(partialTick));
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(graphics.guiWidth() / 2, graphics.guiHeight() / 2);
        pose.rotate((float) Math.toRadians(relative));
        pose.translate(0.0F, -ARROW_RADIUS);
        // A triangle pointing outwards, from rows of shrinking width.
        for (int row = 0; row < 6; row++) {
            graphics.fill(-6 + row, -row, 6 - row, -row + 1, color);
        }
        pose.popMatrix();
    }

    private ThreatWarningHud() {
    }
}
