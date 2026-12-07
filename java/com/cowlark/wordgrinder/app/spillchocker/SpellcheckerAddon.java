/* © 2015 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.spillchocker;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesAddon;
import com.cowlark.wordgrinder.app.undo.UndoAddon;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.DocumentModifiedEvent;
import com.cowlark.wordgrinder.eventbus.DrawWordEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.DictionarySource;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.settings.SmartQuotesDocumentSetSettings;
import com.cowlark.wordgrinder.settings.SpillchockerDocumentSetSettings;
import com.cowlark.wordgrinder.settings.SpillchockerGlobalSettings;
import com.cowlark.wordgrinder.ui.BrowserWidget;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;
import com.google.common.base.Ascii;
import com.google.common.collect.ImmutableList;
import org.jspecify.annotations.Nullable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import static com.cowlark.wordgrinder.settings.DictionarySource.AMERICAN_CANADIAN;
import static com.cowlark.wordgrinder.settings.DictionarySource.BRITISH;
import static com.cowlark.wordgrinder.settings.DictionarySource.EXTERNAL;
import static com.cowlark.wordgrinder.ui.BrowserWidget.itemOf;

/**
 * Checks document words against the system and per-document-set dictionaries.
 */
public final class SpellcheckerAddon
{
    private static final String USER_DICTIONARY_NAME = "User dictionary";
    private static final Pattern IGNORED_PUNCTUATION = Pattern.compile("[`~#&^$\"<>]+");
    private static final Pattern OPENING_PUNCTUATION = Pattern.compile("^[.'(\\[{]+");
    private static final Pattern CLOSING_PUNCTUATION = Pattern.compile("[',.!?:;)\\]}]+$");
    private static final Pattern ASCII_LETTER = Pattern.compile("[a-zA-Z]");

    /* Cache the dictionaries separately so editing the user list never reloads the system list. */
    private final Provider<WordProcessor> editor;
    private final GlobalSettings globalSettings;
    private final SmartQuotesAddon smartQuotes;
    private @Nullable String loadedFilename;
    private @Nullable DictionarySource loadedSource;
    private @Nullable Set<String> systemWords;
    private @Nullable Document userDocument;
    private @Nullable Set<String> userWords;
    private @Nullable QuoteSettings userQuotes;

    @Inject
    public SpellcheckerAddon(Provider<WordProcessor> editor, GlobalSettings globalSettings, EventBus eventBus,
            SmartQuotesAddon smartQuotes)
    {
        this.editor = editor;
        this.globalSettings = globalSettings;
        this.smartQuotes = smartQuotes;

        /* Only document words fire DrawWord. Widgets render without spelling checks. */
        eventBus.addEventListener(DrawWordEvent.class, event -> {
            if (isMisspelt(event.word, event.firstWord))
                event.currentStyle |= Word.DIM;
        });
        eventBus.addEventListener(DocumentLoadedEvent.class, event -> {
            userDocument = null;
            userWords = null;
        });
        eventBus.addEventListener(DocumentModifiedEvent.class, event -> {
            if (editor.get().getCurrentDocument() == userDocument)
                userWords = null;
        });
    }

    /* Strip formatting and punctuation, and convert configured quotes back to straight quotes. */
    private String simpleText(String word, SmartQuotesDocumentSetSettings quotes)
    {
        String text = smartQuotes.unsmartquotify(Word.getWordText(word), quotes);
        text = IGNORED_PUNCTUATION
                .matcher(text)
                .replaceAll("");
        text = OPENING_PUNCTUATION
                .matcher(text)
                .replaceFirst("");
        return CLOSING_PUNCTUATION
                .matcher(text)
                .replaceFirst("");
    }

    /* Open a dictionary from the filesystem or the bundled Windows resources. */
    private static InputStream openSystemDictionary(String path, DictionarySource source) throws IOException
    {
        if (source == EXTERNAL)
            return Files.newInputStream(Path.of(path));

        InputStream resource = SpellcheckerAddon.class.getResourceAsStream(path);
        if (resource == null)
            throw new IOException("The bundled dictionary is missing.");
        return resource;
    }

