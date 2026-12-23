package com.cornspies.fusionfactions.gear;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

// The tactical helmet (D63): armor like a diamond helmet (TacticalArmor), which warns its wearer of lock-ons once a
// threat-warning implant is installed at the weapon workbench.
public class TacticalHelmetItem extends Item {
    public TacticalHelmetItem(Item.Properties properties) {
        super(properties);
    }

    // Combining two helmets would swallow the second one's implant: only a helmet without one can be used up for a repair.
    // (The crafting grid and the grindstone don't combine them at all, ModItems.)
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        if (event.getRight().getItem() instanceof TacticalHelmetItem && TacticalArmor.hasImplant(event.getRight())) {
            event.setCanceled(true);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        if (TacticalArmor.hasImplant(stack)) {
            builder.accept(Component.translatable("tooltip.fusionfactions.tactical_helmet.implant").withStyle(ChatFormatting.AQUA));
        } else {
            builder.accept(Component.translatable("tooltip.fusionfactions.tactical_helmet.no_implant").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
