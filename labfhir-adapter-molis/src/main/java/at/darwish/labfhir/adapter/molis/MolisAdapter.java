package at.darwish.labfhir.adapter.molis;

import at.darwish.labfhir.core.adapter.SourceAdapter;
import at.darwish.labfhir.core.adapter.SourceFormatException;
import at.darwish.labfhir.core.model.LabReport;

import java.io.InputStream;

/**
 * Adapter for the report XML of the previous laboratory information system.
 *
 * <p>The format is vendor-specific and layout-oriented; this adapter covers the
 * configuration of one installation only.</p>
 */
public class MolisAdapter implements SourceAdapter {

    public static final String SOURCE_ID = "molis";

    @Override
    public String sourceId() {
        return SOURCE_ID;
    }

    @Override
    public LabReport read(InputStream input) throws SourceFormatException {
        throw new SourceFormatException("MOLIS adapter not implemented yet");
    }
}
