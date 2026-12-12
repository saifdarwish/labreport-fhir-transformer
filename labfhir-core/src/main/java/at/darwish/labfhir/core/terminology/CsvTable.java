package at.darwish.labfhir.core.terminology;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the semicolon-separated mapping tables. Lines starting with {@code #} are
 * comments; the first other line is the header.
 */
final class CsvTable {

    private CsvTable() {
    }

    static List<Map<String, String>> read(InputStream in, String name) {
        if (in == null) {
            throw new IllegalArgumentException("Mapping table not found: " + name);
        }
        List<Map<String, String>> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String[] header = null;
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] cells = line.split(";", -1);
                if (header == null) {
                    header = cells;
                    continue;
                }
                Map<String, String> row = new HashMap<>();
                for (int i = 0; i < header.length; i++) {
                    row.put(header[i].strip(), i < cells.length ? cells[i].strip() : "");
                }
                rows.add(row);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read mapping table " + name, e);
        }
        return rows;
    }

    static InputStream resource(String path) {
        return CsvTable.class.getResourceAsStream(path);
    }
}
