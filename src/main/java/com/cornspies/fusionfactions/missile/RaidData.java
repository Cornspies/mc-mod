package com.cornspies.fusionfactions.missile;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

// Whether a moderator has opened or stopped raids by hand (D96), saved to data/fusionfactions/raids.dat.
public class RaidData extends SavedData {
    public enum Mode implements StringRepresentable {
        // By the raid windows in the config.
        AUTO("auto"),
        OPEN("open"),
        CLOSED("closed");

        static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);

        private final String name;

        Mode(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    private static final Codec<RaidData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Mode.CODEC.fieldOf("mode").forGetter(data -> data.mode),
            Codec.LONG.fieldOf("until").forGetter(data -> data.until))
            .apply(instance, RaidData::new));

    public static final SavedDataType<RaidData> TYPE = new SavedDataType<>(FusionFactions.id("raids"), () -> new RaidData(Mode.AUTO, 0), CODEC);

    private Mode mode;
    // When the raid windows count again, in milliseconds since 1970 like the clock they go by. 0: not by itself.
    private long until;
    // Not saved: what the players have been told last, null after a start (Raids.tick), and whether they know that it changes soon.
    @Nullable Boolean toldOpen;
    boolean toldSoon;

    private RaidData(Mode mode, long until) {
        this.mode = mode;
        this.until = until;
    }

    public static RaidData get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    Mode mode(long nowMillis) {
        return this.until != 0 && nowMillis >= this.until ? Mode.AUTO : this.mode;
    }

    long until() {
        return this.until;
    }

    void set(Mode mode, long until) {
        this.mode = mode;
        this.until = until;
        this.setDirty();
    }
}