    /* Decode gzip dictionaries while keeping plain external word lists readable. */
    private static Set<String> readSystemDictionary(@Nullable String filename, DictionarySource source)
            throws IOException
    {
        String path = filename == null ? source.path() : filename;
        boolean compressed = Ascii
                .toLowerCase(path)
                .endsWith(".gz");
        HashSet<String> words = new HashSet<String>();
        try (InputStream raw = openSystemDictionary(path,
                source); BufferedReader reader = new BufferedReader(new InputStreamReader(
                compressed ? new GZIPInputStream(raw) : raw,
                StandardCharsets.UTF_8.newDecoder())))
        {
            String word;
            while ((word = reader.readLine()) != null)
                words.add(word);
        }
        return words;
    }

    /* Honour explicit paths and use the platform default for unset preferences. */
    private static DictionarySource configuredSource(SpillchockerGlobalSettings settings)
    {
        if (settings.filename != null || !BuildInfo.WINDOWS)
            return EXTERNAL;
        return settings.source == null ? BRITISH : settings.source;
    }

    /* Load lazily and report an unreadable dictionary once per configured path. */
    private Set<String> systemDictionary()
    {
        SpillchockerGlobalSettings settings = globalSettings.systemdictionary;
        String filename = settings.filename;
        DictionarySource source = configuredSource(settings);
        if (systemWords == null || !Objects.equals(loadedFilename, filename) || loadedSource != source)
        {
            loadedFilename = filename;
            loadedSource = source;
            try
            {
                systemWords = readSystemDictionary(filename, source);
            }
            catch (IOException | IllegalArgumentException e)
            {
                systemWords = Set.of();
                editor.get().nonmodalMessage("Failed to load system dictionary: " + e.getMessage());
            }
        }
        return systemWords;
    }

    /* Use V paragraphs from the user dictionary, which is created on first use. */
    private Document userDictionaryDocument(DocumentSet ds)
    {
        Document document = ds
                .findDocument(USER_DICTIONARY_NAME)
                .orElse(null);
        if (document == null)
        {
            document = new Document();
            document.name = USER_DICTIONARY_NAME;
            document.paragraphs.set(0,
                    Paragraph
                            .builder()
                            .setDocumentStyle("P")
                            .setWords(("This is your user dictionary --- place words, one at a time, in V paragraphs " + "and they will be considered valid in your document.").split(
                                    " "))
                            .build());
            ds.documents.add(document);
            ds.documentIndex.put(document.name, document);
            document.renumber(editor.get().getDocumentStyles());
            ds.touch();
            editor.get().nonmodalMessage("Creating dictionary in document '" + USER_DICTIONARY_NAME + "'.");
        }
        return document;
    }

    private Set<String> userDictionary(DocumentSet ds)
    {
        Document document = userDictionaryDocument(ds);
        SmartQuotesDocumentSetSettings quotes = ds.addOns.smartquotes;
        if (userWords == null || document != userDocument || userQuotes == null || !userQuotes.matches(quotes))
        {
            HashSet<String> words = new HashSet<String>();
            for (Paragraph paragraph : document.paragraphs)
            {
                if (paragraph
                        .style()
                        .equals("V") && !paragraph
                        .words()
                        .isEmpty())
                    words.add(simpleText(paragraph
                            .words()
                            .getFirst(), quotes));
            }
            userDocument = document;
            userQuotes = new QuoteSettings(quotes.leftsingle,
                    quotes.rightsingle,
                    quotes.leftdouble,
                    quotes.rightdouble);
            userWords = words;
        }
        return userWords;
    }

    /* Compare exact capitalisation, allowing an initial capital at a sentence boundary. */
    private boolean isMisspelt(String word, boolean firstWord)
    {
        DocumentSet ds = editor.get().getDocumentSet();
        SpillchockerDocumentSetSettings settings = ds.addOns.spellchecker;
        if (!settings.enabled)
            return false;

        String text = simpleText(word, ds.addOns.smartquotes);
        if (!ASCII_LETTER
                .matcher(text)
                .find())
            return false;

        Set<String> system = settings.usesystemdictionary ? systemDictionary() : Set.<String>of();
        Set<String> user = settings.useuserdictionary ? userDictionary(ds) : Set.<String>of();
        if (system.contains(text) || user.contains(text))
            return false;
        if (firstWord && Ascii
                .toLowerCase(text.substring(1))
                .equals(text.substring(1)))
        {
            String lower = Ascii.toLowerCase(text);
            return !system.contains(lower) && !user.contains(lower);
        }
        return true;
    }

