package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.FindActions.FindAction;
import com.cowlark.wordgrinder.app.FindActions.FindNextAction;
import com.cowlark.wordgrinder.app.FindActions.ReplaceThenFindAction;
import com.cowlark.wordgrinder.app.ApplicationActions.AboutWordGrinderAction;
import com.cowlark.wordgrinder.app.DocumentSetActions.AddBlankDocumentAction;
import com.cowlark.wordgrinder.app.DocumentSetActions.ChangeDocumentAction;
import com.cowlark.wordgrinder.app.DocumentSetActions.ManageDocumentsAction;
import com.cowlark.wordgrinder.app.ApplicationActions.MoveWhileSelectedAction;
import com.cowlark.wordgrinder.app.ApplicationActions.SelectWordAction;
import com.cowlark.wordgrinder.app.ApplicationActions.SetMarkAction;
import com.cowlark.wordgrinder.app.ApplicationActions.SetViewModeAction;
import com.cowlark.wordgrinder.app.ApplicationActions.ToggleMarkAction;
import com.cowlark.wordgrinder.app.ApplicationActions.ToggleStatusBarAction;
import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.ClipboardActions.CutAction;
import com.cowlark.wordgrinder.app.ClipboardActions.PasteAction;
import com.cowlark.wordgrinder.app.FileIO.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.FileIO.SaveCurrentDocumentAction;
import com.cowlark.wordgrinder.app.FileIO.SaveCurrentDocumentAsAction;
import com.cowlark.wordgrinder.app.ImportExportActions.ExportFileAction;
import com.cowlark.wordgrinder.app.ImportExportActions.Format;
import com.cowlark.wordgrinder.app.ImportExportActions.ImportFileAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfDocumentAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfDocumentAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextCharWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextPageAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextParagraphWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextWordWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousPageAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousParagraphWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousWordWAction;
import com.cowlark.wordgrinder.app.TemplateActions.CreateDocumentSetFromTemplateAction;
import com.cowlark.wordgrinder.app.TemplateActions.LoadDefaultTemplateAction;
import com.cowlark.wordgrinder.app.TemplateActions.SaveCurrentDocumentAsTemplateAction;
import com.cowlark.wordgrinder.app.TypingActions.ChangeParagraphStyleAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteSelectionOrNextCharAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteSelectionOrPreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteWordAction;
import com.cowlark.wordgrinder.app.TypingActions.SetStyleAction;
import com.cowlark.wordgrinder.app.TypingActions.TypeWhileSelectedAction;
import com.cowlark.wordgrinder.app.WordProcessor.TerminateProgramAction;
import com.cowlark.wordgrinder.app.autosave.AutosaveAddon.ConfigureAutosaveAction;
import com.cowlark.wordgrinder.app.contents.GotoAddon.GotoAction;
import com.cowlark.wordgrinder.app.debug.DebugAddon.ConfigureDebugAction;
import com.cowlark.wordgrinder.app.directories.ConfigureDirectoriesAction;
import com.cowlark.wordgrinder.app.htmlexport.ConfigureHTMLExportAction;
import com.cowlark.wordgrinder.app.recents.RecentsAddon;
import com.cowlark.wordgrinder.app.scrapbook.ScrapbookAddon.ConfigureScrapbookAction;
import com.cowlark.wordgrinder.app.scrapbook.ScrapbookAddon.CopyToScrapbookAction;
import com.cowlark.wordgrinder.app.scrapbook.ScrapbookAddon.CutToScrapbookAction;
import com.cowlark.wordgrinder.app.scrapbook.ScrapbookAddon.PasteToScrapbookAction;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesAddon.UnsmartquotifyAction;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesAddon.SmartquotifyAction;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesAddon.ConfigureSmartQuotesAction;
import com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon.AddToUserDictionaryAction;
import com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon.ConfigureSpellcheckerAction;
import com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon.ConfigureSystemDictionaryAction;
import com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon.FindNextMisspeltWordAction;
import com.cowlark.wordgrinder.app.statusbar_pagecount.StatusbarPageCountAddon.ConfigurePageCountAction;
import com.cowlark.wordgrinder.app.lookandfeel.LookAndFeelAddon.ConfigureLookAndFeelAction;
import com.cowlark.wordgrinder.app.undo.UndoAddon.CheckpointAction;
import com.cowlark.wordgrinder.app.undo.UndoAddon.RedoAction;
import com.cowlark.wordgrinder.app.undo.UndoAddon.UndoAction;
import com.cowlark.wordgrinder.document.Document.ViewMode;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Menu.Item;
import com.cowlark.wordgrinder.ui.Menu;
import com.cowlark.wordgrinder.ui.VoidAction;
import java.util.ArrayList;
import org.jspecify.annotations.Nullable;

