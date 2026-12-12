package com.phanduy.aliexscrap.search;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SearchHelpTest {

    private static final File PANEL = new File("src/main/resources/com/phanduy/aliexscrap/SearchProductsPanel.fxml");
    /** Màn hình chính: cột Cấu hình / Điều khiển, các khối của PANEL được gắn vào đây. */
    private static final File MAIN = new File("src/main/resources/com/phanduy/aliexscrap/OldHomePanel.fxml");

    private static String allHelpText() {
        StringBuilder sb = new StringBuilder();
        for (SearchHelp.Section s : SearchHelp.sections()) {
            sb.append(s.title).append('\n');
            if (s.intro != null) sb.append(s.intro).append('\n');
            for (SearchHelp.Item i : s.items) sb.append(i.name).append('\n').append(i.text).append('\n');
        }
        return sb.toString();
    }

    @Test
    void everySectionAndItemHasText() {
        List<SearchHelp.Section> sections = SearchHelp.sections();
        assertFalse(sections.isEmpty());
        for (SearchHelp.Section s : sections) {
            assertFalse(s.title.trim().isEmpty());
            assertFalse(s.items.isEmpty(), s.title);
            for (SearchHelp.Item i : s.items) {
                assertFalse(i.name.trim().isEmpty(), s.title);
                assertFalse(i.text.trim().isEmpty(), i.name);
            }
        }
    }

    /** Mọi nút, ô tick và nhãn ô nhập đang hiện trên màn hình đều phải có trong hướng dẫn. */
    @Test
    void everyVisibleControlOnTheScreenIsExplained() throws Exception {
        List<String> names = new ArrayList<>();
        for (File f : new File[]{PANEL, MAIN}) {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f);
            collect(doc.getDocumentElement(), names);
        }
        assertTrue(names.size() >= 25, "found " + names);
        assertTrue(names.contains("Cào sản phẩm từ store và từ khóa với chrome extension"), "main screen read: " + names);

        String help = allHelpText();
        List<String> missing = new ArrayList<>();
        for (String name : names) {
            if (!help.contains(name)) missing.add(name);
        }
        assertTrue(missing.isEmpty(), "chưa có trong hướng dẫn: " + missing);
    }

    private static void collect(Element e, List<String> out) {
        // Phần Rewrite description đang ẩn: không cần hướng dẫn
        if ("rewriteSection".equals(e.getAttribute("fx:id"))) return;
        if ("helpButton".equals(e.getAttribute("fx:id"))) return;
        String tag = e.getTagName();
        String text = e.getAttribute("text").trim();
        if (!text.isEmpty()) {
            if (tag.equals("Button") || tag.equals("CheckBox")) {
                out.add(firstWords(text, 6));
            } else if (tag.equals("Label") && text.endsWith(":") || tag.equals("Label") && text.endsWith(": ")) {
                text = text.trim();
                out.add(text.substring(0, text.length() - 1)); // nhãn của ô nhập, vd "Từ khóa:"
            } else if (tag.equals("Label") && e.getAttribute("style").contains("bold")) {
                out.add(text); // tiêu đề block, vd "Tìm kiếm sản phẩm", "Logs"
            }
        }
        NodeList children = e.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element) collect((Element) n, out);
        }
    }

    private static String firstWords(String text, int count) {
        String[] words = text.split("\\s+");
        if (words.length <= count) return text;
        return String.join(" ", java.util.Arrays.copyOf(words, count));
    }
}
