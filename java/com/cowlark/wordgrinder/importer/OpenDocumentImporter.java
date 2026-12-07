/* © 2008-2013 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Word;
import org.jspecify.annotations.Nullable;
import org.kxml2.io.KXmlParser;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Imports a complete ODT package.
 */
public final class OpenDocumentImporter extends AbstractImporter
{
    private static final String OFFICE_NS = "urn:oasis:names:tc:opendocument:xmlns:office:1.0";
    private static final String STYLE_NS = "urn:oasis:names:tc:opendocument:xmlns:style:1.0";
    private static final String TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static final String FO_NS = "urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0";

    private static Reader xmlReader(InputStream input) throws IOException
    {
        return new StringReader(new String(input.readAllBytes(), StandardCharsets.UTF_8));
    }

    /* Find out what styles the document creates, then import the office text. */
    private static void readContent(Element content, Map<String, Style> styles, ImportState state) throws IOException
    {
        collectStyles(content, styles);
        Element body = content.child(OFFICE_NS, "body");
        Element text = body == null ? null : body.child(OFFICE_NS, "text");
        if (text == null)
            throw new IOException("OpenDocument content has no office:text body.");
        importParagraphs(text, styles, state, "P");
    }

    /* Read named and automatic styles from either XML part. */
    private static void collectStyles(Element root, Map<String, Style> styles)
    {
        for (Object child : root.children)
        {
            if (!(child instanceof Element section)
                    || !(section.is(OFFICE_NS, "styles") || section.is(OFFICE_NS, "automatic-styles")))
                continue;
            for (Object item : section.children)
            {
                if (item instanceof Element element && element.is(STYLE_NS, "style"))
                {
                    String name = element.attribute(STYLE_NS, "name");
                    if (name != null)
                        styles.put(name, parseStyle(element));
                }
            }
        }
    }

    /* Extract indentation and the three character styles represented by WordGrinder. */
    private static Style parseStyle(Element element)
    {
        Element text = element.child(STYLE_NS, "text-properties");
        Element paragraph = element.child(STYLE_NS, "paragraph-properties");
        int attributes = 0;
        if (text != null)
        {
            if ("italic".equals(text.attribute(FO_NS, "font-style")))
                attributes |= Word.ITALIC;
            if ("bold".equals(text.attribute(FO_NS, "font-weight")))
                attributes |= Word.BOLD;
            if ("solid".equals(text.attribute(STYLE_NS, "text-underline-style")))
                attributes |= Word.UNDERLINE;
        }
        boolean indented = paragraph != null && paragraph.attribute(FO_NS, "margin-left") != null;
        return new Style(element.attribute(STYLE_NS, "parent-style-name"), attributes, indented);
    }

    /* Inherit styles, stopping at missing or cyclic parent references. */
    private static Style resolveStyle(@Nullable String name, Map<String, Style> styles)
    {
        HashSet<String> seen = new HashSet<String>();
        int attributes = 0;
        boolean indented = false;
        while (name != null && seen.add(name))
        {
            Style style = styles.get(name);
            if (style == null)
                break;
            attributes |= style.attributes();
            indented |= style.indented();
            name = style.parent();
        }
        return new Style(null, attributes, indented);
    }

    /* Translate paragraphs, heading levels and list items to WordGrinder styles. */
    private static void importParagraphs(Element parent, Map<String, Style> styles, ImportState state,
            String defaultStyle)
    {
        for (Object child : parent.children)
        {
            if (!(child instanceof Element element))
                continue;
            if (element.is(TEXT_NS, "p"))
            {
                String sourceStyle = element.attribute(TEXT_NS, "style-name");
                Style style = resolveStyle(sourceStyle, styles);
                addText(element, styles, state);
                state.flushParagraph(style.indented() ? "Q" : "PRE".equals(sourceStyle) ? "PRE" : defaultStyle);
            }
            else if (element.is(TEXT_NS, "h"))
            {
                addText(element, styles, state);
                String level = element.attribute(TEXT_NS, "outline-level");
                state.flushParagraph("H" + headingLevel(level));
            }
            else if (element.is(TEXT_NS, "list"))
            {
                boolean numbered = "LN".equals(element.attribute(TEXT_NS, "style-name"));
                for (Object item : element.children)
                    if (item instanceof Element listItem && listItem.is(TEXT_NS, "list-item"))
                        importParagraphs(listItem, styles, state,
                                numbered || listItem.attribute(TEXT_NS, "start-value") != null ? "LN" : "LB");
            }
        }
    }

