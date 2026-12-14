package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.lang.Math.max;

/**
 * An ordered menu definition, translated from the Menu type and CreateMenu in menu.lua.
 */
public final class Menu
{
    /* Keep the contents replaceable so existing submenu links survive a rebuild. */
    @Getter private String label;
    @Getter private List<Item> items;
    private Map<String, Item> menuKeys;

    /**
     * Creates a menu with the given title and ordered entries.
     */
    public Menu(String label, List<Item> items)
    {
        replace(label, items);
    }

    /**
     * Creates a menu with the given title and ordered entries.
     */
    public Menu(String label, Item... items)
    {
        replace(label, ImmutableList.copyOf(items));
    }

    /**
     * Rebuilds this menu in place, as for the documents and paragraph styles menus.
     */
    public void replace(String label, List<Item> items)
    {
        /* Validate and index the replacement before changing the current contents. */
        List<Item> replacement = List.copyOf(items);
        Map<String, Item> keys = new HashMap<>();
        Set<String> ids = new HashSet<>();
        for (Item item : replacement)
        {
            String key = item.getMenuKey();
            if (key != null)
            {
                Preconditions.checkArgument(!keys.containsKey(key), "Duplicate menu action key %s", key);

                keys.put(key, item);
            }

            /* Track identifiers separately from menu-local keys. */
            String id = item.getId();
            if (id != null)
            {
                Preconditions.checkArgument(!ids.contains(id), "Duplicate menu ID %s", id);

                ids.add(id);
            }
        }

        /* Publish the new contents once all entries have passed validation. */
        this.label = label;
        this.items = replacement;
        this.menuKeys = keys;
    }

    /**
     * Finds the entry for a menu-local key, already normalised by the caller.
     */
    public @Nullable Item lookupMenuKey(String key)
    {
        return menuKeys.get(key);
    }

    /**
     * Returns the width of the widest title or entry label in screen cells.
     */
    public int maxWidth(Screen screen)
    {
        int width = screen.getStringWidth(label);
        for (Item item : items)
            width = max(width, screen.getStringWidth(item.getLabel()));
        return width;
    }

    /**
     * A menu entry or the shared separator.
     */
    public static final class Item
    {
        /* The separator has no key, identifier or behaviour. */
        public static final Item SEPARATOR = new Item("-", null, null, null, null, null);

        @Getter private final String label;
        @Getter private final @Nullable String id;
        @Getter private final @Nullable String menuKey;
        @Getter private final @Nullable String accelerator;
        @Getter private final @Nullable VoidAction action;
        @Getter private final @Nullable Menu submenu;

        /* Store the completed entry as an immutable value. */
        private Item(String label, @Nullable String id, @Nullable String menuKey,
                @Nullable String accelerator, @Nullable VoidAction action, @Nullable Menu submenu)
        {
            this.label = label;
            this.id = id;
            this.menuKey = menuKey;
            this.accelerator = accelerator;
            this.action = action;
            this.submenu = submenu;
        }

        /**
         * Starts an entry with its required identifier and label.
         */
        public static Builder builder(String id, String label)
        {
            Preconditions.checkNotNull(id, "A menu item requires an ID");
            Preconditions.checkNotNull(label, "A menu item requires a label");

            /* Seed the builder with the supplied identifier and label. */
            return new Builder().setId(id).setLabel(label);
        }

        /* Build regular entries while allowing the separator to use the constructor directly. */
        @lombok.Builder(builderClassName = "Builder", builderMethodName = "", setterPrefix = "set")
        private static Item create(String id, String label, @Nullable String key,
                @Nullable String accelerator, @Nullable VoidAction action, @Nullable Menu submenu)
        {
            Preconditions.checkNotNull(label, "A menu item requires a label");
            Preconditions.checkNotNull(id, "A menu item requires an ID");

            /* Store the validated fields in the completed entry. */
            return new Item(label, id, key, accelerator, action, submenu);
        }

        /**
         * Identifies the shared separator entry.
         */
        public boolean isSeparator()
        {
            return this == SEPARATOR;
        }

        public static final class Builder
        {
            /**
             * Sets the action invoked when the item is selected.
             */
            public Builder setAction(VoidAction action)
            {
                Preconditions.checkState(submenu == null, "A menu item cannot have both an action and a submenu");

                this.action = action;
                return this;
            }

            /**
             * Sets the submenu opened when the item is selected.
             */
            public Builder setSubmenu(Menu submenu)
            {
                Preconditions.checkState(action == null, "A menu item cannot have both an action and a submenu");

                this.submenu = submenu;
                return this;
            }
        }
    }
}
