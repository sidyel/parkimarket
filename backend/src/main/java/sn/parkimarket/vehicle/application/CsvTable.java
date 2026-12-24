package sn.parkimarket.vehicle.application;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lecture d'un fichier CSV d'Excel (F-PRO-16) : séparateur « ; » ou « , » reconnu sur la première ligne, UTF-8 ou
 * Windows-1252, guillemets doublés, retours à la ligne dans une cellule entre guillemets, ligne vide ignorée.
 */
final class CsvTable {

    /** Une ligne du fichier, avec son numéro (la première ligne, l'en-tête, est la ligne 1). */
    record Row(int line, List<String> cells) {}

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private final List<String> header;
    private final List<Row> rows;

    private CsvTable(List<String> header, List<Row> rows) {
        this.header = header;
        this.rows = rows;
    }

    List<String> header() {
        return header;
    }

    List<Row> rows() {
        return rows;
    }

    static CsvTable parse(byte[] content) {
        String text = decode(content);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        char delimiter = delimiter(text);
        List<Row> all = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        int line = 1;
        int rowLine = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    if (c == '\n') {
                        line++;
                    }
                    cell.append(c);
                }
            } else if (c == '"' && cell.isEmpty()) {
                quoted = true;
            } else if (c == delimiter) {
                cells.add(cell.toString().strip());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                cells.add(cell.toString().strip());
                cell.setLength(0);
                end(all, cells, rowLine);
                cells = new ArrayList<>();
                line++;
                rowLine = line;
            } else {
                cell.append(c);
            }
        }
        if (!cell.isEmpty() || !cells.isEmpty()) {
            cells.add(cell.toString().strip());
            end(all, cells, rowLine);
        }
        if (all.isEmpty()) {
            return new CsvTable(List.of(), List.of());
        }
        return new CsvTable(all.get(0).cells(), all.subList(1, all.size()));
    }

    private static void end(List<Row> all, List<String> cells, int line) {
        if (cells.stream().anyMatch(value -> !value.isEmpty())) {
            all.add(new Row(line, cells));
        }
    }

    /** UTF-8 s'il est valide, sinon Windows-1252 (Excel en français). */
    private static String decode(byte[] content) {
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString();
        } catch (CharacterCodingException ex) {
            return new String(content, WINDOWS_1252);
        }
    }

    private static char delimiter(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        return count(first, ';') >= count(first, ',') ? ';' : ',';
    }

    private static long count(String text, char c) {
        return text.chars().filter(value -> value == c).count();
    }

    /**
     * Une valeur écrite dans un fichier que l'on ouvre dans Excel : une cellule qui commence par {@code =}, {@code +},
     * {@code -}, {@code @}, une tabulation ou un retour chariot serait exécutée comme une formule. On la fait précéder
     * d'une apostrophe, et on entoure de guillemets ce qui en a besoin.
     */
    static String safe(String value, char delimiter) {
        String text = value == null ? "" : value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        boolean needsQuotes = text.indexOf(delimiter) >= 0
                || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0
                || text.indexOf('\r') >= 0;
        return needsQuotes ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }
}
