package at.darwish.labfhir.core.parse;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Small DOM helpers shared by the XML-based adapters. Parsing is hardened against external entities.
 */
public final class Xml {

    private Xml() {
    }

    public static Document parse(InputStream in) throws IOException, SAXException {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            var builder = f.newDocumentBuilder();
            // errors are reported through the exception, not printed to the console
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
            return builder.parse(in);
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("XML parser not available", e);
        }
    }

    /** First direct child element with the given name, or {@code null}. */
    public static Element child(Element parent, String name) {
        if (parent == null) {
            return null;
        }
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && name.equals(e.getTagName())) {
                return e;
            }
        }
        return null;
    }

    /** Follows a path of direct child elements, e.g. {@code path(e, "test", "test_code")}. */
    public static Element path(Element start, String... names) {
        Element current = start;
        for (String name : names) {
            current = child(current, name);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /** Trimmed text of the element at the path, or {@code null} if missing or empty. */
    public static String text(Element start, String... names) {
        Element e = path(start, names);
        if (e == null) {
            return null;
        }
        String t = flatText(e).strip();
        return t.isEmpty() ? null : t;
    }

    /**
     * Text content where line-break elements become spaces and whitespace is collapsed.
     */
    public static String flatText(Element e) {
        StringBuilder sb = new StringBuilder();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
                sb.append(n.getNodeValue());
            } else if (n instanceof Element child) {
                sb.append(' ').append(flatText(child)).append(' ');
            }
        }
        return sb.toString().replaceAll("\\s+", " ");
    }

    /** Direct child elements with the given name, in document order. */
    public static List<Element> children(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        if (parent == null) {
            return result;
        }
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && name.equals(e.getTagName())) {
                result.add(e);
            }
        }
        return result;
    }

    /** All descendant elements with the given name, in document order. */
    public static List<Element> descendants(Element root, String name) {
        NodeList list = root.getElementsByTagName(name);
        List<Element> result = new ArrayList<>(list.getLength());
        for (int i = 0; i < list.getLength(); i++) {
            result.add((Element) list.item(i));
        }
        return result;
    }

    /** Nearest ancestor with the given name, or {@code null}. */
    public static Element ancestor(Element e, String name) {
        Node n = e.getParentNode();
        while (n instanceof Element a) {
            if (name.equals(a.getTagName())) {
                return a;
            }
            n = a.getParentNode();
        }
        return null;
    }
}
