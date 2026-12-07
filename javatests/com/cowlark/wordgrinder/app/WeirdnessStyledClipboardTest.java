package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.ClipboardActions.PasteAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.fileio.DocumentClipboard;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessStyledClipboardTest extends WordProcessorTestSupport
{
    /* Preserves style when copying Unicode fragments. */
    @Test
    public void preservesStyleWhenCopyingUnicodeFragments() throws Exception
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String italic = Word.createStyleByte(Word.ITALIC);
        String label = "File→Edit→Fnord";
        String word = italic + "→Edit→Fnord" + label;
        assertThat(Word.deleteFromWord(word, 2, word.length())).isEqualTo(italic + "→");

        document.paragraphs.set(0, fixture.paragraph("Word", italic + label, "Word"));
        document.markParagraph = 0;
        document.markWord = 1;
        document.markOffset = 0;
        document.cursorWord = 1;
        document.cursorOffset = label.length() + 1;
        Action
                .of(CopyAction.class)
                .execute();

        DocumentClipboard clipboard = Injector.create(DocumentClipboard.class);
        assertThat(clipboard.read().paragraphs
                .getFirst()
                .words()).containsExactly(italic + label);
        Action
                .of(PasteAction.class)
                .execute();
        assertThat(document.paragraphs
                .getFirst()
                .words()).containsExactly("Word", italic + label + label, "Word");

        document.markParagraph = 0;
        document.markWord = 1;
        document.markOffset = 5;
        document.cursorOffset = 6;
        Action
                .of(CopyAction.class)
                .execute();
        assertThat(clipboard.read().paragraphs
                .getFirst()
                .words()).containsExactly(italic + "→");
    }
}
