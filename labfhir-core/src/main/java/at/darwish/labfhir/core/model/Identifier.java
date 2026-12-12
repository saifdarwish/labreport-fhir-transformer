package at.darwish.labfhir.core.model;

import java.util.Objects;

/**
 * Business identifier with the namespace it belongs to.
 *
 * @param system namespace of the identifier, e.g. a URI defined by the adapter
 * @param value  the identifier itself
 */
public record Identifier(String system, String value) {

    public Identifier {
        Objects.requireNonNull(system, "system");
        Objects.requireNonNull(value, "value");
    }
}
