package com.cornspies.fusionfactions.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.cornspies.fusionfactions.FusionFactions;
import com.cornspies.fusionfactions.shop.Money;
import com.cornspies.fusionfactions.shop.ShopAnswerPayload;
import com.cornspies.fusionfactions.shop.ShopContentsPayload;
import com.cornspies.fusionfactions.shop.ShopEditPayload;
import com.cornspies.fusionfactions.shop.ShopMenu;
import com.cornspies.fusionfactions.shop.ShopOffer;
import com.cornspies.fusionfactions.shop.ShopTradePayload;
import com.cornspies.fusionfactions.shop.Trading;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

// An open shop (D121): what it deals in on the left, the chosen offer and the buttons to buy and sell it on the right, above the
// player's inventory. Clicking an item there shows what the shop pays for it. Whoever may change the shop can switch to that with the
// pencil: then the same place holds what the offer says, and clicking an item adds an offer for it.
public class ShopScreen extends AbstractContainerScreen<ShopMenu> {
    private static final Identifier BACKGROUND = FusionFactions.id("textures/gui/container/shop.png");
    private static final Identifier COIN = FusionFactions.id("container/shop/coin");
    private static final Identifier EDIT = FusionFactions.id("container/shop/edit");
    // These match tools/shop_textures.py.
    private static final int WIDTH = 314;
    private static final int HEIGHT = 207;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 32;
    private static final int LIST_WIDTH = 128;
    private static final int LIST_HEIGHT = 169;
    private static final int OFFER_HEIGHT = 21;
    private static final int DISPLAY_X = 145;
    private static final int DISPLAY_Y = 18;
    private static final int DISPLAY_WIDTH = 160;
    private static final int DISPLAY_HEIGHT = 54;
    // Three rows of buttons or fields between the display and the inventory.
    private static final int ROW_X = 144;
    private static final int ROW_Y = 76;
    private static final int ROW_WIDTH = 163;
    private static final int ROW_STEP = 15;
    private static final int ROW_HEIGHT = 14;
    private static final int FIELD_X = 208;
    private static final int FIELD_WIDTH = 50;
    private static final int LINE_HEIGHT = 9;
    // The display's lines for messages. Longer ones take all of it.
    private static final int MESSAGE_LINES = 3;

    private static final int NAME = 0xFFE4F2E7;
    private static final int TEXT = 0xFF7CE08F;
    private static final int DIM = 0xFF62A673;
    private static final int WARNING = 0xFFE0A030;
    private static final int GOLD = 0xFFF0B432;
    private static final int LABEL = 0xFF404040;
    private static final int NONE = -1;

    // What the screen shows, of what the menu has been told.
    private @Nullable ShopContentsPayload shown;
    private @Nullable ShopAnswerPayload heard;
    private List<FormattedCharSequence> message = List.of();
    private int messageColor;
    private int messageTicks;

    // The chosen offer, by its place in the shop.
    private int selected = NONE;
    private boolean editing;
    // An item to add an offer for, and its slot; NONE if it isn't from the inventory.
    private ItemStack adding = ItemStack.EMPTY;
    private int addingSlot = NONE;
    // Between a change and the server's answer: which offer to show then.
    private boolean waiting;
    private int selectNext = NONE;
    private boolean sureToRemove;

    private OfferList list;
    private EditBox search;
    private NumberBox times;
    private Button less;
    private Button more;
    private Button buy;
    private Button buyMost;
    private Button sell;
    private Button sellMost;
    private Button edit;
    private NumberBox count;
    private NumberBox buyPrice;
    private NumberBox sellPrice;
    private Button save;
    private Button remove;
    private Button up;
    private Button down;

