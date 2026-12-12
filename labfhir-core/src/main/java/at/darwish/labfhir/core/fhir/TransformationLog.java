package at.darwish.labfhir.core.fhir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Records, per source item, how it was carried into the FHIR bundle. This log is the
 * basis of the gap analysis: it shows what was transferred completely, what only with
 * loss and what not at all.
 */
public final class TransformationLog {

    /** Outcome of transferring one item. */
    public enum Outcome {
        /** Transferred without loss. */
        MAPPED,
        /** Transferred, but with loss of detail or with an assumption. */
        LOSSY,
        /** Could not be represented in the target. */
        UNMAPPED,
        /** Present in the source but intentionally not transferred. */
        DROPPED
    }

    /**
     * One log entry.
     *
     * @param scope   where the item belongs, e.g. "report", "patient" or the local test code
     * @param item    what was transferred, e.g. "code", "unit", "value"
     * @param outcome the outcome
     * @param detail  explanation
     */
    public record Entry(String scope, String item, Outcome outcome, String detail) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public void add(String scope, String item, Outcome outcome, String detail) {
        entries.add(new Entry(scope, item, outcome, detail));
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public Map<Outcome, Integer> countByOutcome() {
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        for (Outcome o : Outcome.values()) {
            counts.put(o, 0);
        }
        for (Entry e : entries) {
            counts.merge(e.outcome(), 1, Integer::sum);
        }
        return counts;
    }
}
