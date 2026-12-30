package dev.xbla.extract.core;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public final class Names {

    private static final Set<String> JUNK = new HashSet<>(
            Arrays.asList("Thumbs.db", ".DS_Store", "desktop.ini", "ehthumbs.db"));
    private static final Pattern FORBIDDEN = Pattern.compile("[\\\\/:*?\"<>|\\x00-\\x1F]");
    private static final Pattern TITLE_TAG = Pattern.compile(
            "(?is)<(?:[\\w.-]+:)?(name|title|displayname)\\b[^>]*>(.*?)</(?:[\\w.-]+:)?\\1\\s*>");

    private Names() {
    }

    public static boolean isJunk(String name) {
        return JUNK.contains(name);
    }

    public static String sanitize(String name) {
        String cleaned = FORBIDDEN.matcher(name).replaceAll("_").trim();
        while (cleaned.endsWith(".") || cleaned.endsWith(" ")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned.isEmpty() ? "_" : cleaned;
    }

    /** Title from an ArcadeInfo.xml document. */
    public static String parseArcadeName(byte[] xml) {
        if (xml == null || xml.length == 0) {
            return null;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new ByteArrayInputStream(xml));
            String direct = firstText(doc, "name", "title", "displayname");
            if (direct != null) {
                return direct;
            }
            NodeList arcade = doc.getElementsByTagName("ArcadeInfo");
            for (int i = 0; i < arcade.getLength(); i++) {
                Node node = arcade.item(i);
                if (node instanceof Element) {
                    NodeList children = node.getChildNodes();
                    for (int j = 0; j < children.getLength(); j++) {
                        Node child = children.item(j);
                        if (child instanceof Element
                                && "name".equalsIgnoreCase(child.getNodeName())) {
                            String text = child.getTextContent();
                            if (text != null && !text.trim().isEmpty()) {
                                return text.trim();
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // fall back to a tolerant regex scan below
        }
        Matcher matcher = TITLE_TAG.matcher(new String(xml, java.nio.charset.StandardCharsets.ISO_8859_1));
        while (matcher.find()) {
            String text = matcher.group(2).replaceAll("<[^>]*>", "").trim();
            if (!text.isEmpty()) {
                return text;
            }
        }
        return null;
    }

    private static String firstText(Document doc, String... tags) {
        for (String tag : tags) {
            NodeList nodes = doc.getElementsByTagName(tag);
            for (int i = 0; i < nodes.getLength(); i++) {
                String text = nodes.item(i).getTextContent();
                if (text != null && !text.trim().isEmpty()) {
                    return text.trim();
                }
            }
        }
        return null;
    }

    /** Longest printable ASCII run of at least 5 characters with 4+ alphanumerics. */
    public static String longestAsciiWord(byte[] data) {
        String best = "";
        StringBuilder current = new StringBuilder();
        for (byte b : data) {
            int c = b & 0xFF;
            if (c >= 32 && c < 127) {
                current.append((char) c);
            } else {
                best = pick(best, current);
                current.setLength(0);
            }
        }
        best = pick(best, current);
        return best.isEmpty() ? null : best;
    }

    private static String pick(String best, StringBuilder current) {
        if (current.length() < 5) {
            return best;
        }
        String word = current.toString().trim();
        int alnum = 0;
        for (int i = 0; i < word.length(); i++) {
            if (Character.isLetterOrDigit(word.charAt(i))) {
                alnum++;
            }
        }
        return alnum >= 4 && word.length() > best.length() ? word : best;
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        String[] units = {"KB", "MB", "GB", "TB"};
        double value = bytes;
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.US, unit >= 2 ? "%.2f %s" : "%.1f %s", value, units[unit]);
    }

    /** File name without extension, used as the default output folder name. */
    public static String baseName(String displayName) {
        if (displayName == null || displayName.isEmpty()) {
            return "XBLA";
        }
        int dot = displayName.lastIndexOf('.');
        String base = dot > 0 ? displayName.substring(0, dot) : displayName;
        return sanitize(base);
    }
}
