package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.Navigation.AboutWordGrinderAction;
import com.cowlark.wordgrinder.app.FileIO.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.FileIO.SaveCurrentDocumentAction;
import com.cowlark.wordgrinder.app.FileIO.SaveCurrentDocumentAsAction;
import com.cowlark.wordgrinder.app.WordProcessor.TerminateProgramAction;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.Menu;
import com.cowlark.wordgrinder.ui.Menu.Item;
import org.jspecify.annotations.Nullable;

public class MenuDefinitions
{
    /* Build the menus on first use, once the editor and its actions can be injected. */
    private @Nullable Menu topLevel;

    public Menu getTopLevel()
    {
        if (topLevel == null)
        {
            Menu submenu = new Menu("submenu",
                    Item.builder("S1", "1", "submenu item 1").build());
            topLevel = new Menu("Toplevel menu",
                    Item.builder("M1", "1", "menu item 1").build(),
                    Item.SEPARATOR,
                    Item.builder("M2", "2", "menu item 2").build(),
                    Item.builder("M3", "3", "Open submenu >").setSubmenu(submenu).build(),
                    Item.builder("ABOUT", "A", "About WordGrinder")
                            .setAction(Action.of(AboutWordGrinderAction.class)).build(),
                    Item.builder("FO", "L", "Load Document Set")
                            .setAction(Action.of(LoadDocumentSetAction.class)).build(),
                    Item.builder("FS", "S", "Save Document Set")
                            .setAction(Action.of(SaveCurrentDocumentAction.class)).build(),
                    Item.builder("FA", "V", "Save Document Set As...")
                            .setAction(Action.of(SaveCurrentDocumentAsAction.class)).build(),
                    Item.builder("Q", "X", "Quit")
                            .setAction(Action.of(TerminateProgramAction.class)).build());
        }
        return topLevel;
    }
}
