package at.darwish.labfhir.app;

import at.darwish.labfhir.adapter.lx.LxAdapter;
import at.darwish.labfhir.adapter.molis.MolisAdapter;
import at.darwish.labfhir.core.adapter.SourceAdapter;
import at.darwish.labfhir.core.adapter.SourceFormatException;
import at.darwish.labfhir.core.fhir.BundleBuilder;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.terminology.CodeMapper;
import at.darwish.labfhir.core.terminology.SectionMapper;
import at.darwish.labfhir.core.terminology.SpecimenTypeMapper;
import at.darwish.labfhir.core.terminology.UnitMapper;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The common conversion pipeline used by the command line and the desktop interface:
 * detect the source format, read the report, build the bundle.
 */
public final class Transformer {

    /** Everything produced for one input file. */
    public record Result(String sourceId, String sourceText, LabReport report, BundleBuilder.Output output) {
    }

    private final UnitMapper units = UnitMapper.defaults();
    private final SpecimenTypeMapper specimenTypes = SpecimenTypeMapper.defaults();
    private final SectionMapper sections = SectionMapper.defaults();

    /**
     * Detects the source format from the root element of the document.
     *
     * @return {@code lx}, {@code molis} or empty if unknown
     */
    public static Optional<String> detectSource(byte[] content) {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try (InputStream in = new ByteArrayInputStream(content)) {
            XMLStreamReader r = f.createXMLStreamReader(in);
            while (r.hasNext()) {
                if (r.next() == XMLStreamConstants.START_ELEMENT) {
                    return switch (r.getLocalName()) {
                        case "report_order" -> Optional.of(LxAdapter.SOURCE_ID);
                        case "Report" -> Optional.of(MolisAdapter.SOURCE_ID);
                        default -> Optional.empty();
                    };
                }
            }
        } catch (XMLStreamException | IOException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    public static SourceAdapter adapter(String sourceId) {
        return switch (sourceId.toLowerCase()) {
            case LxAdapter.SOURCE_ID -> new LxAdapter();
            case MolisAdapter.SOURCE_ID -> new MolisAdapter();
            default -> throw new IllegalArgumentException("Unbekanntes Quellformat: " + sourceId);
        };
    }

    /**
     * Converts one file.
     *
     * @param input     the report file
     * @param sourceId  source format, or {@code null} to detect it
     * @param codeTable code table, or {@code null} for the table shipped with the adapter
     */
    public Result convert(Path input, String sourceId, Path codeTable) throws IOException, SourceFormatException {
        byte[] content = Files.readAllBytes(input);
        String source = sourceId != null ? sourceId
                : detectSource(content).orElseThrow(() -> new SourceFormatException(
                "Quellformat nicht erkannt (erwartet <report_order> oder <Report>)"));
        SourceAdapter adapter = adapter(source);
        LabReport report;
        try (InputStream in = new ByteArrayInputStream(content)) {
            report = adapter.read(in);
        }
        CodeMapper codes = codeTable != null
                ? new CodeMapper(Files.newInputStream(codeTable), codeTable.toString())
                : CodeMapper.fromResource("/" + adapter.sourceId() + "/codes-testkorpus.csv");
        BundleBuilder.Output out = new BundleBuilder(codes, units, specimenTypes, sections).build(report);
        return new Result(adapter.sourceId(), new String(content, java.nio.charset.StandardCharsets.UTF_8), report, out);
    }
}
