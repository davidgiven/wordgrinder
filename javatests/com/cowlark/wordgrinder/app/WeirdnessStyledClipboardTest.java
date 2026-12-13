package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.ClipboardActions.PasteAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.document.Position;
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

        document.setParagraph(0, fixture.paragraph("Word", italic + label, "Word"));
        document.setMark(new Position(0, 1, 0));
        document.setCursor(new Position(document.getCursor().paragraph(), 1, label.length() + 1));
        Action
                .of(CopyAction.class)
                .execute();

        DocumentClipboard clipboard = Injector.create(DocumentClipboard.class);
        assertThat(clipboard.read().getParagraphs()
                .getFirst()
                .getWords()).containsExactly(italic + label);
        Action
                .of(PasteAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("Word", italic + label + label, "Word");

        document.setMark(new Position(0, 1, 5));
        document.setCursor(document.getCursor().withOffset(6));
        Action
                .of(CopyAction.class)
                .execute();
        assertThat(clipboard.read().getParagraphs()
                .getFirst()
                .getWords()).containsExactly(italic + "→");
    }
}
