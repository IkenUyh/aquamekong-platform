package com.aquamekong.service.partner;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Tạo file CSV chuẩn RFC 4180 dùng dấu phẩy, kết thúc dòng CRLF và có UTF-8 BOM
 * ({@code EF BB BF}) ở đầu để Microsoft Excel và LibreOffice Calc hiển thị đúng tiếng Việt có dấu.
 */
public final class PartnerCsvWriter {

    static final byte[] UTF8_BOM = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private PartnerCsvWriter() {
    }

    public static byte[] write(List<String> headers, List<List<Object>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(UTF8_BOM);
        try (Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
            writeRow(writer, headers);
            for (List<Object> row : rows) {
                writeRow(writer, row);
            }
            writer.flush();
        } catch (IOException e) {
            throw new IllegalStateException("Không thể tạo nội dung CSV", e);
        }
        return out.toByteArray();
    }

    private static void writeRow(Writer writer, List<?> cells) throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(formatCell(cells.get(i)));
        }
        writer.write("\r\n");
    }

    static String formatCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        String text = value.toString();
        text = sanitizeFormula(text);
        if (needsQuoting(text)) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }

    private static String sanitizeFormula(String text) {
        if (text.isEmpty()) {
            return text;
        }
        char first = text.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + text;
        }
        return text;
    }

    private static boolean needsQuoting(String text) {
        return text.indexOf(',') >= 0
                || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
    }
}

