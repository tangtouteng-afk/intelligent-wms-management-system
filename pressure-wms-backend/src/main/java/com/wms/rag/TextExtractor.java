package com.wms.rag;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 多类型文件 → 纯文本（阶段2 任务2「文件到向量库的转换」第一步）。
 *
 * <p>支持：txt / md / csv / json / log / xml / html（含 GBK 自动兜底）、
 * pdf（PDFBox）、docx（JDK 自带 zip 解析 word/document.xml）、
 * xlsx（zip 解析 sharedStrings + worksheet）。不落盘，全部在内存中解析。</p>
 *
 * <p>二进制且不支持解析的类型返回 null，文件仍可上传/下载，只是不参与向量化。</p>
 */
public final class TextExtractor {

    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern SCRIPT = Pattern.compile("(?is)<(script|style)[^>]*>.*?</\\1>");
    /** XML 常把业务值放在属性里（如 &lt;sensor id="TR-02"/&gt;），去标签前需要保留属性值 */
    private static final Pattern XML_ATTR_VALUE = Pattern.compile("[\\w:.\\-]+\\s*=\\s*([\"'])(.*?)\\1", Pattern.DOTALL);

    private static final int MAX_TEXT_LENGTH = 1000000;

    private TextExtractor() {
    }

    /**
     * @return 抽取的纯文本；null 表示该类型暂不支持文本抽取（文件仍可保存/下载）
     */
    public static String extract(String filename, byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        String extension = extension(filename);
        if ("pdf".equals(extension)) {
            return trim(extractPdf(bytes));
        }
        if ("docx".equals(extension)) {
            return trim(extractDocx(bytes));
        }
        if ("xlsx".equals(extension)) {
            return trim(extractXlsx(bytes));
        }
        if ("txt".equals(extension) || "md".equals(extension) || "markdown".equals(extension)
                || "csv".equals(extension) || "json".equals(extension) || "log".equals(extension)
                || "properties".equals(extension) || "sql".equals(extension) || "yaml".equals(extension)
                || "yml".equals(extension)) {
            return trim(decodeText(bytes));
        }
        if ("html".equals(extension) || "htm".equals(extension) || "xml".equals(extension)) {
            String raw = decodeText(bytes);
            String plain = SCRIPT.matcher(raw).replaceAll(" ").replaceAll("(?s)<[^>]+>", " ");
            if ("xml".equals(extension)) {
                // HTML 的标签属性多为样式信息应丢弃；XML 配置往往把编码、阈值写在属性里，
                // 直接去标签会丢掉全部业务值，因此把属性值补进正文后再一起清洗。
                StringBuilder attributes = new StringBuilder();
                Matcher matcher = XML_ATTR_VALUE.matcher(raw);
                while (matcher.find()) {
                    attributes.append(matcher.group(2)).append(' ');
                }
                plain = attributes.append(plain).toString();
            }
            return trim(unescape(plain));
        }
        return null;
    }

