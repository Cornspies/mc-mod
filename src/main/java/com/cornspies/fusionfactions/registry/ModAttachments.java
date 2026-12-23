package com.cornspies.fusionfactions.registry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.home.HomeTrip;
import com.cornspies.fusionfactions.home.PlayerHomes;
import com.cornspies.fusionfactions.missile.EmpZone;
import com.cornspies.fusionfactions.power.CableNetworks;
import com.cornspies.fusionfactions.util.TeleportLock;
import com.cornspies.fusionfactions.weapon.LockOn;
import com.cornspies.fusionfactions.weapon.Trigger;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, FusionFactions.MODID);

    // Whether a player holds the trigger (Trigger). Not saved.
    public static final Supplier<AttachmentType<Trigger.State>> TRIGGER = ATTACHMENT_TYPES.register("trigger",
            () -> AttachmentType.builder(Trigger.State::new).build());

    // A rocket launcher's lock-on (LockOn). Not saved.
    public static final Supplier<AttachmentType<LockOn.State>> LOCK_ON = ATTACHMENT_TYPES.register("lock_on",
            () -> AttachmentType.builder(LockOn.State::new).build());

    // How long a player can't teleport after a fight (TeleportLock). Not saved.
    public static final Supplier<AttachmentType<TeleportLock.Fight>> FIGHT = ATTACHMENT_TYPES.register("fight",
            () -> AttachmentType.builder(TeleportLock.Fight::new).build());

    // Whether a player is waiting to go home (HomeTrip). Not saved.
    public static final Supplier<AttachmentType<HomeTrip.State>> HOME_TRIP = ATTACHMENT_TYPES.register("home_trip",
            () -> AttachmentType.builder(HomeTrip.State::new).build());

    // A player's own homes (PlayerHomes). Saved, unless there is nothing to save, and kept after a death.
    public static final Supplier<AttachmentType<PlayerHomes.Data>> HOMES = ATTACHMENT_TYPES.register("homes",
            () -> AttachmentType.builder(() -> PlayerHomes.Data.NONE).serialize(PlayerHomes.Data.CODEC, data -> !data.equals(PlayerHomes.Data.NONE))
                    .copyOnDeath().build());

    // Ticks a player has held a charged handheld radar since its last payment (HandheldRadarItem). Not saved.
    public static final Supplier<AttachmentType<Integer>> RADAR_TICKS = ATTACHMENT_TYPES.register("radar_ticks",
            () -> AttachmentType.builder(() -> 0).build());

    // The FE cable networks of a level (CableNetworks). Not saved.
    public static final Supplier<AttachmentType<CableNetworks>> CABLE_NETWORKS = ATTACHMENT_TYPES.register("cable_networks",
            () -> AttachmentType.builder(CableNetworks::new).build());

    // Where EMP missiles went off in a level, while it still has no power there (EmpZone). Not saved.
    public static final Supplier<AttachmentType<List<EmpZone>>> EMP_ZONES = ATTACHMENT_TYPES.register("emp_zones",
            () -> AttachmentType.<List<EmpZone>>builder(() -> new ArrayList<>()).build());

    private ModAttachments() {
    }
}