/**
 * Defines the menu tree and its command bindings from menu.lua.
 */
public class MenuDefinitions
{
    /* Keep these submenu objects while their entries are rebuilt. */
    private final Menu recentDocumentsMenu = new Menu("Recent documents");
    private final Menu documentsMenu = new Menu("Documents");
    private final Menu paragraphStylesMenu = new Menu("Paragraph Styles");

    /* Build the menus on first use, once the editor and its actions can be injected. */
    private @Nullable Menu topLevel;

    public Menu getTopLevel(WordProcessor wordProcessor)
    {
        refreshDynamicMenus(wordProcessor);
        if (topLevel == null)
            topLevel = mainMenu();
        return topLevel;
    }

    /* Rebuild menu entries that depend on the current editor state. */
    private void refreshDynamicMenus(WordProcessor wordProcessor)
    {
        var documents = new ArrayList<Item>();
        for (var document : wordProcessor.getDocumentSet().documents)
        {
            int index = documents.size() + 1;
            String name = document.name;
            String label = name == null ? "Document " + index : name;
            documents.add(Item
                    .builder("D" + index, label)
                    .setKey(numberedKey(index))
                    .setAction(() -> Action
                            .of(ChangeDocumentAction.class)
                            .execute(name))
                    .build());
        }
        documentsMenu.replace("Documents", documents);

        RecentsAddon.refreshMenu(recentDocumentsMenu, wordProcessor.recentDocuments());

        /* Use the Lua registry order and its numbered and lettered keys. */
        var styles = new ArrayList<Item>();
        for (var style : wordProcessor
                .getDocumentStyles()
                .values())
        {
            int index = styles.size() + 1;
            styles.add(Item
                    .builder("SP" + index, style.name() + ": " + style.desc())
                    .setKey(numberedKey(index))
                    .setAction(() -> {
                        Action
                                .of(CheckpointAction.class)
                                .execute();
                        Action
                                .of(ChangeParagraphStyleAction.class)
                                .execute(style.name());
                    })
                    .build());
        }
        paragraphStylesMenu.replace("Paragraph Styles", styles);
    }

    /* Use 0 to 9, then A to Z, for entries selectable by a menu key. */
    private static @Nullable String numberedKey(int index)
    {
        String keys = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        return index <= keys.length() ? keys.substring(index - 1, index) : null;
    }

    /* Import new document menu from menu.lua. */
    private static Menu importMenu()
    {
        return new Menu("Import new document",
                Item
                        .builder("FIodt", "Import ODT file...")
                        .setKey("O")
                        .setAction(() -> Action
                                .of(ImportFileAction.class)
                                .execute(Format.ODT))
                        .build(),
                Item
                        .builder("FIhtml", "Import HTML file...")
                        .setKey("H")
                        .setAction(() -> Action
                                .of(ImportFileAction.class)
                                .execute(Format.HTML))
                        .build(),
                Item
                        .builder("FImd", "Import Markdown file...")
                        .setKey("M")
                        .setAction(() -> Action
                                .of(ImportFileAction.class)
                                .execute(Format.MARKDOWN))
                        .build(),
                Item
                        .builder("FItxt", "Import text file...")
                        .setKey("T")
                        .setAction(() -> Action
                                .of(ImportFileAction.class)
                                .execute(Format.TEXT))
                        .build());
    }

