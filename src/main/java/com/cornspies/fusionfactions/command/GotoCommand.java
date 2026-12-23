package com.cornspies.fusionfactions.command;

import java.util.Set;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

// /ff goto <dimension> <x y z>: takes a moderator to a place, on top of the block there. The coordinates in the moderators' lists
// of drops and missiles put it into the chat line when they are clicked (D96), like vanilla's: running it at once would open the
// game's warning about commands with permissions. Unlike /tp it is there for moderators who aren't operators.
public final class GotoCommand {
    // How far above the place to look for room to stand, before going to the surface.
    private static final int MAX_SHIFT = 8;

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("goto")
                .requires(Moderation.required())
                .then(Commands.argument("dimension", DimensionArgument.dimension())
                        .then(Commands.argument("position", BlockPosArgument.blockPos())
                                .executes(context -> run(context.getSource(), DimensionArgument.getDimension(context, "dimension"),
                                        BlockPosArgument.getSpawnablePos(context, "position")))));
    }

    // A place in a list, to click on.
    public static Component position(ResourceKey<Level> dimension, BlockPos pos) {
        String command = "/ff goto " + dimension.identifier() + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        return Component.translatable("commands.fusionfactions.drop.position", pos.getX(), pos.getY(), pos.getZ())
                .withStyle(style -> style.applyFormats(ChatFormatting.AQUA, ChatFormatting.UNDERLINE)
                        .withClickEvent(new ClickEvent.SuggestCommand(command))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("commands.fusionfactions.goto.hover"))));
    }

    private static int run(CommandSourceStack source, ServerLevel level, BlockPos pos) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        level.getChunk(pos);
        Vec3 spot = null;
        for (int shift = 1; shift <= MAX_SHIFT && spot == null; shift++) {
            Vec3 at = Vec3.atBottomCenterOf(pos.above(shift));
            if (level.noCollision(player.getDimensions(player.getPose()).makeBoundingBox(at))) {
                spot = at;
            }
        }
        if (spot == null) {
            spot = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos));
        }
        player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), player.getYRot(), player.getXRot(), true);
        source.sendSuccess(() -> Component.translatable("commands.fusionfactions.goto", player.getDisplayName(), pos.getX(), pos.getY(), pos.getZ(),
                level.dimension().identifier().toString()), true);
        return 1;
    }

    private GotoCommand() {
    }
}
