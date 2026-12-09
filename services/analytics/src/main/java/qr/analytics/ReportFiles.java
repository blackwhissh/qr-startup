package qr.analytics;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Excel and PDF renderers for the analytics export. No third-party office library. */
final class ReportFiles {
  record Block(String title, List<String> headers, List<List<String>> rows) {}

  record Sheet(String name, List<Block> blocks) {}

  private ReportFiles() {}

  static byte[] xlsx(String title, String subtitle, List<Sheet> sheets) {
    Strings strings = new Strings();
    List<String> worksheets = new ArrayList<>();
    List<String> names = new ArrayList<>();
    for (Sheet sheet : sheets) {
      names.add(sheetName(sheet.name(), names));
      worksheets.add(worksheet(title, subtitle, sheet, strings));
    }
    if (worksheets.isEmpty()) {
      names.add("Analytics");
      worksheets.add(worksheet(title, subtitle, new Sheet("Analytics", List.of()), strings));
    }
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
      put(zip, "[Content_Types].xml", contentTypes(worksheets.size()));
      put(zip, "_rels/.rels", rootRels());
      put(zip, "xl/workbook.xml", workbook(names));
      put(zip, "xl/_rels/workbook.xml.rels", workbookRels(worksheets.size()));
      put(zip, "xl/styles.xml", styles());
      put(zip, "xl/sharedStrings.xml", strings.xml());
      for (int i = 0; i < worksheets.size(); i++) {
        put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", worksheets.get(i));
      }
      zip.close();
      return out.toByteArray();
    } catch (Exception ex) {
      throw new IllegalStateException("Could not build the spreadsheet.", ex);
    }
  }

  static byte[] pdf(String title, String subtitle, List<Sheet> sheets) {
    Pdf pdf = new Pdf(title);
    pdf.begin(title, subtitle);
    if (sheets.isEmpty()) {
      pdf.heading("Analytics");
      pdf.line("Nothing to export.");
    }
    for (Sheet sheet : sheets) {
      pdf.heading(sheet.name());
      if (sheet.blocks().isEmpty()) pdf.line("Nothing to export.");
      for (Block block : sheet.blocks()) pdf.table(block);
    }
    return pdf.finish();
  }

  private static String worksheet(String title, String subtitle, Sheet sheet, Strings strings) {
    StringBuilder rows = new StringBuilder();
    int row = 1;
    row = addRow(rows, row, List.of(title), true, strings);
    row = addRow(rows, row, List.of(subtitle), false, strings);
    row = addRow(rows, row, List.of(), false, strings);
    int columns = 1;
    for (Block block : sheet.blocks()) {
      if (block.title() != null && !block.title().isBlank()) {
        row = addRow(rows, row, List.of(block.title()), true, strings);
      }
      if (!block.headers().isEmpty()) {
        columns = Math.max(columns, block.headers().size());
        row = addRow(rows, row, block.headers(), true, strings);
      }
      List<List<String>> body =
          block.rows().isEmpty() ? List.of(List.of("No rows in this range.")) : block.rows();
      for (List<String> cells : body) {
        columns = Math.max(columns, cells.size());
        row = addRow(rows, row, cells, false, strings);
      }
      row = addRow(rows, row, List.of(), false, strings);
    }
    StringBuilder cols = new StringBuilder();
    cols.append("<cols>");
    for (int i = 1; i <= columns; i++) {
      cols.append("<col min=\"")
          .append(i)
          .append("\" max=\"")
          .append(i)
          .append("\" width=\"22\" customWidth=\"1\"/>");
    }
    cols.append("</cols>");
    return """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        %s
        <sheetData>
        %s
        </sheetData>
        </worksheet>
        """
        .formatted(cols, rows);
  }

  private static int addRow(
      StringBuilder out, int row, List<String> cells, boolean bold, Strings strings) {
    out.append("<row r=\"").append(row).append("\">");
    for (int i = 0; i < cells.size(); i++) {
      String value = cells.get(i) == null ? "" : cells.get(i);
      if (value.isBlank()) continue;
      String ref = column(i) + row;
      if (!bold && numeric(value)) {
        out.append("<c r=\"").append(ref).append("\"><v>").append(value).append("</v></c>");
      } else {
        out.append("<c r=\"")
            .append(ref)
            .append("\" t=\"s\"")
            .append(bold ? " s=\"1\"" : "")
            .append("><v>")
            .append(strings.use(value))
            .append("</v></c>");
      }
    }
    out.append("</row>");
    return row + 1;
  }

  private static boolean numeric(String value) {
    if (!value.matches("-?\\d+(\\.\\d+)?")) return false;
    if (value.length() > 1 && value.charAt(0) == '0' && value.charAt(1) != '.') return false;
    if (value.startsWith("-0") && !value.startsWith("-0.")) return false;
    return value.length() <= 15;
  }

  private static String column(int index) {
    StringBuilder out = new StringBuilder();
    int n = index;
    do {
      out.insert(0, (char) ('A' + n % 26));
      n = n / 26 - 1;
    } while (n >= 0);
    return out.toString();
  }

  private static String sheetName(String name, List<String> used) {
    String clean = name.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
    if (clean.isEmpty()) clean = "Sheet";
    if (clean.length() > 31) clean = clean.substring(0, 31);
    String candidate = clean;
    int n = 2;
    while (used.contains(candidate)) {
      String suffix = " " + n++;
      candidate = clean.substring(0, Math.min(clean.length(), 31 - suffix.length())) + suffix;
    }
    return candidate;
  }

  private static void put(ZipOutputStream zip, String name, String xml) throws java.io.IOException {
    zip.putNextEntry(new ZipEntry(name));
    zip.write(xml.getBytes(StandardCharsets.UTF_8));
    zip.closeEntry();
  }

  private static String contentTypes(int sheets) {
    StringBuilder out = new StringBuilder();
    out.append(
        """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
        <Default Extension="xml" ContentType="application/xml"/>
        <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
        <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
        <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
        """);
    for (int i = 1; i <= sheets; i++) {
      out.append(
          "<Override PartName=\"/xl/worksheets/sheet"
              + i
              + ".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
    }
    out.append("</Types>");
    return out.toString();
  }

  private static String rootRels() {
    return """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
        """;
  }

  private static String workbook(List<String> names) {
    StringBuilder sheets = new StringBuilder();
    for (int i = 0; i < names.size(); i++) {
      sheets
          .append("<sheet name=\"")
          .append(xml(names.get(i)))
          .append("\" sheetId=\"")
          .append(i + 1)
          .append("\" r:id=\"rId")
          .append(i + 1)
          .append("\"/>");
    }
    return """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
        <sheets>%s</sheets>
        </workbook>
        """
        .formatted(sheets);
  }

  private static String workbookRels(int sheets) {
    StringBuilder out = new StringBuilder();
    out.append(
        """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
        """);
    for (int i = 1; i <= sheets; i++) {
      out.append(
          "<Relationship Id=\"rId"
              + i
              + "\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet"
              + i
              + ".xml\"/>");
    }
    out.append(
        """
        <Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        <Relationship Id="rIdStrings" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
        </Relationships>
        """);
    return out.toString();
  }

  private static String styles() {
    return """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
        <fonts count="2">
        <font><sz val="11"/><color theme="1"/><name val="Calibri"/><family val="2"/></font>
        <font><b/><sz val="11"/><color theme="1"/><name val="Calibri"/><family val="2"/></font>
        </fonts>
        <fills count="2">
        <fill><patternFill patternType="none"/></fill>
        <fill><patternFill patternType="gray125"/></fill>
        </fills>
        <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
        <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
        <cellXfs count="2">
        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
        <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
        </cellXfs>
        <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
        </styleSheet>
        """;
  }

  private static String xml(String value) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == '&') out.append("&amp;");
      else if (c == '<') out.append("&lt;");
      else if (c == '>') out.append("&gt;");
      else if (c == '"') out.append("&quot;");
      else if (c == '\t' || c == '\n' || c == '\r' || c >= 32) out.append(c);
    }
    return out.toString();
  }

  private static final class Strings {
    private final List<String> values = new ArrayList<>();
    private final Map<String, Integer> index = new HashMap<>();
    private int uses;

    int use(String text) {
      uses += 1;
      Integer existing = index.get(text);
      if (existing != null) return existing;
      index.put(text, values.size());
      values.add(text);
      return values.size() - 1;
    }

    String xml() {
      StringBuilder out = new StringBuilder();
      out.append(
          "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"");
      out.append(uses).append("\" uniqueCount=\"").append(values.size()).append("\">");
      for (String value : values) {
        out.append("<si><t xml:space=\"preserve\">").append(ReportFiles.xml(value)).append("</t></si>");
      }
      out.append("</sst>");
      return out.toString();
    }
  }

  private static final class Pdf {
    private static final float PAGE_W = 842f;
    private static final float PAGE_H = 595f;
    private static final float LEFT = 36f;
    private static final float BOTTOM = 40f;

    private final String running;
    private final List<String> pages = new ArrayList<>();
    private StringBuilder current;
    private float y;
    private int pageNo;

    Pdf(String running) {
      this.running = running;
    }

    void begin(String title, String subtitle) {
      newPage();
      text(LEFT, y, 16, true, false, title);
      y -= 18;
      for (String line : wrap(subtitle, 120)) {
        text(LEFT, y, 9, false, true, line);
        y -= 12;
      }
      y -= 8;
    }

    void heading(String title) {
      ensure(34);
      y -= 6;
      text(LEFT, y, 13, true, false, title);
      y -= 16;
    }

    void line(String value) {
      ensure(16);
      text(LEFT, y, 9, false, false, value);
      y -= 14;
    }

    void table(Block block) {
      List<String> headers = block.headers();
      List<List<String>> rows =
          block.rows().isEmpty() ? List.of(List.of("No rows in this range.")) : block.rows();
      int columns = Math.max(headers.size(), rows.stream().mapToInt(List::size).max().orElse(1));
      if (columns == 0) return;
      float[] widths = widths(headers, rows, columns);
      if (block.title() != null && !block.title().isBlank()) {
        ensure(32);
        text(LEFT, y, 10, true, false, block.title());
        y -= 14;
      }
      if (!headers.isEmpty()) drawRow(headers, widths, true);
      for (List<String> row : rows) {
        if (y < BOTTOM + 14) {
          newPage();
          if (!headers.isEmpty()) drawRow(headers, widths, true);
        }
        drawRow(row, widths, false);
      }
      y -= 8;
    }

    private void drawRow(List<String> cells, float[] widths, boolean header) {
      float x = LEFT;
      float height = 13f;
      if (header) {
        current.append("0.93 0.90 0.84 rg\n");
        current
            .append(num(LEFT))
            .append(' ')
            .append(num(y - 3))
            .append(' ')
            .append(num(PAGE_W - LEFT - 36))
            .append(' ')
            .append(num(height))
            .append(" re f\n");
        current.append("0.09 0.08 0.07 rg\n");
      }
      for (int i = 0; i < widths.length; i++) {
        String value = i < cells.size() && cells.get(i) != null ? cells.get(i) : "";
        text(x + 2, y, 8, header, false, fit(value, widths[i] - 4, 8));
        x += widths[i];
      }
      current.append("0.09 0.08 0.07 rg\n");
      y -= height + 1;
    }

    private float[] widths(List<String> headers, List<List<String>> rows, int columns) {
      float usable = PAGE_W - LEFT - 36;
      float[] weight = new float[columns];
      for (int i = 0; i < columns; i++) {
        int len = i < headers.size() ? headers.get(i).length() : 4;
        int seen = 0;
        for (List<String> row : rows) {
          if (i < row.size() && row.get(i) != null) len = Math.max(len, Math.min(row.get(i).length(), 42));
          if (++seen == 12) break;
        }
        weight[i] = Math.max(6, len);
      }
      float sum = 0;
      for (float value : weight) sum += value;
      float[] widths = new float[columns];
      for (int i = 0; i < columns; i++) widths[i] = usable * weight[i] / sum;
      return widths;
    }

    private void ensure(float needed) {
      if (y - needed < BOTTOM) newPage();
    }

    private void newPage() {
      if (current != null) closePage();
      current = new StringBuilder();
      pageNo += 1;
      y = PAGE_H - 36;
      text(LEFT, 22, 8, false, true, running + "  ·  " + pageNo);
      y = PAGE_H - 48;
    }

    private void closePage() {
      pages.add(current.toString());
      current = null;
    }

    private void text(float x, float baseline, int size, boolean bold, boolean muted, String value) {
      if (muted) current.append("0.42 0.39 0.34 rg\n");
      current
          .append("BT /")
          .append(bold ? "F2" : "F1")
          .append(' ')
          .append(size)
          .append(" Tf ")
          .append(num(x))
          .append(' ')
          .append(num(baseline))
          .append(" Td (")
          .append(escape(value))
          .append(") Tj ET\n");
      if (muted) current.append("0.09 0.08 0.07 rg\n");
    }

    byte[] finish() {
      if (current != null) closePage();
      if (pages.isEmpty()) {
        newPage();
        line("Nothing to export.");
        closePage();
      }
      List<byte[]> contents = new ArrayList<>();
      for (String page : pages) contents.add(page.getBytes(StandardCharsets.ISO_8859_1));
      int count = pages.size();
      int[] contentId = new int[count];
      int[] pageId = new int[count];
      int next = 5;
      for (int i = 0; i < count; i++) {
        contentId[i] = next++;
        pageId[i] = next++;
      }
      int total = next;
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      List<Integer> offsets = new ArrayList<>();
      write(out, "%PDF-1.4\n");
      offsets.add(out.size());
      write(out, "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");
      StringBuilder kids = new StringBuilder();
      for (int id : pageId) kids.append(id).append(" 0 R ");
      offsets.add(out.size());
      write(
          out,
          "2 0 obj << /Type /Pages /Count "
              + count
              + " /Kids ["
              + kids
              + "] >> endobj\n");
      offsets.add(out.size());
      write(out, "3 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >> endobj\n");
      offsets.add(out.size());
      write(
          out,
          "4 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >> endobj\n");
      for (int i = 0; i < count; i++) {
        offsets.add(out.size());
        write(out, contentId[i] + " 0 obj << /Length " + contents.get(i).length + " >> stream\n");
        out.writeBytes(contents.get(i));
        write(out, "endstream endobj\n");
        offsets.add(out.size());
        write(
            out,
            pageId[i]
                + " 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents "
                + contentId[i]
                + " 0 R >> endobj\n");
      }
      int startxref = out.size();
      write(out, "xref\n0 " + total + "\n0000000000 65535 f \n");
      for (int offset : offsets) {
        write(out, String.format(Locale.US, "%010d 00000 n \n", offset));
      }
      write(out, "trailer << /Size " + total + " /Root 1 0 R >>\nstartxref\n" + startxref + "\n%%EOF");
      return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, String text) {
      out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static String num(float value) {
      return String.format(Locale.US, "%.2f", value);
    }

    private static String escape(String value) {
      if (value == null) return "";
      StringBuilder out = new StringBuilder();
      for (int i = 0; i < value.length(); i++) {
        char c = value.charAt(i);
        if (c == '\\' || c == '(' || c == ')') out.append('\\');
        if (c < 32 || c > 255) out.append('?');
        else out.append(c);
      }
      return out.toString();
    }

    private static String fit(String value, float width, int size) {
      int max = Math.max(1, (int) (width / (size * 0.48f)));
      if (value.length() <= max) return value;
      if (max < 4) return value.substring(0, max);
      return value.substring(0, max - 3) + "...";
    }

    private static List<String> wrap(String text, int width) {
      List<String> lines = new ArrayList<>();
      String rest = text == null ? "" : text;
      if (rest.isBlank()) return List.of("");
      while (rest.length() > width) {
        int cut = rest.lastIndexOf(' ', width);
        if (cut < 20) cut = width;
        lines.add(rest.substring(0, cut));
        rest = rest.substring(cut).trim();
      }
      lines.add(rest);
      return lines;
    }
  }
}
