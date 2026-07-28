package com.dudal.minecraftchat.protocol;

import net.kyori.adventure.text.Component;

import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Filterable;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WritableBookContent;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** UI-facing, immutable contents of the book currently opened by the server. */
public final class BookView {
    public static final int MAX_PAGES = 100;
    public static final int MAX_PAGE_LENGTH = 1_024;
    public static final int MAX_TITLE_LENGTH = 32;

    private final boolean writable;
    private final int inventorySlot;
    private final String title;
    private final String author;
    private final List<String> pages;

    private BookView(
            boolean writable, int inventorySlot,
            String title, String author, List<String> pages) {
        this.writable = writable;
        this.inventorySlot = inventorySlot;
        this.title = title == null ? "" : title;
        this.author = author == null ? "" : author;
        this.pages = pages == null || pages.isEmpty()
                ? List.of("") : List.copyOf(pages);
    }

    static BookView fromItemStack(int inventorySlot, ItemStack stack) {
        if (stack == null) return null;
        String identifier = ItemIdentifiers26_2.identifier(stack.getId());
        var components = stack.getDataComponentsPatch();
        if (itemPath(identifier).equals("writable_book")) {
            WritableBookContent content = components == null ? null
                    : components.get(DataComponentTypes.WRITABLE_BOOK_CONTENT);
            List<String> pages = new ArrayList<>();
            if (content != null) {
                for (Filterable<String> page : content.getPages()) {
                    pages.add(page == null || page.getRaw() == null
                            ? "" : page.getRaw());
                }
            }
            return new BookView(true, inventorySlot,
                    "", "", pages);
        }
        if (itemPath(identifier).equals("written_book")) {
            WrittenBookContent content = components == null ? null
                    : components.get(DataComponentTypes.WRITTEN_BOOK_CONTENT);
            List<String> pages = new ArrayList<>();
            String title = "";
            String author = "";
            if (content != null) {
                title = raw(content.getTitle());
                author = content.getAuthor();
                for (Filterable<Component> page : content.getPages()) {
                    pages.add(page == null || page.getRaw() == null
                            ? "" : ComponentText.plain(page.getRaw()));
                }
            }
            return new BookView(false, inventorySlot,
                    title, author, pages);
        }
        return null;
    }

    private static String raw(Filterable<String> value) {
        return value == null || value.getRaw() == null ? "" : value.getRaw();
    }

    private static String itemPath(String identifier) {
        int namespace = identifier == null ? -1 : identifier.indexOf(':');
        return namespace < 0 ? Objects.requireNonNullElse(identifier, "")
                : identifier.substring(namespace + 1);
    }

    public boolean isWritable() {
        return writable;
    }

    /** Vanilla inventory index: hotbar 0..8, or off-hand 40. */
    public int getInventorySlot() {
        return inventorySlot;
    }

    public String getTitle() {
        return title;
    }

    public String getAuthor() {
        return author;
    }

    public List<String> getPages() {
        return pages;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof BookView book
                && writable == book.writable
                && inventorySlot == book.inventorySlot
                && title.equals(book.title)
                && author.equals(book.author)
                && pages.equals(book.pages);
    }

    @Override
    public int hashCode() {
        return Objects.hash(writable, inventorySlot, title, author, pages);
    }
}
