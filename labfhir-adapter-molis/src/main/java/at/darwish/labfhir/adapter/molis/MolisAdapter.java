package at.darwish.labfhir.adapter.molis;

import at.darwish.labfhir.core.adapter.SourceAdapter;
import at.darwish.labfhir.core.adapter.SourceFormatException;
import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.Gender;
import at.darwish.labfhir.core.model.Identifier;
import at.darwish.labfhir.core.model.Interpretation;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.model.LabResult;
import at.darwish.labfhir.core.model.Organization;
import at.darwish.labfhir.core.model.Patient;
import at.darwish.labfhir.core.model.ReferenceRange;
import at.darwish.labfhir.core.model.ReportStatus;
import at.darwish.labfhir.core.model.ResultStatus;
import at.darwish.labfhir.core.model.ResultValue;
import at.darwish.labfhir.core.model.Specimen;
import at.darwish.labfhir.core.parse.ResultValueParser;
import at.darwish.labfhir.core.parse.SourceTimes;
import at.darwish.labfhir.core.parse.Xml;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adapter for the report XML of the previous laboratory information system.
 *
 * <p>The format is vendor-specific and layout-oriented; this adapter covers the
 * configuration of one installation only. The root element is {@code Report}. The
 * header holds order, requester, patient and the list of materials; the body holds
 * one {@code Section} per department with {@code Group} and {@code Block} elements,
 * one block per result. A report can mix several departments.</p>
 *
 * <p>The source has no measurement or collection time per result and no
 * identifier per header sample. Specimens are therefore built from the sample
 * numbers of the result blocks.</p>
 */
public class MolisAdapter implements SourceAdapter {

    public static final String SOURCE_ID = "molis";

    /** Namespace prefix for identifiers created by this adapter. */
    static final String ID_NS = "urn:labfhir:molis:";

    /** Result state of a result that is not available yet (shown as "folgt"). */
    private static final String STATE_PENDING = "0";

    /** Material code of computed values that have no sample of their own. */
    private static final String MATERIAL_COMPUTED = "0";

    /** Request status of a report released by the laboratory. */
    private static final String REQUEST_COMPLETE = "complete";

    /** Request status of a report that is not completely validated yet. */
    private static final String REQUEST_NOT_VALIDATED = "notvalidated";

    @Override
    public String sourceId() {
        return SOURCE_ID;
    }

    @Override
    public LabReport read(InputStream input) throws IOException, SourceFormatException {
        Element root;
        try {
            root = Xml.parse(input).getDocumentElement();
        } catch (SAXException e) {
            throw new SourceFormatException("Input is not well-formed XML", e);
        }
        if (!"Report".equals(root.getTagName())) {
            throw new SourceFormatException("Unexpected root element <" + root.getTagName()
                    + ">, expected <Report>");
        }
        Element data = Xml.child(root, "ReportData");
        Element header = Xml.child(data, "Header");
        Element body = Xml.child(data, "Body");
        if (header == null || body == null) {
            throw new SourceFormatException("Report without <Header> or <Body>");
        }
        Element request = Xml.child(header, "Request");
        String requestStatus = request != null ? request.getAttribute("status") : "";

        Map<String, Specimen> specimens = new LinkedHashMap<>();
        List<LabResult> results = readResults(body, requestStatus, specimens);

        return new LabReport(
                SOURCE_ID,
                readIdentifiers(root, request),
                attribute(Xml.path(data, "SpecialData", "AKHSpecific", "BefundTyp"), "name"),
                reportStatus(results),
                REQUEST_COMPLETE.equals(requestStatus),
                time(Xml.child(request, "Reception")),
                time(Xml.child(request, "Generation")),
                readPatient(Xml.child(header, "Patient")),
                readOrganization(Xml.child(header, "Requestor")),
                readOrganization(Xml.child(header, "Sender")),
                List.copyOf(specimens.values()),
                results,
                notes(data));
    }

    private static List<Identifier> readIdentifiers(Element root, Element request) {
        List<Identifier> ids = new ArrayList<>();
        addIdentifier(ids, "order-id", Xml.text(request, "ID"));
        addIdentifier(ids, "order-key", blankToNull(root.getAttribute("documentKey")));
        return ids;
    }

