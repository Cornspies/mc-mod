package com.cornspies.fusionfactions.client;

import java.util.ArrayList;
import java.util.List;

import com.cornspies.fusionfactions.config.MissileConfig;
import com.cornspies.fusionfactions.missile.InterceptorBlockEntity;
import com.cornspies.fusionfactions.power.MachineMenu;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

// Interceptor screen (DESIGN.md §6b.8): its rocket slot, what it's doing, its loaded tubes, its kills and its energy.
public class InterceptorScreen extends MachineScreen {
    public InterceptorScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "interceptor");
    }

    @Override
    protected int energyPerMille() {
        return this.menu.data(0);
    }

    @Override
    protected int capacity() {
        return InterceptorBlockEntity.CAPACITY;
    }

    @Override
    protected List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        switch (InterceptorBlockEntity.status(this.menu)) {
            case READY -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.ready"), TEXT));
            case RELOADING -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.reloading"), TEXT));
            case NO_POWER -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.no_power"), WARNING));
            case NO_ROCKETS -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.no_rockets"), WARNING));
            case SKY_BLOCKED -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.sky_blocked"), WARNING));
            case DISABLED -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.disabled", this.menu.data(3)), WARNING));
            case STARTING -> lines.add(new Line(Component.translatable("fusionfactions.interceptor.state.starting", this.menu.data(3)), TEXT));
        }
        lines.add(new Line(Component.translatable("fusionfactions.interceptor.tubes", this.menu.data(4), InterceptorBlockEntity.TUBES), TEXT));
        lines.add(new Line(Component.translatable("fusionfactions.interceptor.kills", this.menu.data(5)), TEXT));
        lines.add(new Line(Component.translatable("fusionfactions.interceptor.range", MissileConfig.interceptorRange()), DIM));
        return lines;
    }
}
