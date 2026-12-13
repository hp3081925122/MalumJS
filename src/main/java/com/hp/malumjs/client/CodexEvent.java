package com.hp.malumjs.client;

import dev.latvian.mods.kubejs.typings.Info;

import com.sammy.malum.client.screen.codex.pages.BookPage;
import com.sammy.malum.client.screen.codex.pages.recipe.RuneworkingPage;
import com.sammy.malum.client.screen.codex.pages.recipe.SpiritFocusingPage;
import com.sammy.malum.client.screen.codex.pages.recipe.SpiritInfusionPage;
import com.sammy.malum.client.screen.codex.pages.recipe.SpiritRiteRecipePage;
import com.sammy.malum.client.screen.codex.pages.text.HeadlineTextPage;
import com.sammy.malum.client.screen.codex.pages.text.SpiritRitualTextPage;
import com.sammy.malum.client.screen.codex.pages.text.TextPage;
import com.sammy.malum.client.screen.codex.screens.AbstractProgressionCodexScreen;
import com.sammy.malum.client.screen.codex.screens.VoidProgressionScreen;
import com.sammy.malum.registry.common.RitualRegistry;
import com.sammy.malum.registry.common.SpiritRiteRegistry;
import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.item.ItemStackJS;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class CodexEvent extends EventJS {
    private static final EventGroup GROUP = EventGroup.of("MalumClientEvents");
    private static final EventHandler CODEX = GROUP.client("codex", () -> CodexEvent.class);
    private final List<Entry> entries = new ArrayList<>();
    public final boolean voidBook;

    private CodexEvent(boolean voidBook) { this.voidBook = voidBook; }

    public static void register() { GROUP.register(); }

    public static void populate(AbstractProgressionCodexScreen screen) {
        if (!CODEX.hasListeners()) return;
        var event = new CodexEvent(screen instanceof VoidProgressionScreen);
        CODEX.post(event);
        for (var entry : event.entries) {
            try {
                entry.install(screen);
            } catch (RuntimeException error) {
                ConsoleJS.CLIENT.error("Cannot add Malum codex entry " + entry.key, error);
            }
        }
    }

    @Info("在当前全典中创建条目。")
    public Entry create(String name) {
        var id = ResourceLocation.parse(name);
        var entry = new Entry((voidBook ? "void." : "") + id.getNamespace() + "." + id.getPath());
        entries.add(entry);
        return entry;
    }

    public static final class Entry {
        private final String key;
        private final List<BookPage> pages = new ArrayList<>();
        private ItemStack icon = ItemStack.EMPTY;
        private int x, y;
        private boolean placed;
        private boolean hidden;

        private Entry(String key) { this.key = key; }

        public Entry position(int x, int y) {
            this.x = x;
            this.y = y;
            placed = true;
            return this;
        }

        public Entry icon(Object stack) { icon = ItemStackJS.of(stack).copy(); return this; }
        public Entry afterUmbralCrystal() { hidden = true; return this; }
        public Entry textPage(String text) { return page(new TextPage(text)); }
        public Entry headlinePage(String title, String text) { return page(new HeadlineTextPage(title, text)); }

        @Info("添加灌注配方页，传入完整配方编号。")
        public Entry infusionPage(String recipe) {
            return page(SpiritInfusionPage.fromId(ResourceLocation.parse(recipe)));
        }

        @Info("添加聚焦配方页，传入完整配方编号。")
        public Entry focusingPage(String recipe) {
            var id = ResourceLocation.parse(recipe);
            return page(new SpiritFocusingPage(r -> r.getId().equals(id)));
        }

        @Info("添加符文制作配方页，传入完整配方编号。")
        public Entry runeworkingPage(String recipe) {
            var id = ResourceLocation.parse(recipe);
            return page(new RuneworkingPage(r -> r.getId().equals(id)));
        }

        @Info("添加图腾仪式页。")
        public Entry ritePage(String id) {
            var rite = SpiritRiteRegistry.getRite(id.startsWith("malum:") ? id.substring(6) : id);
            if (rite == null) rite = SpiritRiteRegistry.getRite(id);
            if (rite == null) throw new IllegalArgumentException("Unknown totemic rite: " + id);
            return page(new SpiritRiteRecipePage(rite));
        }

        @Info("添加祭坛仪式页并指定文本。")
        public Entry ritualPage(String id, String text) {
            var ritual = RitualRegistry.get(ResourceLocation.parse(id));
            if (ritual == null) throw new IllegalArgumentException("Unknown ritual: " + id);
            return page(new SpiritRitualTextPage(ritual, text));
        }

        private Entry page(BookPage page) {
            if (page.isValid()) pages.add(page);
            else ConsoleJS.CLIENT.warn("Skipping unavailable recipe page for " + key);
            return this;
        }

        private void install(AbstractProgressionCodexScreen screen) {
            if (!placed || icon.isEmpty() || pages.isEmpty()) {
                throw new IllegalArgumentException("A position, icon and at least one valid page are required");
            }
            for (var other : screen.getEntries()) {
                if (other.identifier.equals(key)) return;
                var data = other.getWidgetData();
                if (data.xOffset() == x * 40 && data.yOffset() == y * 40) {
                    throw new IllegalArgumentException("Position already occupied by " + other.identifier);
                }
            }
            screen.addEntry(key, x, y, builder -> {
                builder.configureWidget(widget -> widget.setIcon(icon));
                if (hidden) builder.afterUmbralCrystal();
                pages.forEach(builder::addPage);
            });
        }
    }
}