    /* Missing or malformed outline levels default to the first heading level. */
    private static int headingLevel(@Nullable String level)
    {
        if (level != null)
        {
            try
            {
                return Math.clamp(Integer.parseInt(level), 1, 4);
            }
            catch (NumberFormatException e)
            {
                /* Use the default level below. */
            }
        }
        return 1;
    }

    /* Walk inline elements, restoring the surrounding attributes when a span ends. */
    private static void addText(Element parent, Map<String, Style> styles, ImportState state)
    {
        for (Object child : parent.children)
        {
            if (child instanceof String text)
                state.textWords(text, false);
            else if (child instanceof Element element)
            {
                if (element.is(TEXT_NS, "s") || element.is(TEXT_NS, "tab") || element.is(TEXT_NS, "line-break"))
                    state.flushWord(false);
                else
                {
                    int previous = state.styles();
                    if (element.is(TEXT_NS, "span"))
                        state.styleOn(resolveStyle(element.attribute(TEXT_NS, "style-name"), styles).attributes());
                    addText(element, styles, state);
                    state.setStyles(previous);
                }
            }
        }
    }

    /* Collect XML elements and text while rejecting document type declarations. */
    private static Element parseXml(Reader input) throws IOException
    {
        try
        {
            KXmlParser parser = new KXmlParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(input);
            ArrayDeque<Element> stack = new ArrayDeque<Element>();
            Element document = new Element("", "", Map.of());
            stack.push(document);
            int token;
            while ((token = parser.nextToken()) != XmlPullParser.END_DOCUMENT)
            {
                switch (token)
                {
                    case XmlPullParser.START_TAG ->
                    {
                        HashMap<String, String> attributes = new HashMap<String, String>();
                        for (int i = 0; i < parser.getAttributeCount(); i++)
                            attributes.put(parser.getAttributeNamespace(i) + " " + parser.getAttributeName(i),
                                    parser.getAttributeValue(i));
                        Element element = new Element(parser.getNamespace(), parser.getName(), attributes);
                        stack.element().children.add(element);
                        stack.push(element);
                    }
                    case XmlPullParser.END_TAG -> stack.pop();
                    case XmlPullParser.DOCDECL -> throw new IOException("OpenDocument XML must not contain a DTD.");
                    case XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF ->
                    {
                        String text = parser.getText();
                        if (text == null)
                            throw new IOException("Unresolved entity in OpenDocument XML.");
                        stack.element().children.add(text);
                    }
                    default ->
                    { /* Comments and processing instructions carry no document text. */ }
                }
            }
            for (Object item : document.children)
                if (item instanceof Element root)
                    return root;
            throw new IOException("Missing OpenDocument XML root.");
        }
        catch (XmlPullParserException e)
        {
            throw new IOException("Invalid OpenDocument XML.", e);
        }
    }

    /**
     * Reads styles.xml and content.xml without closing the caller's stream.
     */
    @Override
    protected void read(InputStream input, ImportState state) throws IOException
    {
        /* Load the styles and content subdocuments regardless of their order in the ZIP. */
        Element styles = null;
        Element content = null;
        try (ZipInputStream zip = new ZipInputStream(new FilterInputStream(input)
        {
            @Override
            public void close()
            {
            }
        }))
        {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry())
            {
                switch (entry.getName())
                {
                    case "styles.xml" -> styles = parseXml(xmlReader(zip));
                    case "content.xml" -> content = parseXml(xmlReader(zip));
                    default ->
                    { /* Skip other archive parts. */ }
                }
            }
        }
        if (styles == null || content == null)
            throw new IOException("An OpenDocument package requires styles.xml and content.xml.");

        /* Resolve declared styles before traversing the content. */
        HashMap<String, Style> definitions = new HashMap<String, Style>();
        collectStyles(styles, definitions);
        readContent(content, definitions, state);
    }

    private record Style(@Nullable String parent, int attributes, boolean indented) {}

    /* Use namespace URIs as keys so arbitrary document prefixes work. */
    private static final class Element
    {
        private final String namespace;
        private final String name;
        private final Map<String, String> attributes;
        private final List<Object> children = new ArrayList<>();

        Element(String namespace, String name, Map<String, String> attributes)
        {
            this.namespace = namespace;
            this.name = name;
            this.attributes = attributes;
        }

        boolean is(String namespace, String name)
        {
            return this.namespace.equals(namespace) && this.name.equals(name);
        }

        @Nullable String attribute(String namespace, String name)
        {
            return attributes.get(namespace + " " + name);
        }

        @Nullable Element child(String namespace, String name)
        {
            for (Object child : children)
                if (child instanceof Element element && element.is(namespace, name))
                    return element;
            return null;
        }
    }
}
