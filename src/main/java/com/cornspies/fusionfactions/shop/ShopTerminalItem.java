package com.cornspies.fusionfactions.shop;

import java.util.function.Consumer;

import com.cornspies.fusionfactions.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

// Says which shop the terminal will open (D121).
public class ShopTerminalItem extends BlockItem {
    public ShopTerminalItem(Block block, Item.Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        String shop = stack.get(ModDataComponents.SHOP.get());
        lines.accept((shop == null ? Component.translatable("tooltip.fusionfactions.shop_terminal.no_shop") : Component.translatable("tooltip.fusionfactions.shop_terminal", shop))
                .withStyle(ChatFormatting.GRAY));
    }
}
