package com.cornspies.fusionfactions.shop;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.FileUtil;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.StrictJsonParser;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// The server's shops (D121). Each has a file in <world>/fusionfactions/shops/, called like the shop. Operators change them in the
// game, or by hand, followed by /ff shop reload.
public final class Shops {
    private static final LevelResource FOLDER = new LevelResource("fusionfactions/shops");
    private static final String FILE_TYPE = ".json";
    private static final int MAX_NAME_LENGTH = 32;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1," + MAX_NAME_LENGTH + "}");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static @Nullable Shops current;

    private final MinecraftServer server;
    private final SortedMap<String, Shop> shops = new TreeMap<>();
    // Shops whose files can't be read. They stay closed, and nothing overwrites the files.
    private final SortedSet<String> broken = new TreeSet<>();

    private Shops(MinecraftServer server) {
        this.server = server;
    }

    public static Shops get(MinecraftServer server) {
        if (current == null || current.server != server) {
            current = new Shops(server);
            current.load();
        }
        return current;
    }

    // Or mistakes in the files would only show in the log when somebody opens a shop.
    public static void onServerStarted(ServerStartedEvent event) {
        get(event.getServer());
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        current = null;
    }

    public @Nullable Shop shop(String name) {
        return this.shops.get(name);
    }

    public SortedMap<String, Shop> all() {
        return Collections.unmodifiableSortedMap(this.shops);
    }

    // Reads all files. What is wrong with them is in the log, too.
    public List<Component> load() {
        this.shops.clear();
        this.broken.clear();
        List<Component> problems = new ArrayList<>();
        Path folder = this.server.getWorldPath(FOLDER);
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + FILE_TYPE)) {
                for (Path file : files) {
                    this.load(file, problems);
                }
            } catch (IOException e) {
                FusionFactions.LOGGER.error("Can't read the shops in {}", folder, e);
                problems.add(Component.translatable("commands.fusionfactions.shop.problem.file", folder.toString(), String.valueOf(e.getMessage())));
            }
        }
        problems.addAll(this.leaks());
        problems.forEach(problem -> FusionFactions.LOGGER.warn("Shops: {}", problem.getString()));
        return problems;
    }

    private void load(Path file, List<Component> problems) {
        String fileName = file.getFileName().toString();
        String name = fileName.substring(0, fileName.length() - FILE_TYPE.length());
        if (!isName(name)) {
            problems.add(Component.translatable("commands.fusionfactions.shop.problem.name", fileName, MAX_NAME_LENGTH));
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            this.shops.put(name, this.read(name, GsonHelper.convertToJsonObject(StrictJsonParser.parse(reader), "shop"), problems));
        } catch (IOException | JsonParseException e) {
            this.broken.add(name);
            problems.add(Component.translatable("commands.fusionfactions.shop.problem.file", fileName, String.valueOf(e.getMessage())));
        }
    }

    private Shop read(String name, JsonObject json, List<Component> problems) {
        DynamicOps<JsonElement> ops = this.server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        List<ShopOffer> offers = new ArrayList<>();
        List<JsonElement> unreadable = new ArrayList<>();
        int number = 0;
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "offers", new JsonArray())) {
            int offer = ++number;
            if (offers.size() == Shop.MAX_OFFERS) {
                unreadable.add(element);
                problems.add(Component.translatable("commands.fusionfactions.shop.problem.offer", name, offer, Component.translatable("fusionfactions.shop.error.full", Shop.MAX_OFFERS)));
                continue;
            }
            ShopOffer.CODEC.parse(ops, element).ifSuccess(offers::add).ifError(error -> {
                unreadable.add(element);
                problems.add(Component.translatable("commands.fusionfactions.shop.problem.offer", name, offer, problem(element, error.message())));
            });
        }
        String title = GsonHelper.getAsString(json, "title", name);
        return new Shop(title.length() > Shop.MAX_TITLE_LENGTH ? title.substring(0, Shop.MAX_TITLE_LENGTH) : title, offers, unreadable);
    }

    // Why an offer can't be read. The most likely mistake in a file written by hand is an item that doesn't exist.
    private static Component problem(JsonElement offer, String error) {
        JsonElement item = offer instanceof JsonObject object ? object.get("item") : null;
        if (item instanceof JsonObject object) {
            item = object.get("id");
        }
        if (item != null && GsonHelper.isStringValue(item)) {
            Identifier id = Identifier.tryParse(item.getAsString());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                return Component.translatable("commands.fusionfactions.shop.problem.item", item.getAsString());
            }
        }
        return Component.literal(error);
    }

    private JsonObject write(Shop shop) {
        DynamicOps<JsonElement> ops = this.server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        JsonArray offers = new JsonArray();
        for (ShopOffer offer : shop.offers()) {
            offers.add(ShopOffer.CODEC.encodeStart(ops, offer).getOrThrow(JsonParseException::new));
        }
        shop.unreadable().forEach(offers::add);
        JsonObject json = new JsonObject();
        json.addProperty("title", shop.title());
        json.add("offers", offers);
        return json;
    }

    // Null: it's done. Otherwise the reason why not, as for the rest of these.
    public @Nullable Component create(String name, String title) {
        if (!isName(name)) {
            return Component.translatable("commands.fusionfactions.shop.error.bad_name", MAX_NAME_LENGTH);
        }
        if (this.shops.containsKey(name) || this.broken.contains(name)) {
            return Component.translatable("commands.fusionfactions.shop.error.exists", name);
        }
        return this.save(name, new Shop(title, List.of(), List.of()));
    }

    // Writes the file first: what can't be saved doesn't change either.
    public @Nullable Component save(String name, Shop shop) {
        Path file = this.file(name);
        Path written = file.resolveSibling(name + ".json.new");
        try {
            FileUtil.createDirectoriesSafe(file.getParent());
            Files.writeString(written, GSON.toJson(this.write(shop)));
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | JsonParseException e) {
            FusionFactions.LOGGER.error("Can't save the shop {}", name, e);
            return Component.translatable("commands.fusionfactions.shop.error.save", String.valueOf(e.getMessage()));
        }
        this.shops.put(name, shop);
        return null;
    }

    // A shop can be a lot of work, so its file stays, under another name.
    public @Nullable Component delete(String name) {
        Path file = this.file(name);
        try {
            Files.move(file, file.resolveSibling(name + ".json.old"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            FusionFactions.LOGGER.error("Can't remove the shop {}", name, e);
            return Component.translatable("commands.fusionfactions.shop.error.save", String.valueOf(e.getMessage()));
        }
        this.shops.remove(name);
        return null;
    }

    // Why nobody can open the shop. Null: they can.
    public @Nullable Component error(String name) {
        if (this.shops.containsKey(name)) {
            return null;
        }
        return this.broken.contains(name) ? Component.translatable("commands.fusionfactions.shop.error.broken", name)
                : Component.translatable("commands.fusionfactions.shop.error.unknown", name);
    }

    public Path file(String name) {
        return this.server.getWorldPath(FOLDER).resolve(name + FILE_TYPE);
    }

    private static boolean isName(String name) {
        return NAME.matcher(name).matches() && FileUtil.isPathPartPortable(name);
    }

    // What an item costs, or is worth, in one of the shops.
    private record Price(String shop, long money, int count) {
        boolean isLessThan(Price other) {
            return this.money * other.count < other.money * this.count;
        }
    }

    // Everything that can be bought in one shop and sold for more in another, or in the same: money out of nothing.
    private List<Component> leaks() {
        Set<ItemStackTemplate> items = new LinkedHashSet<>();
        this.shops.values().forEach(shop -> shop.offers().forEach(offer -> items.add(offer.item().withCount(1))));
        List<Component> leaks = new ArrayList<>();
        for (ItemStackTemplate item : items) {
            Component leak = this.leak(item);
            if (leak != null) {
                leaks.add(leak);
            }
        }
        return leaks;
    }

    @Nullable Component leak(ItemStackTemplate item) {
        Price cheapest = null;
        Price best = null;
        for (Map.Entry<String, Shop> shop : this.shops.entrySet()) {
            for (ShopOffer offer : shop.getValue().offers()) {
                if (!offer.isFor(item)) {
                    continue;
                }
                Price buy = new Price(shop.getKey(), offer.buy(), offer.item().count());
                Price sell = new Price(shop.getKey(), offer.sell(), offer.item().count());
                if (offer.buy() > 0L && (cheapest == null || buy.isLessThan(cheapest))) {
                    cheapest = buy;
                }
                if (offer.sell() > 0L && (best == null || best.isLessThan(sell))) {
                    best = sell;
                }
            }
        }
        return cheapest == null || best == null || !cheapest.isLessThan(best) ? null
                : Component.translatable("fusionfactions.shop.leak" + (cheapest.shop().equals(best.shop()) ? ".same" : ""), item.create().getHoverName(), cheapest.shop(), best.shop())
                        .withStyle(ChatFormatting.GOLD);
    }
}
