package com.cornspies.fusionfactions.client;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.client.datagen.DataGenerators;
import com.cornspies.fusionfactions.industry.Machine;
import com.cornspies.fusionfactions.power.MachineMenu;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.registry.ModMenuTypes;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.common.NeoForge;

// Client entry point. This class is not loaded on dedicated servers, so client-only code is safe here.
@Mod(value = FusionFactions.MODID, dist = Dist.CLIENT)
public class FusionFactionsClient {
    public FusionFactionsClient(IEventBus modEventBus, ModContainer container) {
        // Config screen under Mods > Fusion Factions > Config
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modEventBus.addListener(DataGenerators::gatherData);
        modEventBus.addListener(DataGenerators::gatherRegistries);
        registerRenderers(modEventBus);
        registerScreens(modEventBus);
        UpgradeTierProperty.register(modEventBus);
        modEventBus.addListener(FusionFactionsClient::registerStandaloneModels);
        modEventBus.addListener(WeaponKeys::register);
        modEventBus.addListener(FusionFactionsClient::registerHudLayers);
        modEventBus.addListener(WeaponItemExtensions::register);
        modEventBus.addListener(GunshotSounds::register);
        modEventBus.addListener(SpinSounds::register);
        modEventBus.addListener(LockOnHud::register);
        modEventBus.addListener(ThreatWarningHud::register);
        modEventBus.addListener(Trails::register);
        modEventBus.addListener(AimData::register);
        NeoForge.EVENT_BUS.addListener(ClientMachineRecipes::onRecipesReceived);
        NeoForge.EVENT_BUS.addListener(ClientMachineRecipes::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(WeaponKeys::beforeClientTick);
        NeoForge.EVENT_BUS.addListener(WeaponKeys::onClientTick);
        // After WeaponKeys, so these see the trigger pulled this tick.
        NeoForge.EVENT_BUS.addListener(WeaponClientEffects::onClientTick);
        NeoForge.EVENT_BUS.addListener(WeaponClientEffects::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(SpinSounds::onClientTick);
        NeoForge.EVENT_BUS.addListener(SpinSounds::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(WeaponKeys::onInteraction);
        NeoForge.EVENT_BUS.addListener(WeaponAim::onClientTick);
        NeoForge.EVENT_BUS.addListener(WeaponAim::onMouseScroll);
        NeoForge.EVENT_BUS.addListener(WeaponAim::onComputeFov);
        NeoForge.EVENT_BUS.addListener(WeaponAim::onPlayerTurn);
        NeoForge.EVENT_BUS.addListener(WeaponAim::onRenderHudLayer);
        NeoForge.EVENT_BUS.addListener(WeaponAim::onRenderHand);
        NeoForge.EVENT_BUS.addListener(LockOnHud::onClientTick);
        NeoForge.EVENT_BUS.addListener(LockOnHud::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(ThreatWarningHud::onClientTick);
        NeoForge.EVENT_BUS.addListener(ThreatWarningHud::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(LoopingSounds::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(SiloGuide::onClientTick);
    }

    private static void registerRenderers(IEventBus modEventBus) {
        DependentDeferredRegister.EntityRenderers entities = DependentDeferredRegister.createEntityRenderers(FusionFactions.MODID);
        entities.registerRenderer(ModEntityTypes.FALLING_CRATE, FallingCrateRenderer::new);
        entities.registerRenderer(ModEntityTypes.MISSILE, MissileRenderer::new);
        entities.registerRenderer(ModEntityTypes.INTERCEPTOR_ROCKET, RocketRenderer::interceptor);
        entities.registerRenderer(ModEntityTypes.GUIDED_ROCKET, RocketRenderer::guided);
        // Bullets are small cyan pellets.
        entities.registerRenderer(ModEntityTypes.BULLET, BulletRenderer::new);
        entities.register(modEventBus);

        DependentDeferredRegister.BlockEntityRenderers blockEntities = DependentDeferredRegister.createBlockEntityRenderers(FusionFactions.MODID);
        blockEntities.registerRenderer(ModBlockEntityTypes.RADAR, RadarDishRenderer::new);
        blockEntities.registerRenderer(ModBlockEntityTypes.INTERCEPTOR, InterceptorRenderer::new);
        blockEntities.registerRenderer(ModBlockEntityTypes.MISSILE_LAUNCHER, MissileLauncherRenderer::new);
        blockEntities.registerRenderer(ModBlockEntityTypes.SILO_HATCH, SiloRenderer::new);
        blockEntities.registerRenderer(ModBlockEntityTypes.SHOP_TERMINAL, ShopTerminalRenderer::new);
        blockEntities.register(modEventBus);
    }

    // Models drawn by renderers rather than as a block or item (tools/machine_models.py, tools/silo_textures.py).
    private static void registerStandaloneModels(ModelEvent.RegisterStandalone event) {
        event.register(RadarDishRenderer.DISH, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("block/radar_dish")));
        event.register(InterceptorRenderer.YOKE, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("block/interceptor_yoke")));
        event.register(InterceptorRenderer.POD, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("block/interceptor_pod")));
        event.register(InterceptorRenderer.TIP, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("block/interceptor_tip")));
        event.register(SiloRenderer.DOOR, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("block/silo/door")));
        event.register(RocketRenderer.INTERCEPTOR, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("entity/interceptor_rocket")));
        event.register(RocketRenderer.GUIDED, SimpleUnbakedStandaloneModel.simpleModelWrapper(FusionFactions.id("entity/guided_rocket")));
    }

    private static void registerScreens(IEventBus modEventBus) {
        DependentDeferredRegister.MenuScreen screens = DependentDeferredRegister.createMenuScreens(FusionFactions.MODID);
        screens.registerScreen(ModMenuTypes.WEAPON_WORKBENCH, WeaponWorkbenchScreen::new);
        screens.registerScreen(ModMenuTypes.MISSILE_LAUNCHER, MissileLauncherScreen::new);
        screens.registerScreen(ModMenuTypes.MISSILE_SILO, MissileLauncherScreen::new);
        screens.registerScreen(ModMenuTypes.RADAR, RadarScreen::new);
        screens.registerScreen(ModMenuTypes.COMBUSTION_GENERATOR, CombustionGeneratorScreen::new);
        screens.registerScreen(ModMenuTypes.CHARGING_STATION, ChargingStationScreen::new);
        screens.registerScreen(ModMenuTypes.INTERCEPTOR, InterceptorScreen::new);
        screens.registerScreen(ModMenuTypes.SHOP, ShopScreen::new);
        for (Machine machine : Machine.values()) {
            screens.registerScreen(ModMenuTypes.machineHolder(machine),
                    (MachineMenu menu, Inventory inventory, Component title) -> new ProcessingMachineScreen(machine, menu, inventory, title));
        }
        screens.register(modEventBus);
    }

    private static void registerHudLayers(RegisterHudLayersEvent event) {
        event.registerAbove(VanillaHudLayers.CAMERA_OVERLAYS, FusionFactions.id("scope"), WeaponAim::renderOverlay);
        event.registerAbove(VanillaHudLayers.HOTBAR, FusionFactions.id("ammo"), AmmoHud::render);
        event.registerAbove(VanillaHudLayers.CROSSHAIR, FusionFactions.id("lock_on"), LockOnHud::render);
        event.registerAbove(VanillaHudLayers.CROSSHAIR, FusionFactions.id("threat_warning"), ThreatWarningHud::render);
    }
}