    private record QuoteSettings(String leftSingle, String rightSingle, String leftDouble, String rightDouble)
    {
        boolean matches(SmartQuotesDocumentSetSettings settings)
        {
            return leftSingle.equals(settings.leftsingle) && rightSingle.equals(settings.rightsingle) && leftDouble.equals(
                    settings.leftdouble) && rightDouble.equals(settings.rightdouble);
        }
    }

    /* Add the cursor word to the user dictionary unless either dictionary already has it. */
    public static final class AddToUserDictionaryAction extends AbstractEditorAction implements VoidAction
    {
        private final SpellcheckerAddon addon;
        private final UndoAddon undo;

        @Inject
        public AddToUserDictionaryAction(WordProcessor wordProcessor, EventBus eventBus, SpellcheckerAddon addon, UndoAddon undo)
        {
            super(wordProcessor, eventBus);
            this.addon = addon;
            this.undo = undo;
        }

        @Override
        public void execute()
        {
            DocumentSet ds = getDocumentSet();
            String text = addon.simpleText(word(ds.current), ds.addOns.smartquotes);
            if (text.isEmpty())
                return;
            if (addon
                    .userDictionary(ds)
                    .contains(text) || addon
                    .systemDictionary()
                    .contains(text))
            {
                wordProcessor.nonmodalMessage("Word '" + text + "' already in dictionary.");
                return;
            }

            /* Append one verbatim paragraph and invalidate the cached lookup. */
            Document dictionary = addon.userDictionaryDocument(ds);
            undo.checkpoint(dictionary);
            dictionary.paragraphs.add(Paragraph
                    .builder()
                    .setDocumentStyle("V")
                    .setWords(text)
                    .build());
            dictionary.renumber(wordProcessor.getDocumentStyles());
            ds.touch();
            addon.userWords = null;
            wordProcessor.nonmodalMessage("Word '" + text + "' added to user dictionary.");
        }
    }

    /* Scan from the cursor or just after the mark, wrapping at the end of the document. */
    public static final class FindNextMisspeltWordAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        private final SpellcheckerAddon addon;

