package at.darwish.labfhir.core.adapter;

import at.darwish.labfhir.core.model.LabReport;

import java.io.IOException;
import java.io.InputStream;

/**
 * Reads a laboratory report in a source-specific format and converts it into the
 * source-independent intermediate model.
 *
 * <p>Each implementation covers exactly one proprietary input format. Everything
 * downstream of this interface works on {@link LabReport} only.</p>
 */
public interface SourceAdapter {

    /**
     * Short, stable identifier of the source format, used in logs and reports.
     */
    String sourceId();

    /**
     * Parses one report document.
     *
     * @param input the raw document; the caller is responsible for closing it
     * @return the report in the intermediate model
     * @throws IOException if the input cannot be read
     * @throws SourceFormatException if the input is not a valid document of this format
     */
    LabReport read(InputStream input) throws IOException, SourceFormatException;
}