    /* Export current document menu from menu.lua. */
    private static Menu exportMenu()
    {
        /* RTF export was disabled in the Lua menu. */
        return new Menu("Export current document",
                Item
                        .builder("FEodt", "Export to ODT...")
                        .setKey("O")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.ODT))
                        .build(),
                Item
                        .builder("FEhtml", "Export to HTML...")
                        .setKey("H")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.HTML))
                        .build(),
                Item
                        .builder("FEmd", "Export to Markdown...")
                        .setKey("M")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.MARKDOWN))
                        .build(),
                Item
                        .builder("FEtxt", "Export to plain text...")
                        .setKey("T")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.TEXT))
                        .build(),
                Item
                        .builder("FEtex", "Export to LaTeX...")
                        .setKey("L")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.LATEX))
                        .build(),
                Item
                        .builder("FEtr", "Export to Troff...")
                        .setKey("F")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.TROFF))
                        .build(),
                Item
                        .builder("FEorg", "Export to Emacs Org...")
                        .setKey("E")
                        .setAction(() -> Action
                                .of(ExportFileAction.class)
                                .execute(Format.ORG))
                        .build());
    }

    /* Document settings menu from menu.lua. */
    private static Menu documentSettingsMenu()
    {
        return new Menu("Document settings",
                Item
                        .builder("FSautosave", "Autosave...")
                        .setKey("A")
                        .setAction(Action.of(ConfigureAutosaveAction.class))
                        .build(),
                Item
                        .builder("FSscrapbook", "Scrapbook...")
                        .setKey("S")
                        .setAction(Action.of(ConfigureScrapbookAction.class))
                        .build(),
                Item
                        .builder("FSHTMLExport", "HTML export...")
                        .setKey("H")
                        .setAction(Action.of(ConfigureHTMLExportAction.class))
                        .build(),
                Item
                        .builder("FSPageCount", "Page count...")
                        .setKey("P")
                        .setAction(Action.of(ConfigurePageCountAction.class))
                        .build(),
                Item
                        .builder("FSSmartquotes", "Smart quotes...")
                        .setKey("Q")
                        .setAction(Action.of(ConfigureSmartQuotesAction.class))
                        .build(),
                Item
                        .builder("FSSpellchecker", "Spellchecker...")
                        .setKey("K")
                        .setAction(Action.of(ConfigureSpellcheckerAction.class))
                        .build());
    }

    /* Global settings menu from menu.lua. */
    private static Menu globalSettingsMenu()
    {
        return new Menu("Global settings",
                Item
                        .builder("FSgui", "Configure GUI...")
                        .setKey("G")
                        .setAction(unimplemented("ConfigureGui"))
                        .build(),
                Item
                        .builder("FSlookandfeel", "Change look and feel...")
                        .setKey("L")
                        .setAction(Action.of(ConfigureLookAndFeelAction.class))
                        .build(),
                Item
                        .builder("FSDictionary", "Load new system dictionary...")
                        .setKey("D")
                        .setAction(Action.of(ConfigureSystemDictionaryAction.class))
                        .build(),
                Item
                        .builder("FSdirectories", "Change directories...")
                        .setKey("R")
                        .setAction(Action.of(ConfigureDirectoriesAction.class))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("FSDebug", "Debugging options...")
                        .setKey("X")
                        .setAction(Action.of(ConfigureDebugAction.class))
                        .build());
    }

    /* File menu from menu.lua. */
    private Menu fileMenu()
    {
        return new Menu("File",
                Item
                        .builder("FN", "New document set")
                        .setKey("N")
                        .setAction(Action.of(LoadDefaultTemplateAction.class))
                        .build(),
                Item
                        .builder("FO", "Load document set...")
                        .setKey("O")
                        .setAccelerator("^O")
                        .setAction(Action.of(LoadDocumentSetAction.class))
                        .build(),
                Item
                        .builder("FS", "Save document set")
                        .setKey("S")
                        .setAccelerator("^S")
                        .setAction(Action.of(SaveCurrentDocumentAction.class))
                        .build(),
                Item
                        .builder("FA", "Save document set as...")
                        .setKey("A")
                        .setAction(Action.of(SaveCurrentDocumentAsAction.class))
                        .build(),
                Item
                        .builder("FR", "Load recent document >")
                        .setKey("R")
                        .setSubmenu(recentDocumentsMenu)
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("FCtemplate", "Create from template...")
                        .setKey("C")
                        .setAction(Action.of(CreateDocumentSetFromTemplateAction.class))
                        .build(),
                Item
                        .builder("FMtemplate", "Save as template...")
                        .setKey("M")
                        .setAction(Action.of(SaveCurrentDocumentAsTemplateAction.class))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("FB", "Add new blank document")
                        .setKey("B")
                        .setAction(Action.of(AddBlankDocumentAction.class))
                        .build(),
                Item
                        .builder("FI", "Import new document >")
                        .setKey("I")
                        .setSubmenu(importMenu())
                        .build(),
                Item
                        .builder("FE", "Export current document >")
                        .setKey("E")
                        .setSubmenu(exportMenu())
                        .build(),
                Item
                        .builder("Fdocman", "Manage documents...")
                        .setKey("D")
                        .setAction(Action.of(ManageDocumentsAction.class))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("Fsettings", "Document settings >")
                        .setKey("T")
                        .setSubmenu(documentSettingsMenu())
                        .build(),
                Item
                        .builder("Fglobals", "Global settings >")
                        .setKey("G")
                        .setSubmenu(globalSettingsMenu())
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("Fabout", "About WordGrinder...")
                        .setKey("Z")
                        .setAction(Action.of(AboutWordGrinderAction.class))
                        .build(),
                Item
                        .builder("FQ", "Exit")
                        .setKey("X")
                        .setAccelerator("^Q")
                        .setAction(Action.of(TerminateProgramAction.class))
                        .build());
    }

    /* Scrapbook menu from menu.lua. */
    private static Menu scrapbookMenu()
    {
        return new Menu("Scrapbook",
                Item
                        .builder("EScut", "Cut to scrapbook")
                        .setKey("T")
                        .setAction(Action.of(CutToScrapbookAction.class))
                        .build(),
                Item
                        .builder("EScopy", "Copy to scrapbook")
                        .setKey("C")
                        .setAction(Action.of(CopyToScrapbookAction.class))
                        .build(),
                Item
                        .builder("ESpaste", "Paste to scrapbook")
                        .setKey("P")
                        .setAction(Action.of(PasteToScrapbookAction.class))
                        .build());
    }

    /* Spellchecker menu from menu.lua. */
    private static Menu spellcheckMenu()
    {
        return new Menu("Spellchecker",
                Item
                        .builder("ECfind", "Find next misspelt word")
                        .setKey("F")
                        .setAccelerator("^L")
                        .setAction(Action.of(FindNextMisspeltWordAction.class))
                        .build(),
                Item
                        .builder("ECadd", "Add current word to dictionary")
                        .setKey("A")
                        .setAccelerator("^M")
                        .setAction(Action.of(AddToUserDictionaryAction.class))
                        .build());
    }

    /* Edit menu from menu.lua. */
    private static Menu editMenu()
    {
        return new Menu("Edit",
                Item
                        .builder("ET", "Cut")
                        .setKey("T")
                        .setAccelerator("^X")
                        .setAction(Action.of(CheckpointAction.class, CutAction.class))
                        .build(),
                Item
                        .builder("EC", "Copy")
                        .setKey("C")
                        .setAccelerator("^C")
                        .setAction(Action.of(CopyAction.class))
                        .build(),
                Item
                        .builder("EP", "Paste")
                        .setKey("P")
                        .setAccelerator("^V")
                        .setAction(Action.of(CheckpointAction.class, PasteAction.class))
                        .build(),
                Item
                        .builder("ED", "Delete")
                        .setKey("D")
                        .setAction(Action.of(CheckpointAction.class, DeleteAction.class))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("Eundo", "Undo")
                        .setKey("U")
                        .setAccelerator("^Z")
                        .setAction(Action.of(UndoAction.class))
                        .build(),
                Item
                        .builder("Eredo", "Redo")
                        .setKey("E")
                        .setAccelerator("^Y")
                        .setAction(Action.of(RedoAction.class))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("EF", "Find and replace...")
                        .setKey("F")
                        .setAccelerator("^F")
                        .setAction(Action.of(FindAction.class))
                        .build(),
                Item
                        .builder("EN", "Find next")
                        .setKey("N")
                        .setAccelerator("^K")
                        .setAction(Action.of(FindNextAction.class))
                        .build(),
                Item
                        .builder("ER", "Replace then find")
                        .setKey("R")
                        .setAccelerator("^R")
                        .setAction(Action.of(CheckpointAction.class, ReplaceThenFindAction.class))
                        .build(),
                Item
                        .builder("Esq", "Smartquotify selection")
                        .setKey("Q")
                        .setAction(Action.of(SmartquotifyAction.class))
                        .build(),
                Item
                        .builder("Eusq", "Unsmartquotify selection")
                        .setKey("W")
                        .setAction(Action.of(UnsmartquotifyAction.class))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("EG", "Go to...")
                        .setKey("G")
                        .setAccelerator("^G")
                        .setAction(Action.of(GotoAction.class))
                        .build(),
                Item
                        .builder("Escrapbook", "Scrapbook >")
                        .setKey("S")
                        .setSubmenu(scrapbookMenu())
                        .build(),
                Item
                        .builder("Espell", "Spellchecker >")
                        .setKey("K")
                        .setSubmenu(spellcheckMenu())
                        .build());
    }

    /* Margin menu from menu.lua. */
    private static Menu marginMenu()
    {
        return new Menu("Margin",
                Item
                        .builder("SM1", "Hide margin")
                        .setKey("H")
                        .setAction(() -> Action
                                .of(SetViewModeAction.class)
                                .execute(ViewMode.HIDDEN))
                        .build(),
                Item
                        .builder("SM2", "Show paragraph styles")
                        .setKey("S")
                        .setAction(() -> Action
                                .of(SetViewModeAction.class)
                                .execute(ViewMode.PARAGRAPH_STYLES))
                        .build(),
                Item
                        .builder("SM3", "Show paragraph numbers")
                        .setKey("N")
                        .setAction(() -> Action
                                .of(SetViewModeAction.class)
                                .execute(ViewMode.PARAGRAPH_NUMBERS))
                        .build(),
                Item
                        .builder("SM4", "Show paragraph word counts")
                        .setKey("W")
                        .setAction(() -> Action
                                .of(SetViewModeAction.class)
                                .execute(ViewMode.WORD_COUNTS))
                        .build());
    }

    /* Style menu from menu.lua. */
    private Menu styleMenu()
    {
        return new Menu("Style",
                Item
                        .builder("SI", "Set italic")
                        .setKey("I")
                        .setAccelerator("^I")
                        .setAction(characterStyle("i"))
                        .build(),
                Item
                        .builder("SU", "Set underline")
                        .setKey("U")
                        .setAccelerator("^U")
                        .setAction(characterStyle("u"))
                        .build(),
                Item
                        .builder("SB", "Set bold")
                        .setKey("B")
                        .setAccelerator("^B")
                        .setAction(characterStyle("b"))
                        .build(),
                Item
                        .builder("SO", "Set normal")
                        .setKey("N")
                        .setAccelerator("^N")
                        .setAction(characterStyle("o"))
                        .build(),
                Item.SEPARATOR,
                Item
                        .builder("SP", "Change paragraph style >")
                        .setKey("P")
                        .setAccelerator("^P")
                        .setSubmenu(paragraphStylesMenu)
                        .build(),
                Item
                        .builder("SM", "Set margin mode >")
                        .setKey("M")
                        .setSubmenu(marginMenu())
                        .build(),
                Item
                        .builder("SS", "Toggle status bar")
                        .setKey("S")
                        .setAction(Action.of(ToggleStatusBarAction.class))
                        .build());
    }

    /* Navigation menu from menu.lua. */
    private static Menu navigationMenu()
    {
        return new Menu("Navigation",
                Item
                        .builder("ZU", "Cursor up")
                        .setAccelerator("UP")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoPreviousLineAction.class))
                        .build(),
                Item
                        .builder("ZR", "Cursor right")
                        .setAccelerator("RIGHT")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoNextCharWAction.class))
                        .build(),
                Item
                        .builder("ZD", "Cursor down")
                        .setAccelerator("DOWN")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoNextLineAction.class))
                        .build(),
                Item
                        .builder("ZL", "Cursor left")
                        .setAccelerator("LEFT")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoPreviousCharWAction.class))
                        .build(),
                Item
                        .builder("ZMU", "Scroll up")
                        .setAccelerator("SCROLLUP")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoPreviousLineAction.class))
                        .build(),
                Item
                        .builder("ZMD", "Scroll down")
                        .setAccelerator("SCROLLDOWN")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoNextLineAction.class))
                        .build(),
                Item
                        .builder("ZSU", "Selection up")
                        .setAccelerator("SUP")
                        .setAction(Action.of(SetMarkAction.class, GotoPreviousLineAction.class))
                        .build(),
                Item
                        .builder("ZSR", "Selection right")
                        .setAccelerator("SRIGHT")
                        .setAction(Action.of(SetMarkAction.class, GotoNextCharWAction.class))
                        .build(),
                Item
                        .builder("ZSD", "Selection down")
                        .setAccelerator("SDOWN")
                        .setAction(Action.of(SetMarkAction.class, GotoNextLineAction.class))
                        .build(),
                Item
                        .builder("ZSL", "Selection left")
                        .setAccelerator("SLEFT")
                        .setAction(Action.of(SetMarkAction.class, GotoPreviousCharWAction.class))
                        .build(),
                Item
                        .builder("ZSW", "Select word")
                        .setAccelerator("^W")
                        .setAction(Action.of(SelectWordAction.class))
                        .build(),
                Item
                        .builder("ZWL", "Goto previous word")
                        .setAccelerator("^LEFT")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoPreviousWordWAction.class))
                        .build(),
                Item
                        .builder("ZWR", "Goto next word")
                        .setAccelerator("^RIGHT")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoNextWordWAction.class))
                        .build(),
                Item
                        .builder("ZNP", "Goto next paragraph")
                        .setAccelerator("^DOWN")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoNextParagraphWAction.class))
                        .build(),
                Item
                        .builder("ZPP", "Goto previous paragraph")
                        .setAccelerator("^UP")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoPreviousParagraphWAction.class))
                        .build(),
                Item
                        .builder("ZSWL", "Select to previous word")
                        .setAccelerator("S^LEFT")
                        .setAction(Action.of(SetMarkAction.class, GotoPreviousWordWAction.class))
                        .build(),
                Item
                        .builder("ZSWR", "Select to next word")
                        .setAccelerator("S^RIGHT")
                        .setAction(Action.of(SetMarkAction.class, GotoNextWordWAction.class))
                        .build(),
                Item
                        .builder("ZSNP", "Select to next paragraph")
                        .setAccelerator("S^DOWN")
                        .setAction(Action.of(SetMarkAction.class, GotoNextParagraphWAction.class))
                        .build(),
                Item
                        .builder("ZSPP", "Select to previous paragraph")
                        .setAccelerator("S^UP")
                        .setAction(Action.of(SetMarkAction.class, GotoPreviousParagraphWAction.class))
                        .build(),
                Item
                        .builder("ZH", "Goto beginning of line")
                        .setAccelerator("HOME")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoBeginningOfLineAction.class))
                        .build(),
                Item
                        .builder("ZE", "Goto end of line")
                        .setAccelerator("END")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoEndOfLineAction.class))
                        .build(),
                Item
                        .builder("ZSH", "Select to beginning of line")
                        .setAccelerator("SHOME")
                        .setAction(Action.of(SetMarkAction.class, GotoBeginningOfLineAction.class))
                        .build(),
                Item
                        .builder("ZSE", "Select to end of line")
                        .setAccelerator("SEND")
                        .setAction(Action.of(SetMarkAction.class, GotoEndOfLineAction.class))
                        .build(),
                Item
                        .builder("ZBD", "Goto beginning of document")
                        .setAccelerator("^HOME")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoBeginningOfDocumentAction.class))
                        .build(),
                Item
                        .builder("ZED", "Goto end of document")
                        .setAccelerator("^END")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoEndOfDocumentAction.class))
                        .build(),
                Item
                        .builder("ZSBD", "Select to beginning of document")
                        .setAccelerator("S^HOME")
                        .setAction(Action.of(SetMarkAction.class, GotoBeginningOfDocumentAction.class))
                        .build(),
                Item
                        .builder("ZSED", "Select to end of document")
                        .setAccelerator("S^END")
                        .setAction(Action.of(SetMarkAction.class, GotoEndOfDocumentAction.class))
                        .build(),
                Item
                        .builder("ZPGUP", "Page up")
                        .setAccelerator("PGUP")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoPreviousPageAction.class))
                        .build(),
                Item
                        .builder("ZPGDN", "Page down")
                        .setAccelerator("PGDN")
                        .setAction(Action.of(MoveWhileSelectedAction.class, GotoNextPageAction.class))
                        .build(),
                Item
                        .builder("ZSPGUP", "Selection page up")
                        .setAccelerator("SPGUP")
                        .setAction(Action.of(SetMarkAction.class, GotoPreviousPageAction.class))
                        .build(),
                Item
                        .builder("ZSPGDN", "Selection page down")
                        .setAccelerator("SPGDN")
                        .setAction(Action.of(SetMarkAction.class, GotoNextPageAction.class))
                        .build(),
                Item
                        .builder("ZDPC", "Delete previous character")
                        .setAccelerator("BACKSPACE")
                        .setAction(Action.of(CheckpointAction.class, DeleteSelectionOrPreviousCharAction.class))
                        .build(),
                Item
                        .builder("ZDNC", "Delete next character")
                        .setAccelerator("DELETE")
                        .setAction(Action.of(CheckpointAction.class, DeleteSelectionOrNextCharAction.class))
                        .build(),
                Item
                        .builder("ZDW", "Delete word")
                        .setAccelerator("^E")
                        .setAction(Action.of(CheckpointAction.class,
                                TypeWhileSelectedAction.class,
                                DeleteWordAction.class))
                        .build(),
                Item
                        .builder("ZM", "Toggle mark")
                        .setAccelerator("^@")
                        .setAction(Action.of(ToggleMarkAction.class))
                        .build());
    }

    /* Main Menu from menu.lua. */
    private Menu mainMenu()
    {
        return new Menu("Main Menu",
                Item
                        .builder("F", "File >")
                        .setKey("F")
                        .setSubmenu(fileMenu())
                        .build(),
                Item
                        .builder("E", "Edit >")
                        .setKey("E")
                        .setSubmenu(editMenu())
                        .build(),
                Item
                        .builder("S", "Style >")
                        .setKey("S")
                        .setSubmenu(styleMenu())
                        .build(),
                Item
                        .builder("D", "Documents >")
                        .setKey("D")
                        .setSubmenu(documentsMenu)
                        .build(),
                Item
                        .builder("Z", "Navigation >")
                        .setKey("Z")
                        .setSubmenu(navigationMenu())
                        .build());
    }

    /* Retain the Lua command name until its implementation is available. */
    private static VoidAction unimplemented(String command)
    {
        return () -> {
            throw new FailedActionException(command + " is not implemented yet.");
        };
    }

    /* Checkpoint before passing the selected character style to SetStyle. */
    private static VoidAction characterStyle(String style)
    {
        return () -> {
            Action
                    .of(CheckpointAction.class)
                    .execute();
            Action
                    .of(SetStyleAction.class)
                    .execute(style);
        };
    }
}