    private static Patient readPatient(Element p) {
        List<Identifier> ids = new ArrayList<>();
        addIdentifier(ids, "patient-id", Xml.text(p, "ID"));
        return new Patient(ids,
                Xml.text(p, "FamilyName"),
                Xml.text(p, "GivenName"),
                gender(attribute(Xml.child(p, "Gender"), "code")),
                SourceTimes.date(Xml.text(p, "DOB")));
    }

    private static Organization readOrganization(Element org) {
        if (org == null) {
            return null;
        }
        return new Organization(
                Xml.text(org, "Code"),
                Xml.text(org, "Name"),
                Xml.text(org, "Address"),
                Xml.text(org, "Zip"),
                Xml.text(org, "City"),
                Xml.text(org, "Country"));
    }

    private static List<LabResult> readResults(Element body, String requestStatus,
                                               Map<String, Specimen> specimens) {
        // first pass: specimens from the sample numbers, so that results without a
        // sample number can be linked regardless of their position
        for (Element block : Xml.descendants(body, "Block")) {
            Element cda = Xml.child(block, "CDA");
            String sampleId = Xml.text(block, "SampleId");
            if (sampleId != null) {
                specimens.computeIfAbsent(sampleId, id -> new Specimen(id, attribute(cda, "mat"),
                        attribute(cda, "mat_name"), null));
            }
        }
        List<LabResult> results = new ArrayList<>();
        for (Element section : Xml.children(body, "Section")) {
            String sectionId = blankToNull(section.getAttribute("id"));
            for (Element block : Xml.descendants(section, "Block")) {
                results.add(readResult(block, sectionId, requestStatus, specimens));
            }
        }
        return results;
    }

    private static LabResult readResult(Element block, String sectionId, String requestStatus,
                                        Map<String, Specimen> specimens) {
        Element cda = Xml.child(block, "CDA");
        Element result = Xml.child(block, "Result");
        String state = attribute(cda, "res_state");
        String unit = Xml.text(block, "Unit");

        List<String> comments = new ArrayList<>();
        for (Element c : Xml.children(block, "Comment")) {
            String t = Xml.flatText(c).strip();
            if (!t.isEmpty()) {
                comments.add(t);
            }
        }
        String reported = Xml.text(block, "Result");
        ResultValue value = STATE_PENDING.equals(state)
                ? new ResultValue.Absent(AbsentReason.PENDING, reported)
                : ResultValueParser.parse(reported, null, unit,
                        !"N".equals(attribute(cda, "res_type")), comments);

        return new LabResult(
                block.getAttribute("id"),
                null,
                attribute(cda, "nbint"),
                displayName(Xml.child(block, "Name")),
                sectionId,
                sectionId,
                value,
                referenceRange(block, unit),
                interpretation(attribute(result, "pathologyflag")),
                resultStatus(state, requestStatus),
                null,
                null,
                specimen(block, cda, specimens),
                comments,
                hasAccreditationMarker(Xml.child(block, "Name")) ? Boolean.FALSE : null);
    }

    /**
     * Links the result to a specimen. The sample number is the order number with a
     * two-digit suffix; the material comes from the result. Results without a sample
     * number are linked to the only specimen of the same material, if there is exactly
     * one; computed values (material 0) stay without specimen.
     */
    private static String specimen(Element block, Element cda, Map<String, Specimen> specimens) {
        String material = attribute(cda, "mat");
        String sampleId = Xml.text(block, "SampleId");
        if (sampleId != null) {
            return sampleId;
        }
        if (material == null || MATERIAL_COMPUTED.equals(material)) {
            return null;
        }
        List<String> same = specimens.values().stream()
                .filter(s -> material.equals(s.localType()))
                .map(Specimen::identifier)
                .toList();
        return same.size() == 1 ? same.getFirst() : null;
    }

    /** The printed name without the accreditation markers. */
    private static String displayName(Element name) {
        if (name == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (Node n = name.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
                sb.append(n.getNodeValue());
            }
        }
        String t = sb.toString().replace("#", "").replaceAll("\\s+", " ").strip();
        return t.isEmpty() ? null : t;
    }

