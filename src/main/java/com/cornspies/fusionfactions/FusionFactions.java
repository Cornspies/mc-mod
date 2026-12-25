package com.cornspies.fusionfactions;

import org.slf4j.Logger;

import com.cornspies.fusionfactions.command.Moderation;
import com.cornspies.fusionfactions.command.ModCommands;
import com.cornspies.fusionfactions.compat.gregtech.EnergyShields;
import com.cornspies.fusionfactions.compat.mekanism.MekanismBuild;
import com.cornspies.fusionfactions.compat.mekanism.MekaSuitModules;
import com.cornspies.fusionfactions.compat.mekanism.MekanismTeleports;
import com.cornspies.fusionfactions.config.ServerConfig;
import com.cornspies.fusionfactions.config.StartupConfig;
import com.cornspies.fusionfactions.gametest.CrateLootGameTests;
import com.cornspies.fusionfactions.gametest.DefenseGameTests;
import com.cornspies.fusionfactions.gametest.EmpGameTests;
import com.cornspies.fusionfactions.gametest.GregTechGameTests;
import com.cornspies.fusionfactions.gametest.HomeGameTests;
import com.cornspies.fusionfactions.gametest.ImpactGameTests;
import com.cornspies.fusionfactions.gametest.MachineGameTests;
import com.cornspies.fusionfactions.gametest.MaterialGameTests;
import com.cornspies.fusionfactions.gametest.MekanismGameTests;
import com.cornspies.fusionfactions.gametest.MissileGameTests;
import com.cornspies.fusionfactions.gametest.PowerGameTests;
import com.cornspies.fusionfactions.gametest.RocketGameTests;
import com.cornspies.fusionfactions.gametest.ShopGameTests;
import com.cornspies.fusionfactions.gametest.StorageGameTests;
import com.cornspies.fusionfactions.gametest.SupplyDropGameTests;
import com.cornspies.fusionfactions.gametest.TeamGameTests;
import com.cornspies.fusionfactions.gametest.TestServer;
import com.cornspies.fusionfactions.gametest.TriggerGameTests;
import com.cornspies.fusionfactions.gametest.UpgradeGameTests;
import com.cornspies.fusionfactions.gametest.WarpGameTests;
import com.cornspies.fusionfactions.gametest.WeaponConfigGameTests;
import com.cornspies.fusionfactions.gametest.WeaponGameTests;
import com.cornspies.fusionfactions.gear.TacticalHelmetItem;
import com.cornspies.fusionfactions.home.HomeTrip;
import com.cornspies.fusionfactions.missile.BattleReports;
import com.cornspies.fusionfactions.missile.MissileManager;
import com.cornspies.fusionfactions.missile.Raids;
import com.cornspies.fusionfactions.missile.RaidWindows;
import com.cornspies.fusionfactions.registry.ModAttachments;
import com.cornspies.fusionfactions.registry.ModBlockEntityTypes;
import com.cornspies.fusionfactions.registry.ModBlocks;
import com.cornspies.fusionfactions.registry.ModCapabilities;
import com.cornspies.fusionfactions.registry.ModConditions;
import com.cornspies.fusionfactions.registry.ModCreativeTabs;
import com.cornspies.fusionfactions.registry.ModDataComponents;
import com.cornspies.fusionfactions.registry.ModEntityTypes;
import com.cornspies.fusionfactions.registry.ModItems;
import com.cornspies.fusionfactions.registry.ModMenuTypes;
import com.cornspies.fusionfactions.registry.ModRecipes;
import com.cornspies.fusionfactions.registry.ModSounds;
import com.cornspies.fusionfactions.registry.OldNames;
import com.cornspies.fusionfactions.shop.Accounts;
import com.cornspies.fusionfactions.shop.Economy;
import com.cornspies.fusionfactions.shop.ShopAnswerPayload;
import com.cornspies.fusionfactions.shop.ShopContentsPayload;
import com.cornspies.fusionfactions.shop.ShopEditPayload;
import com.cornspies.fusionfactions.shop.Shops;
import com.cornspies.fusionfactions.shop.ShopTradePayload;
import com.cornspies.fusionfactions.supplydrop.SupplyDropManager;
import com.cornspies.fusionfactions.util.TeleportLock;
import com.cornspies.fusionfactions.util.TrailPayload;
import com.cornspies.fusionfactions.weapon.ArmorRules;
import com.cornspies.fusionfactions.weapon.BulletEntity;
import com.cornspies.fusionfactions.weapon.GunshotPayload;
import com.cornspies.fusionfactions.weapon.LockOn;
import com.cornspies.fusionfactions.weapon.LockStatePayload;
import com.cornspies.fusionfactions.weapon.ReloadPayload;
import com.cornspies.fusionfactions.weapon.SpinPayload;
import com.cornspies.fusionfactions.weapon.ThreatPayload;
import com.cornspies.fusionfactions.weapon.Trigger;
import com.cornspies.fusionfactions.weapon.TriggerPayload;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHooks;

