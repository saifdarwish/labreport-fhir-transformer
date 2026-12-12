package at.darwish.labfhir.adapter.lx;

import at.darwish.labfhir.core.adapter.SourceAdapter;
import at.darwish.labfhir.core.adapter.SourceFormatException;
import at.darwish.labfhir.core.model.LabReport;

import java.io.InputStream;

/**
 * Adapter for the report XML of the new laboratory information system.
 *
 * <p>The format is vendor-specific and configured per laboratory; this adapter
 * covers the configuration of one installation only.</p>
 */
public class LxAdapter implements SourceAdapter {

    public static final String SOURCE_ID = "lx";

    @Override
    public String sourceId() {
        return SOURCE_ID;
    }

    @Override
    public LabReport read(InputStream input) throws SourceFormatException {
        throw new SourceFormatException("LX adapter not implemented yet");
    }
}