    /**
     * The report legend explains two markers after the analysis name: {@code #} for a
     * method that is not accredited and a bold section sign for a method that is
     * temporarily outside the accreditation. Both mean "not accredited" here. Without
     * a marker the accreditation is left open.
     */
    private static boolean hasAccreditationMarker(Element name) {
        if (name == null) {
            return false;
        }
        String all = Xml.flatText(name);
        return all.contains("#") || all.contains("§");
    }

    /**
     * Reference range: the structured limits ({@code RefNeu}) and the printed text.
     * The structured form is {@code low - high}, {@code < high} or {@code > low}.
     */
    private static ReferenceRange referenceRange(Element block, String unit) {
        Element ref = Xml.child(block, "RefNeu");
        BigDecimal low = null;
        BigDecimal high = null;
        if (ref != null) {
            String op = Xml.text(ref, "p2");
            BigDecimal p1 = ResultValueParser.parseDecimal(Xml.text(ref, "p1")).orElse(null);
            BigDecimal p3 = ResultValueParser.parseDecimal(Xml.text(ref, "p3")).orElse(null);
            if ("-".equals(op)) {
                low = p1;
                high = p3;
            } else if ("<".equals(op)) {
                high = p3;
            } else if (">".equals(op)) {
                low = p3;
            }
        }
        Element printed = Xml.child(block, "ReferenceRange");
        String text = printed != null ? blankToNull(Xml.flatText(printed).strip()) : null;
        ReferenceRange range = new ReferenceRange(low, high, unit, text, null, null, null);
        return range.isEmpty() ? null : range;
    }

    /**
     * Maps the result state. Observed in the data: {@code 0} for results that are
     * still pending, {@code 4} and {@code 5} for results with a value. A value counts
     * as final only if the whole report is released; in a report that is not
     * validated yet it is preliminary.
     */
    private static ResultStatus resultStatus(String state, String requestStatus) {
        if (STATE_PENDING.equals(state)) {
            return ResultStatus.REGISTERED;
        }
        if ("4".equals(state) || "5".equals(state)) {
            return REQUEST_NOT_VALIDATED.equals(requestStatus) ? ResultStatus.PRELIMINARY : ResultStatus.FINAL;
        }
        return ResultStatus.UNKNOWN;
    }

    private static ReportStatus reportStatus(List<LabResult> results) {
        if (results.isEmpty()) {
            return ReportStatus.REGISTERED;
        }
        if (results.stream().allMatch(r -> r.status() == ResultStatus.FINAL)) {
            return ReportStatus.FINAL;
        }
        if (results.stream().allMatch(r -> r.status() == ResultStatus.PRELIMINARY)) {
            return ReportStatus.PRELIMINARY;
        }
        return ReportStatus.PARTIAL;
    }

    private static Interpretation interpretation(String flag) {
        if (flag == null) {
            return null;
        }
        return switch (flag.strip().toUpperCase()) {
            case "N" -> Interpretation.N;
            case "L" -> Interpretation.L;
            case "H" -> Interpretation.H;
            case "LL" -> Interpretation.LL;
            case "HH" -> Interpretation.HH;
            default -> Interpretation.A;
        };
    }

    private static Gender gender(String code) {
        if (code == null) {
            return Gender.UNKNOWN;
        }
        return switch (code.strip().toUpperCase()) {
            case "M" -> Gender.MALE;
            case "F", "W" -> Gender.FEMALE;
            case "D", "X" -> Gender.OTHER;
            default -> Gender.UNKNOWN;
        };
    }

    private static List<String> notes(Element data) {
        List<String> notes = new ArrayList<>();
        String validation = Xml.text(data, "SpecialData", "AKHSpecific", "ValidationText");
        if (validation != null) {
            notes.add(validation);
        }
        String disclaimer = Xml.text(data, "Xtratxt", "Disclaimer");
        if (disclaimer != null) {
            notes.add(disclaimer);
        }
        return notes;
    }

    private static java.time.OffsetDateTime time(Element e) {
        return e == null ? null : SourceTimes.dateAndTime(attribute(e, "date"), attribute(e, "time"));
    }

    private static String attribute(Element e, String name) {
        return e == null ? null : blankToNull(e.getAttribute(name));
    }

    private static void addIdentifier(List<Identifier> ids, String type, String value) {
        if (value != null) {
            ids.add(new Identifier(ID_NS + type, value));
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