    public ShopScreen(ShopMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    // Runs again when the window's size changes; what has been typed and chosen stays.
    @Override
    protected void init() {
        super.init();
        this.search = this.addRenderableWidget(new EditBox(this.font, this.leftPos + LIST_X - 1, this.topPos + 16, LIST_WIDTH + 2, 14, this.search, text("search")));
        this.search.setHint(text("search").withStyle(EditBox.SEARCH_HINT_STYLE));
        this.search.setResponder(text -> this.fillList());

        double scroll = this.list == null ? 0.0 : this.list.scrollAmount();
        this.list = this.addRenderableWidget(new OfferList());

        this.less = this.addRow(0, 0, 14, Component.literal("-"), "less", () -> this.addTimes(-1));
        this.times = this.addField(0, ROW_X + 16, 34, 4, this.times, text("times"));
        this.more = this.addRow(0, 52, 14, Component.literal("+"), "more", () -> this.addTimes(1));
        this.buy = this.addRow(1, 0, 124, Component.empty(), null, () -> this.trade(true));
        this.buyMost = this.addRow(1, 126, ROW_WIDTH - 126, text("most"), "most.buy", () -> this.setTimes(this.most(true)));
        this.sell = this.addRow(2, 0, 124, Component.empty(), null, () -> this.trade(false));
        this.sellMost = this.addRow(2, 126, ROW_WIDTH - 126, text("most"), "most.sell", () -> this.setTimes(this.most(false)));
        if (this.times.getValue().isEmpty()) {
            this.setTimes(1);
        }

        this.edit = this.addRenderableWidget(new EditButton(this.leftPos + WIDTH - 21, this.topPos + 2));
        this.count = this.addField(0, FIELD_X, FIELD_WIDTH, 2, this.count, text("edit.count"));
        this.buyPrice = this.addField(1, FIELD_X, FIELD_WIDTH, 10, this.buyPrice, text("edit.buy"));
        this.sellPrice = this.addField(2, FIELD_X, FIELD_WIDTH, 10, this.sellPrice, text("edit.sell"));
        int buttons = FIELD_X + FIELD_WIDTH + 3 - ROW_X;
        this.save = this.addRow(0, buttons, ROW_WIDTH - buttons, Component.empty(), null, this::save);
        this.remove = this.addRow(1, buttons, ROW_WIDTH - buttons, Component.empty(), null, this::remove);
        this.up = this.addRow(2, buttons, 22, Component.literal("▲"), "edit.up", () -> this.move(ShopEditPayload.Action.UP, -1));
        this.down = this.addRow(2, buttons + 24, 22, Component.literal("▼"), "edit.down", () -> this.move(ShopEditPayload.Action.DOWN, 1));

        this.fillList();
        this.list.setScrollAmount(scroll);
        this.updateWidgets();
    }

    private Button addRow(int row, int x, int width, Component label, @Nullable String tooltip, Runnable action) {
        return this.addRenderableWidget(Button.builder(label, button -> action.run())
                .bounds(this.leftPos + ROW_X + x, this.topPos + ROW_Y + row * ROW_STEP, width, ROW_HEIGHT)
                .tooltip(tooltip == null ? null : Tooltip.create(text(tooltip))).build());
    }

    private NumberBox addField(int row, int x, int width, int digits, @Nullable NumberBox old, Component name) {
        NumberBox box = new NumberBox(this.font, this.leftPos + x, this.topPos + ROW_Y + row * ROW_STEP, width, ROW_HEIGHT, old, name);
        box.setMaxLength(digits);
        return this.addRenderableWidget(box);
    }

    private static MutableComponent text(String name, Object... details) {
        return Component.translatable("fusionfactions.shop." + name, details);
    }

    // --- What the server says ---

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.menu.answer() != this.heard) {
            this.heard = this.menu.answer();
            this.waiting = false;
            if (!this.heard.done()) {
                this.selectNext = NONE;
            } else if (!this.editing) {
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EXPERIENCE_ORB_PICKUP), 0.8F, 0.25F));
            }
            this.say(this.heard.message().orElseThrow(), this.heard.done() ? TEXT : WARNING);
        }
        if (this.messageTicks > 0 && --this.messageTicks == 0) {
            this.message = List.of();
        }
        if (this.menu.contents() != this.shown) {
            this.showContents(this.menu.contents());
        }
        this.updateWidgets();
    }

    private void say(Component message, int color) {
        this.message = this.font.split(message, DISPLAY_WIDTH - 6);
        this.messageColor = color;
        this.messageTicks = 60 + 2 * message.getString().length();
    }

    private void showContents(ShopContentsPayload contents) {
        ShopOffer before = this.offer();
        this.shown = contents;
        this.editing &= contents.editable();
        if (this.selectNext != NONE) {
            // A change of ours.
            this.adding = ItemStack.EMPTY;
            this.choose(Math.min(this.selectNext, contents.offers().size() - 1));
            this.selectNext = NONE;
        } else if (before != null && !before.equals(this.offer())) {
            int now = contents.offers().indexOf(before);
            if (now == NONE) {
                this.choose(NONE);
            } else {
                this.selected = now;
            }
        }
        this.fillList();
    }

    private List<ShopOffer> offers() {
        return this.shown == null ? List.of() : this.shown.offers();
    }

    // The chosen one.
    private @Nullable ShopOffer offer() {
        return this.selected >= 0 && this.selected < this.offers().size() ? this.offers().get(this.selected) : null;
    }

    // --- The list ---

    private void fillList() {
        double scroll = this.list.scrollAmount();
        String wanted = this.search.getValue().strip().toLowerCase(Locale.ROOT);
        List<OfferEntry> entries = new ArrayList<>();
        for (int i = 0; i < this.offers().size(); i++) {
            OfferEntry entry = new OfferEntry(i, this.offers().get(i));
            if (entry.name.getString().toLowerCase(Locale.ROOT).contains(wanted) || entry.offer.item().item().getRegisteredName().contains(wanted)) {
                entries.add(entry);
            }
        }
        this.list.replaceEntries(entries);
        this.list.setScrollAmount(scroll);
        this.list.mark(this.selected);
    }

    private void choose(int offer) {
        this.selected = offer;
        this.adding = ItemStack.EMPTY;
        this.sureToRemove = false;
        this.setTimes(1);
        ShopOffer chosen = this.offer();
        if (chosen != null) {
            this.setFields(chosen.item().count(), chosen.buy(), chosen.sell());
        }
    }

    // An item in the player's inventory.
    private void itemClicked(Slot slot) {
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) {
            return;
        }
        if (this.editing) {
            this.startAdding(stack, slot.index);
            return;
        }
        int bought = NONE;
        boolean likeNew = true;
        for (int i = this.offers().size() - 1; i >= 0; i--) {
            ShopOffer offer = this.offers().get(i);
            if (offer.sell() > 0L && stack.is(offer.item().item())) {
                likeNew = ItemStack.isSameItemSameComponents(stack, offer.item().create());
                if (likeNew) {
                    bought = i;
                }
            }
        }
        if (bought == NONE) {
            this.say(text(likeNew ? "not_bought" : "only_new", stack.getHoverName()), WARNING);
            return;
        }
        this.choose(bought);
        this.message = List.of();
        this.setTimes(this.most(false));
        this.search.setValue("");
        this.list.mark(bought);
        this.updateWidgets();
    }

    // Moving items around has no place here, so clicks on them have a meaning of their own.
    @Override
    protected void slotClicked(@Nullable SlotWidget widget, int slotId, int button, ContainerInput input) {
        if (input == ContainerInput.SWAP || input == ContainerInput.THROW) {
            super.slotClicked(widget, slotId, button, input);
        } else if (widget != null && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
            this.itemClicked(widget.slot());
        }
    }

    // --- Buying and selling ---

    private int times() {
        return (int) Math.min(this.times.number(), Trading.MAX_TIMES);
    }

    private void setTimes(int times) {
        this.times.setValue(String.valueOf(times));
    }

    private void addTimes(int change) {
        this.setTimes(Math.clamp(this.times() + (long) change * (this.minecraft.hasShiftDown() ? 10 : 1), 1, Trading.MAX_TIMES));
    }

    // How often it can be bought with this money and room, or sold with these items; at least once, to see what that takes.
    private int most(boolean buy) {
        ShopOffer offer = this.offer();
        if (offer == null || (buy ? offer.buy() : offer.sell()) <= 0L) {
            return 1;
        }
        Inventory inventory = this.minecraft.player.getInventory();
        ItemStack item = offer.item().create();
        long most = buy ? Math.min(this.menu.money() / offer.buy(), Trading.room(inventory, item) / item.getCount()) : Trading.count(inventory, item) / item.getCount();
        return Math.clamp(most, 1, Trading.MAX_TIMES);
    }

    private void trade(boolean buy) {
        if (this.offer() != null && this.times() > 0) {
            ClientPacketDistributor.sendToServer(new ShopTradePayload(this.menu.containerId, this.shown.revision(), this.selected, buy, this.times()));
        }
    }

    // --- Changing the shop ---

    public boolean isEditing() {
        return this.editing;
    }

    // From the inventory, or from a recipe viewer (NONE).
    private void startAdding(ItemStack stack, int slot) {
        this.adding = stack.copy();
        this.addingSlot = slot;
        this.sureToRemove = false;
        this.setFields(stack.getCount(), 0L, 0L);
        this.message = List.of();
        this.setFocused(this.buyPrice);
        this.updateWidgets();
    }

    public void startAdding(ItemStack stack) {
        this.startAdding(stack, NONE);
    }

    private void setFields(int count, long buy, long sell) {
        this.count.setValue(String.valueOf(count));
        this.buyPrice.setValue(buy == 0L ? "" : String.valueOf(buy));
        this.sellPrice.setValue(sell == 0L ? "" : String.valueOf(sell));
    }

    private boolean isChanged() {
        ShopOffer offer = this.offer();
        return offer != null && (this.count.number() != offer.item().count() || this.buyPrice.number() != offer.buy() || this.sellPrice.number() != offer.sell());
    }

    private void save() {
        if (!this.adding.isEmpty()) {
            // Below the one that was chosen before, or at the end.
            int place = this.offer() == null ? this.offers().size() : this.selected + 1;
            this.change(ShopEditPayload.Action.ADD, place, place);
        } else if (this.isChanged()) {
            this.change(ShopEditPayload.Action.CHANGE, this.selected, this.selected);
        }
    }

    private void remove() {
        if (!this.adding.isEmpty()) {
            this.choose(this.selected);
        } else if (!this.sureToRemove) {
            this.sureToRemove = true;
        } else {
            this.change(ShopEditPayload.Action.REMOVE, this.selected, this.selected);
        }
        this.updateWidgets();
    }

    private void move(ShopEditPayload.Action action, int by) {
        this.change(action, this.selected, this.selected + by);
    }

    // next: the offer to show once it's done.
    private void change(ShopEditPayload.Action action, int offer, int next) {
        if (this.shown == null || this.waiting) {
            return;
        }
        this.waiting = true;
        this.selectNext = next;
        this.sureToRemove = false;
        boolean fromInventory = this.addingSlot != NONE;
        ClientPacketDistributor.sendToServer(new ShopEditPayload(this.menu.containerId, this.shown.revision(), action, offer, fromInventory ? this.addingSlot : NONE,
                fromInventory ? ItemStack.EMPTY : this.adding, (int) this.count.number(), this.buyPrice.number(), this.sellPrice.number()));
    }

    // --- Widgets ---

    private void updateWidgets() {
        ShopOffer offer = this.offer();
        boolean adding = !this.adding.isEmpty();
        boolean trading = !this.editing && offer != null;
        for (var widget : List.of(this.less, this.times, this.more, this.buy, this.buyMost, this.sell, this.sellMost)) {
            widget.setVisible(trading);
        }
        this.edit.setVisible(this.shown != null && this.shown.editable());
        for (var widget : List.of(this.count, this.buyPrice, this.sellPrice, this.save, this.remove)) {
            widget.setVisible(this.editing && (offer != null || adding));
        }
        this.up.setVisible(this.editing && offer != null && !adding);
        this.down.setVisible(this.up.isVisible());
        if (trading) {
            this.updateTrade(this.buy, this.buyMost, offer, true);
            this.updateTrade(this.sell, this.sellMost, offer, false);
            this.less.active = this.times() > 1;
            this.more.active = this.times() < Trading.MAX_TIMES;
        } else if (this.editing) {
            this.save.setMessage(text(adding ? "edit.add" : "edit.save"));
            this.save.active = !this.waiting && this.count.number() > 0L && this.buyPrice.number() + this.sellPrice.number() > 0L && (adding || this.isChanged());
            this.remove.setMessage(text(adding ? "edit.cancel" : this.sureToRemove ? "edit.sure" : "edit.remove"));
            this.remove.active = !this.waiting;
            // Among what the search leaves, up and down would mean something else.
            boolean sorted = !this.waiting && this.search.getValue().isBlank();
            this.up.active = sorted && this.selected > 0;
            this.down.active = sorted && this.selected < this.offers().size() - 1;
        }
    }

    private void updateTrade(Button button, Button most, ShopOffer offer, boolean buy) {
        long price = buy ? offer.buy() : offer.sell();
        button.active = price > 0L && this.times() > 0;
        most.active = price > 0L;
        if (price <= 0L) {
            button.setMessage(text(buy ? "buy.none" : "sell.none"));
            return;
        }
        ItemStack item = offer.item().create();
        int count = item.getCount() * this.times();
        Inventory inventory = this.minecraft.player.getInventory();
        boolean possible = buy ? this.menu.money() >= price * this.times() && Trading.room(inventory, item) >= count : Trading.count(inventory, item) >= count;
        MutableComponent label = text(buy ? "buy" : "sell", count, Money.number(price * this.times()));
        // Red: the server is going to say why not.
        button.setMessage(possible ? label : label.withStyle(ChatFormatting.RED));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Or the keyboard would go on writing into it.
        if (this.getFocused() instanceof EditBox box && !box.isMouseOver(event.x(), event.y())) {
            this.setFocused(null);
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && this.editing && this.getFocused() instanceof NumberBox) {
            this.updateWidgets();
            if (this.save.active) {
                this.save();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    // --- Drawing ---

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        graphics.blit(GuiPipeline.TEXTURED, BACKGROUND, this.leftPos, this.topPos, 0.0F, 0.0F, WIDTH, HEIGHT, 512, 256);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        int right = this.edit.isVisible() ? WIDTH - 25 : WIDTH - 8;
        String money = Money.text(this.menu.money()).getString();
        int moneyX = right - this.font.width(money);
        graphics.text(this.font, money, moneyX, 5, LABEL, false);
        graphics.blitSprite(GuiPipeline.TEXTURED, COIN, moneyX - 11, 5, 8, 8);
        graphics.text(this.font, this.clipped(this.title, moneyX - 11 - 4 - this.titleLabelX), this.titleLabelX, 5, LABEL, false);
        if (this.offers().isEmpty() || this.list.children().isEmpty()) {
            graphics.centeredText(this.font, text(this.shown == null ? "loading" : this.offers().isEmpty() ? "empty" : "no_match"), LIST_X + LIST_WIDTH / 2, LIST_Y + 8, DIM);
        }
        this.extractDisplay(graphics);
        if (this.editing && this.save.isVisible()) {
            graphics.text(this.font, text("edit.count"), ROW_X + 1, ROW_Y + 3, LABEL, false);
            graphics.text(this.font, text("edit.buy"), ROW_X + 1, ROW_Y + ROW_STEP + 3, LABEL, false);
            graphics.text(this.font, text("edit.sell"), ROW_X + 1, ROW_Y + 2 * ROW_STEP + 3, LABEL, false);
        } else if (this.times.isVisible() && this.offer().item().count() > 1) {
            graphics.text(this.font, text("times.items", this.times() * this.offer().item().count()), ROW_X + 70, ROW_Y + 3, LABEL, false);
        }
    }

    private FormattedCharSequence clipped(Component text, int width) {
        return this.font.width(text) <= width ? text.getVisualOrderText() : ComponentRenderUtils.clipText(text, this.font, width);
    }

    private ItemStack displayed() {
        ShopOffer offer = this.offer();
        return !this.adding.isEmpty() ? this.adding : offer == null ? ItemStack.EMPTY : offer.item().create();
    }

    private void extractDisplay(GuiGraphicsExtractor graphics) {
        ItemStack stack = this.displayed();
        int x = DISPLAY_X + 3;
        int y = DISPLAY_Y + 3;
        if (this.message.size() <= MESSAGE_LINES) {
            if (stack.isEmpty()) {
                if (this.message.isEmpty()) {
                    for (FormattedCharSequence line : this.font.split(text(this.editing ? "hint.edit" : "hint"), DISPLAY_WIDTH - 6)) {
                        graphics.text(this.font, line, x, y, DIM, false);
                        y += LINE_HEIGHT;
                    }
                }
            } else {
                graphics.item(stack, x, y);
                graphics.itemDecorations(this.font, stack, x, y);
                graphics.text(this.font, this.clipped(stack.getHoverName(), DISPLAY_WIDTH - 26), x + 21, y, NAME, false);
                Component state = !this.adding.isEmpty() ? text("edit.new") : text("have", Money.number(Trading.count(this.minecraft.player.getInventory(), stack)));
                graphics.text(this.font, state, x + 21, y + 10, DIM, false);
            }
            y = DISPLAY_Y + DISPLAY_HEIGHT - MESSAGE_LINES * LINE_HEIGHT;
        }
        for (FormattedCharSequence line : this.message) {
            graphics.text(this.font, line, x, y, this.messageColor, false);
            y += LINE_HEIGHT;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        Hovered hovered = this.hovered(graphics.mouseX(), graphics.mouseY());
        if (hovered != null && hovered.icon().containsPoint(graphics.mouseX(), graphics.mouseY())) {
            graphics.setTooltipForNextFrame(this.font, hovered.stack(), graphics.mouseX(), graphics.mouseY());
        }
    }

    // What is under the mouse apart from the inventory: an item, where it is, and where its icon is.
    public record Hovered(ItemStack stack, ScreenRectangle area, ScreenRectangle icon) {
    }

    public @Nullable Hovered hovered(double mouseX, double mouseY) {
        ScreenRectangle display = this.display();
        if (display.containsPoint((int) mouseX, (int) mouseY)) {
            ItemStack stack = this.message.size() > MESSAGE_LINES ? ItemStack.EMPTY : this.displayed();
            return stack.isEmpty() ? null : new Hovered(stack, display, new ScreenRectangle(display.left() + 3, display.top() + 3, 16, 16));
        }
        return this.list.isMouseOver(mouseX, mouseY) && this.list.entryAt(mouseX, mouseY) instanceof OfferEntry entry
                ? new Hovered(entry.stack, entry.getRectangle(), new ScreenRectangle(entry.getContentX(), entry.getContentY(), 16, 16)) : null;
    }

    // Where a recipe viewer's items can be dropped to add them.
    public ScreenRectangle display() {
        return new ScreenRectangle(this.leftPos + DISPLAY_X, this.topPos + DISPLAY_Y, DISPLAY_WIDTH, DISPLAY_HEIGHT);
    }

    // Prices in the list: 9,999, then 12.5k, 125k, 1.25M and so on.
    private static String shortNumber(long number) {
        if (number < 10_000L) {
            return Money.number(number);
        }
        boolean millions = number >= 1_000_000L;
        double value = number / (millions ? 1_000_000.0 : 1_000.0);
        // Never more than it is.
        int decimals = value >= 100.0 ? 0 : value >= 10.0 ? 1 : 2;
        double step = Math.pow(10.0, decimals);
        String digits = String.format(Locale.ROOT, "%." + decimals + "f", Math.floor(value * step) / step);
        return (digits.contains(".") ? digits.replaceAll("\\.?0+$", "") : digits) + (millions ? "M" : "k");
    }

    private class OfferList extends ObjectSelectionList<OfferEntry> {
        OfferList() {
            super(ShopScreen.this.minecraft, LIST_WIDTH, LIST_HEIGHT, 0, OFFER_HEIGHT);
            this.updateSizeAndPosition(LIST_WIDTH, LIST_HEIGHT, ShopScreen.this.leftPos + LIST_X, ShopScreen.this.topPos + LIST_Y);
        }

        // Shows this one as the chosen one.
        void mark(int offer) {
            super.setSelected(this.children().stream().filter(entry -> entry.index == offer).findFirst().orElse(null));
        }

        // The player chooses one.
        @Override
        public void setSelected(@Nullable OfferEntry entry) {
            super.setSelected(entry);
            ShopScreen.this.choose(entry == null ? NONE : entry.index);
            ShopScreen.this.message = List.of();
            ShopScreen.this.updateWidgets();
        }

        @Nullable OfferEntry entryAt(double x, double y) {
            return this.getEntryAtPosition(x, y);
        }

        @Override
        public int getRowWidth() {
            return LIST_WIDTH - this.scrollbarWidth() - 2;
        }

        @Override
        public int getRowLeft() {
            return this.getX() + 1;
        }

        @Override
        protected int scrollBarX() {
            return this.getRight() - this.scrollbarWidth();
        }

        // Both are part of the screen's texture.
        @Override
        protected void extractListBackground(GuiGraphicsExtractor graphics) {
        }

        @Override
        protected void extractListSeparators(GuiGraphicsExtractor graphics) {
        }

        @Override
        protected void extractSelection(GuiGraphicsExtractor graphics, OfferEntry entry, int outlineColor) {
            boolean chosen = entry == this.getSelected();
            graphics.fill(entry.getX(), entry.getY(), entry.getX() + entry.getWidth(), entry.getY() + entry.getHeight(), chosen ? 0xFF24452E : 0xFF1A2B20);
            if (chosen) {
                graphics.outline(entry.getX(), entry.getY(), entry.getWidth(), entry.getHeight(), DIM);
            }
        }
    }

    private class OfferEntry extends ObjectSelectionList.Entry<OfferEntry> {
        private final int index;
        private final ShopOffer offer;
        private final ItemStack stack;
        private final Component name;

        OfferEntry(int index, ShopOffer offer) {
            this.index = index;
            this.offer = offer;
            this.stack = offer.item().create();
            this.name = this.stack.getHoverName();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
            Font font = ShopScreen.this.font;
            int x = this.getContentX();
            int y = this.getContentY();
            graphics.item(this.stack, x, y);
            graphics.itemDecorations(font, this.stack, x, y);
            graphics.text(font, ShopScreen.this.clipped(this.name, this.getContentWidth() - 19), x + 19, y, NAME, false);
            if (this.offer.buy() > 0L) {
                graphics.text(font, ShopScreen.text("price.buy", shortNumber(this.offer.buy())), x + 19, y + 9, TEXT, false);
            }
            if (this.offer.sell() > 0L) {
                Component price = ShopScreen.text("price.sell", shortNumber(this.offer.sell()));
                graphics.text(font, price, this.getContentRight() - font.width(price), y + 9, GOLD, false);
            }
        }

        @Override
        public Component getNarration() {
            MutableComponent narration = Component.empty().append(this.name).append(" x " + this.stack.getCount());
            if (this.offer.buy() > 0L) {
                narration.append(", ").append(ShopScreen.text("price.buy", Money.number(this.offer.buy())));
            }
            if (this.offer.sell() > 0L) {
                narration.append(", ").append(ShopScreen.text("price.sell", Money.number(this.offer.sell())));
            }
            return narration;
        }
    }

    // Takes digits only.
    private static class NumberBox extends EditBox {
        NumberBox(Font font, int x, int y, int width, int height, @Nullable NumberBox old, Component name) {
            super(font, x, y, width, height, old, name);
        }

        @Override
        public void insertText(String text) {
            String digits = text.replaceAll("[^0-9]", "");
            // Anything else leaves alone what is selected.
            if (!digits.isEmpty() || text.isEmpty()) {
                super.insertText(digits);
            }
        }

        // Empty counts as 0. The length of the field keeps it well within a long.
        long number() {
            return this.getValue().isEmpty() ? 0L : Long.parseLong(this.getValue());
        }
    }

    // Switches between trading and changing the shop.
    private class EditButton extends Button {
        EditButton(int x, int y) {
            super(x, y, 14, 14, ShopScreen.text("edit"), button -> {
                ShopScreen.this.editing = !ShopScreen.this.editing;
                ShopScreen.this.choose(ShopScreen.this.selected);
                ShopScreen.this.updateWidgets();
            }, DEFAULT_NARRATION);
            this.setTooltip(Tooltip.create(this.getMessage()));
            this.setOverrideRenderHighlightedSprite(() -> ShopScreen.this.editing || this.isHighlighted());
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics) {
            this.extractDefaultSprite(graphics);
            graphics.blitSprite(GuiPipeline.TEXTURED, EDIT, this.getX() + 3, this.getY() + 3, 8, 8);
        }
    }
}
