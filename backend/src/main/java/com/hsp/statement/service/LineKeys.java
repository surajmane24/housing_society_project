package com.hsp.statement.service;

import com.hsp.common.security.KeyedHasher;
import com.hsp.statement.reading.ReadRow;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * How a line is known again in a later file (D-4, BR-9): a keyed hash over bank account, date, amount, reference and text as they were read, before anything is cut. Equal
 * lines of one file are 1, 2, and so on (AC-4.2).
 */
@Component
class LineKeys {

    record Keyed(ReadRow row, String key, int occurrence) {}

    private final KeyedHasher hasher;

    LineKeys(KeyedHasher hasher) {
        this.hasher = hasher;
    }

    /** In the order of the file. */
    List<Keyed> of(UUID bankAccountId, List<ReadRow> moneyIn) {
        Map<String, Integer> seen = new HashMap<>();
        List<Keyed> out = new ArrayList<>(moneyIn.size());
        for (ReadRow r : moneyIn) {
            String key = hasher.hash("statement-line:" + String.join("\u001f", bankAccountId.toString(), r.date().toString(), r.moneyIn().setScale(2).toPlainString(), plain(r.reference()), plain(r.text())));
            out.add(new Keyed(r, key, seen.merge(key, 1, Integer::sum)));
        }
        return out;
    }

    private static String plain(String text) {
        return text == null ? "" : text.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }
}