// Common entry point. Must not reference anything in the client package.
@Mod(FusionFactions.MODID)
public class FusionFactions {
    // Must match mod_id in gradle.properties
    public static final String MODID = "fusionfactions";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FusionFactions(IEventBus modEventBus, ModContainer modContainer) {
        MekanismBuild.check(modContainer);

        OldNames.addAliases();
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntityTypes.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModEntityTypes.ENTITY_TYPES.register(modEventBus);
        ModDataComponents.DATA_COMPONENTS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModSounds.SOUND_EVENTS.register(modEventBus);
        MekaSuitModules.MODULES.register(modEventBus);
        ModMenuTypes.MENU_TYPES.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModConditions.CONDITION_CODECS.register(modEventBus);
        ModRecipes.TYPES.register(modEventBus);
        ModRecipes.SERIALIZERS.register(modEventBus);
        ModRecipes.BOOK_CATEGORIES.register(modEventBus);
        WeaponGameTests.TEST_FUNCTIONS.register(modEventBus);
        WeaponConfigGameTests.TEST_FUNCTIONS.register(modEventBus);
        UpgradeGameTests.TEST_FUNCTIONS.register(modEventBus);
        TriggerGameTests.TEST_FUNCTIONS.register(modEventBus);
        CrateLootGameTests.TEST_FUNCTIONS.register(modEventBus);
        SupplyDropGameTests.TEST_FUNCTIONS.register(modEventBus);
        MissileGameTests.TEST_FUNCTIONS.register(modEventBus);
        ImpactGameTests.TEST_FUNCTIONS.register(modEventBus);
        PowerGameTests.TEST_FUNCTIONS.register(modEventBus);
        MachineGameTests.TEST_FUNCTIONS.register(modEventBus);
        RocketGameTests.TEST_FUNCTIONS.register(modEventBus);
        MekanismGameTests.TEST_FUNCTIONS.register(modEventBus);
        GregTechGameTests.TEST_FUNCTIONS.register(modEventBus);
        MaterialGameTests.TEST_FUNCTIONS.register(modEventBus);
        EmpGameTests.TEST_FUNCTIONS.register(modEventBus);
        StorageGameTests.TEST_FUNCTIONS.register(modEventBus);
        TeamGameTests.TEST_FUNCTIONS.register(modEventBus);
        HomeGameTests.TEST_FUNCTIONS.register(modEventBus);
        WarpGameTests.TEST_FUNCTIONS.register(modEventBus);
        ShopGameTests.TEST_FUNCTIONS.register(modEventBus);
        DefenseGameTests.TEST_FUNCTIONS.register(modEventBus);

        modContainer.registerConfig(ModConfig.Type.SYNCED, ServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.STARTUP, StartupConfig.SPEC);

        modEventBus.addListener(SupplyDropManager::registerTicketController);
        modEventBus.addListener(MissileManager::registerTicketController);
        modEventBus.addListener(RaidWindows::onConfigLoad);
        modEventBus.addListener(RaidWindows::onConfigReload);
        modEventBus.addListener(ModCapabilities::register);
        modEventBus.addListener(EnergyShields::register);
        modEventBus.addListener(ReloadPayload::register);
        modEventBus.addListener(GunshotPayload::register);
        modEventBus.addListener(SpinPayload::register);
        modEventBus.addListener(TriggerPayload::register);
        modEventBus.addListener(LockStatePayload::register);
        modEventBus.addListener(ThreatPayload::register);
        modEventBus.addListener(TrailPayload::register);
        modEventBus.addListener(ShopContentsPayload::register);
        modEventBus.addListener(ShopAnswerPayload::register);
        modEventBus.addListener(ShopTradePayload::register);
        modEventBus.addListener(ShopEditPayload::register);
        modEventBus.addListener(WeaponGameTests::registerTests);
        NeoForge.EVENT_BUS.addListener(SupplyDropManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(ModCommands::register);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ModCommands::registerShort);
        NeoForge.EVENT_BUS.addListener(Moderation::registerPermissions);
        NeoForge.EVENT_BUS.addListener(Economy::registerPermissions);
        NeoForge.EVENT_BUS.addListener(Accounts::onLogin);
        NeoForge.EVENT_BUS.addListener(Accounts::onLogout);
        NeoForge.EVENT_BUS.addListener(Shops::onServerStarted);
        NeoForge.EVENT_BUS.addListener(Shops::onServerStopped);
        NeoForge.EVENT_BUS.addListener(MissileManager::onServerTick);
        NeoForge.EVENT_BUS.addListener(Raids::onServerTick);
        NeoForge.EVENT_BUS.addListener(BattleReports::onServerTick);
        NeoForge.EVENT_BUS.addListener(BattleReports::onServerStopping);
        NeoForge.EVENT_BUS.addListener(BattleReports::onDamage);
        NeoForge.EVENT_BUS.addListener(BattleReports::onDeath);
        NeoForge.EVENT_BUS.addListener(BattleReports::onLogin);
        NeoForge.EVENT_BUS.addListener(TeleportLock::onDamage);
        NeoForge.EVENT_BUS.addListener(MekanismTeleports::onTeleport);
        NeoForge.EVENT_BUS.addListener(HomeTrip::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(HomeTrip::onDamage);
        NeoForge.EVENT_BUS.addListener(ArmorRules::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(BulletEntity::onShieldBlock);
        NeoForge.EVENT_BUS.addListener(TacticalHelmetItem::onAnvilUpdate);
        NeoForge.EVENT_BUS.addListener(Trigger::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(LockOn::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(ModRecipes::sendToClients);
        if (GameTestHooks.isGametestEnabled()) {
            // Last, after everything that loads chunks.
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, TestServer::waitForBackground);
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