        @Inject
        public FindNextMisspeltWordAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui, SpellcheckerAddon addon)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.addon = addon;
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            ui
                    .immediateMessage("Searching...");
            int p = document.markParagraph >= 0 ? document.markParagraph : document.cursorParagraph;
            int w = document.markParagraph >= 0 ? document.markWord + 1 : document.cursorWord;
            if (w >= document.paragraphs
                    .get(p)
                    .words()
                    .size())
            {
                p = (p + 1) % document.paragraphs.size();
                w = 0;
            }
            int startParagraph = p;
            int startWord = w;
            do
            {
                /* Use the layout's sentence starts, just as live highlighting does. */
                Paragraph paragraph = document.paragraphs.get(p);
                ImmutableList<String> words = paragraph.words();
                Paragraph.WrapData layout = document.wrapParagraph(p, wordProcessor.getDocumentStyles());
                while (w < words.size())
                {
                    String text = words.get(w);
                    if (addon.isMisspelt(text,
                            layout
                                    .sentences()
                                    .contains(w)))
                    {
                        document.markParagraph = p;
                        document.markWord = w;
                        document.markOffset = 0;
                        document.stickySelection = false;
                        document.cursorParagraph = p;
                        document.cursorWord = w;
                        document.cursorOffset = text.length();
                        wordProcessor.nonmodalMessage("Misspelt word found.");
                        return;
                    }
                    w++;
                    if (p == startParagraph && w == startWord)
                        throw new FailedActionException("No misspelt words found.");
                }
                p = (p + 1) % document.paragraphs.size();
                w = 0;
            } while (p != startParagraph || startWord != 0);
            throw new FailedActionException("No misspelt words found.");
        }
    }

    /* Per-document-set configuration user interface. */
    public static final class ConfigureSpellcheckerAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        @Inject
        public ConfigureSpellcheckerAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
        }

        private static CheckboxWidget checkbox(int row, String label, boolean value)
        {
            return new CheckboxWidget()
                    .setBounds(1, row, -1, row)
                    .setLabel(label)
                    .setValue(value);
        }

        @Override
        public void execute() throws FailedActionException
        {
            DocumentSet ds = getDocumentSet();
            SpillchockerDocumentSetSettings settings = ds.addOns.spellchecker;
            CheckboxWidget enabled;
            CheckboxWidget system;
            CheckboxWidget user;
            boolean confirmed = ui
                    .newForm()
                    .setTitle("Configure Spellchecker")
                    .setHeight(7)
                    .setRedraw(this::redrawNow)
                    .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(enabled = checkbox(1, "Display misspelt words:", settings.enabled))
                    .add(system = checkbox(3, "Use system dictionary:", settings.usesystemdictionary))
                    .add(user = checkbox(5, "Use user dictionary:", settings.useuserdictionary))
                    .run();
            queueAsyncRedraw();
            if (!confirmed)
                throw new FailedActionException();

            /* Apply and persist the confirmed settings with the document set. */
            settings.enabled = enabled.value;
            settings.usesystemdictionary = system.value;
            settings.useuserdictionary = user.value;
            ds.touch();
        }
    }

    /* Choose and load a replacement system word list before updating the saved preferences. */
    public static final class ConfigureSystemDictionaryAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        private final SpellcheckerAddon addon;
        private final FileBrowser browser;
        private final System system;

        @Inject
        public ConfigureSystemDictionaryAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui,
                SpellcheckerAddon addon, FileBrowser browser, System system)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.addon = addon;
            this.browser = browser;
            this.system = system;
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* On Windows, offer the bundled word lists before opening the file browser. */
            SpillchockerGlobalSettings settings = addon.globalSettings.systemdictionary;
            DictionarySource source = BuildInfo.WINDOWS ? chooseSource(settings) : EXTERNAL;
            String filename = null;
            if (source == EXTERNAL)
            {
                filename = browser.run("Load new system dictionary",
                        "Select the dictionary file to load.",
                        false,
                        null,
                        this::redrawNow);
                if (filename == null)
                    throw new FailedActionException();
            }

            /* Keep the previous dictionary if the selected file cannot be read. */
            Set<String> words;
            try
            {
                words = readSystemDictionary(filename, source);
            }
            catch (IOException | IllegalArgumentException e)
            {
                throw new FailedActionException("Failed to load system dictionary: " + e.getMessage());
            }
            settings.filename = filename;
            settings.source = source;
            addon.loadedFilename = filename;
            addon.loadedSource = source;
            addon.systemWords = words;
            queueAsyncRedraw();
            try
            {
                addon.globalSettings.saveGlobalSettings(system.getConfigDirectory());
            }
            catch (IOException | IllegalArgumentException e)
            {
                throw new FailedActionException("Settings could not be saved: " + e.getMessage());
            }
        }

        /* Start on the currently configured source. */
        private DictionarySource chooseSource(SpillchockerGlobalSettings settings) throws FailedActionException
        {
            DictionarySource selected = configuredSource(settings);
            ImmutableList<BrowserWidget.Item<DictionarySource>> items = ImmutableList.of(itemOf(BRITISH,
                            "British English",
                            null),
                    itemOf(AMERICAN_CANADIAN, "American-Canadian English", null),
                    itemOf(EXTERNAL, "Choose a dictionary file...", null));
            BrowserWidget<DictionarySource> choices = new BrowserWidget<DictionarySource>()
                    .setBounds(1, 1, -1, -1)
                    .setData(items);
            for (int index = 0; index < items.size(); index++)
                if (items
                        .get(index)
                        .data() == selected)
                {
                    choices.setCursor(index);
                    break;
                }
            boolean confirmed = ui
                    .newForm()
                    .setTitle("Load new system dictionary")
                    .setHeight(7)
                    .setRedraw(this::redrawNow)
                    .setHelpText("RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(choices)
                    .run();
            BrowserWidget.@Nullable Item<DictionarySource> item = choices.getSelectedItem();
            if (!confirmed || item == null)
                throw new FailedActionException();
            return item.data();
        }
    }
}
