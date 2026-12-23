package com.cornspies.fusionfactions.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

// Test players with a name of their own. The framework's all have the same one, and teams go by names.
final class TestPlayers {
    // Remembers the chat messages it gets.
    static final class TestPlayer extends ServerPlayer {
        private final GameType type;
        final List<String> messages = new ArrayList<>();

        private TestPlayer(GameTestHelper helper, GameProfile profile, GameType type) {
            super(helper.getLevel().getServer(), helper.getLevel(), profile, ClientInformation.createDefault());
            this.type = type;
        }

        @Override
        public GameType gameMode() {
            return this.type;
        }

        @Override
        public boolean isClientAuthoritative() {
            return false;
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            this.messages.add(message.getString());
        }

        boolean wasTold(String part) {
            return this.messages.stream().anyMatch(message -> message.contains(part));
        }

        int count(String part) {
            return (int) this.messages.stream().filter(message -> message.contains(part)).count();
        }

        // Every test player that has joined has to leave.
        void leave() {
            this.level().getServer().getPlayerList().remove(this);
        }
    }

    // Neither online nor in the world, like the framework's mock players.
    static TestPlayer offline(GameTestHelper helper, String name) {
        TestPlayer player = new TestPlayer(helper, new GameProfile(UUID.randomUUID(), name), GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(BlockPos.ZERO)));
        return player;
    }

    // Online, at a position of the test.
    static TestPlayer joined(GameTestHelper helper, String name, BlockPos pos) {
        TestPlayer player = new TestPlayer(helper, new GameProfile(UUID.randomUUID(), name), GameType.SURVIVAL);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        // Or our own packets couldn't be sent to it.
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        // Joining gave it the abilities of the server's game mode.
        player.type.updatePlayerAbilities(player.getAbilities());
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(pos));
        player.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        return player;
    }

    private TestPlayers() {
    }
}