    public static String extension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase();
    }

    private static String extractPdf(byte[] bytes) throws IOException {
        PDDocument document = PDDocument.load(bytes);
        try {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        } finally {
            document.close();
        }
    }

    private static String extractDocx(byte[] bytes) throws IOException {
        String xml = readZipEntry(bytes, "word/document.xml");
        if (xml == null) {
            return null;
        }
        String text = xml.replaceAll("(?i)</w:p>", "\n")
                .replaceAll("(?i)<w:tab[^>]*/>", "\t")
                .replaceAll("(?i)<w:br[^>]*/>", "\n")
                .replaceAll("(?s)<[^>]+>", "");
        return unescape(text);
    }

    private static String extractXlsx(byte[] bytes) throws IOException {
        Map<String, String> entries = readZipEntries(bytes, "xl/");
        List<String> strings = new ArrayList<>();
        String shared = entries.get("xl/sharedStrings.xml");
        if (shared != null) {
            NodeList items = parseXml(shared).getElementsByTagName("si");
            for (int i = 0; i < items.getLength(); i++) {
                strings.add(textRuns((Element) items.item(i)));
            }
        }
        StringBuilder result = new StringBuilder();
        List<String> sheets = new ArrayList<>();
        for (String name : entries.keySet()) {
            if (name.matches("xl/worksheets/[^/]+\\.xml")) {
                sheets.add(name);
            }
        }
        java.util.Collections.sort(sheets);
        if (sheets.isEmpty()) {
            throw new IOException("未找到 Excel 工作表");
        }
        for (String sheet : sheets) {
            NodeList rows = parseXml(entries.get(sheet)).getElementsByTagName("row");
            for (int r = 0; r < rows.getLength(); r++) {
                NodeList cells = ((Element) rows.item(r)).getElementsByTagName("c");
                for (int c = 0; c < cells.getLength(); c++) {
                    if (c > 0) {
                        result.append('\t');
                    }
                    Element cell = (Element) cells.item(c);
                    NodeList values = cell.getElementsByTagName("v");
                    String value = values.getLength() == 0 ? "" : values.item(0).getTextContent();
                    if ("s".equals(cell.getAttribute("t"))) {
                        try {
                            int index = Integer.parseInt(value.trim());
                            value = strings.get(index);
                        } catch (NumberFormatException | IndexOutOfBoundsException e) {
                            throw new IOException("Excel 共享字符串索引无效", e);
                        }
                    } else if ("inlineStr".equals(cell.getAttribute("t"))) {
                        value = textRuns(cell);
                    }
                    result.append(value);
                }
                result.append('\n');
            }
            result.append('\n');
        }
        return result.toString();
    }

    /** 一个 si 可能含多个富文本 run，必须合并后才占一个共享字符串索引。 */
    private static String textRuns(Element element) {
        StringBuilder text = new StringBuilder();
        NodeList runs = element.getElementsByTagName("t");
        for (int i = 0; i < runs.getLength(); i++) {
            text.append(runs.item(i).getTextContent());
        }
        return text.toString();
    }

    private static Document parseXml(String xml) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IOException("Office XML 内容无效", e);
        }
    }

    private static String readZipEntry(byte[] bytes, String entryName) throws IOException {
        String content = readZipEntries(bytes, entryName).get(entryName);
        if (content == null) {
            throw new IOException("文件缺少 " + entryName);
        }
        return content;
    }

    /** 限制解压体积，避免小压缩文件耗尽内存；不把文件写入磁盘。 */
    private static Map<String, String> readZipEntries(byte[] bytes, String prefix) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        long total = 0;
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int count;
                    long entrySize = 0;
                    boolean matched = entry.getName().startsWith(prefix) && entry.getName().endsWith(".xml");
                    while ((count = zip.read(buffer)) != -1) {
                        total += count;
                        entrySize += count;
                        if (total > 64L * 1024 * 1024 || entrySize > 20L * 1024 * 1024) {
                            throw new IOException("Office 文件解压后过大，请拆分后上传");
                        }
                        if (matched) {
                            out.write(buffer, 0, count);
                        }
                    }
                    if (matched) {
                        result.put(entry.getName(), new String(out.toByteArray(), StandardCharsets.UTF_8));
                    }
                }
                zip.closeEntry();
            }
        }
        return result;
    }

    private static String decodeText(byte[] bytes) {
        String utf8 = new String(bytes, StandardCharsets.UTF_8);
        if (utf8.indexOf('\uFFFD') >= 0) {
            return new String(bytes, Charset.forName("GBK"));
        }
        return utf8;
    }

    private static String unescape(String text) {
        return text.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&#39;", "'").replace("&amp;", "&");
    }

    private static String trim(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.replaceAll("[\\t ]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n").trim();
        return cleaned.length() > MAX_TEXT_LENGTH
                ? cleaned.substring(0, MAX_TEXT_LENGTH) : cleaned;
    }
}
