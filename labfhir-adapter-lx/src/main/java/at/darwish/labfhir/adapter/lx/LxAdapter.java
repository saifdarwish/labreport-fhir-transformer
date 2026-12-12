package at.darwish.labfhir.adapter.lx;

import at.darwish.labfhir.core.adapter.SourceAdapter;
import at.darwish.labfhir.core.adapter.SourceFormatException;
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
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Adapter for the report XML of the new laboratory information system.
 *
 * <p>The format is vendor-specific and configured per laboratory; this adapter
 * covers the configuration of one installation only. The root element is
 * {@code report_order}; results are {@code element} nodes below
 * {@code lab_department_list}.</p>
 */
public class LxAdapter implements SourceAdapter {

    public static final String SOURCE_ID = "lx";

    /** Namespace prefix for identifiers created by this adapter. */
    static final String ID_NS = "urn:labfhir:lx:";

    /** Result status code used by the source for a completed measurement. */
    private static final String STATUS_MEASURED = "9";

    @Override
    public String sourceId() {
        return SOURCE_ID;
    }

    @Override
    public LabReport read(InputStream input) throws IOException, SourceFormatException {
        Document doc;
        try {
            doc = Xml.parse(input);
        } catch (SAXException e) {
            throw new SourceFormatException("Input is not well-formed XML", e);
        }
        Element root = doc.getDocumentElement();
        if (!"report_order".equals(root.getTagName())) {
            throw new SourceFormatException("Unexpected root element <" + root.getTagName()
                    + ">, expected <report_order>");
        }

        List<Specimen> specimens = readSpecimens(root);
        String singleSpecimenId = specimens.size() == 1 ? specimens.getFirst().identifier() : null;
        List<LabResult> results = readResults(root, singleSpecimenId);

        // Released by the laboratory only if a validation time is present anywhere;
        // point-of-care results are measured but not validated.
        boolean validated = hasElementValidation(root);

        return new LabReport(
                SOURCE_ID,
                readIdentifiers(root),
                Xml.text(root, "document_type"),
                reportStatus(results),
                validated,
                SourceTimes.compact(Xml.text(root, "receipt_datetime")),
                SourceTimes.compact(Xml.text(root, "report_datetime")),
                readPatient(root),
                readOrganization(Xml.child(root, "customer"), "customer_code", "name", "main_address"),
                readOrganization(Xml.child(root, "provider"), "provider_code", "name_report", "address"),
                specimens,
                results,
                notes(root));
    }

    private static List<Identifier> readIdentifiers(Element root) {
        List<Identifier> ids = new ArrayList<>();
        addIdentifier(ids, "order-id", Xml.text(root, "id"));
        addIdentifier(ids, "order-key", Xml.text(root, "order_key_display"));
        addIdentifier(ids, "barcode", Xml.text(root, "barcode"));
        return ids;
    }

    private static Patient readPatient(Element root) {
        Element p = Xml.child(root, "patient");
        List<Identifier> ids = new ArrayList<>();
        addIdentifier(ids, "his-patient-id", Xml.text(root, "his_patient_id"));
        addIdentifier(ids, "national-number", Xml.text(p, "national_number"));
        return new Patient(ids,
                Xml.text(p, "lastname"),
                Xml.text(p, "firstname"),
                gender(Xml.text(p, "gender")),
                SourceTimes.date(Xml.text(p, "birthdate")));
    }

    private static Organization readOrganization(Element org, String codeTag, String nameTag,
                                                 String addressTag) {
        if (org == null) {
            return null;
        }
        Element addr = Xml.child(org, addressTag);
        String street = Xml.text(addr, "street");
        if (street != null) {
            // some street fields carry additional lines; keep only the street itself
            street = street.split(",")[0].strip();
        }
        return new Organization(
                Xml.text(org, codeTag),
                Xml.text(org, nameTag),
                street,
                Xml.text(addr, "zip"),
                Xml.text(addr, "locality"),
                Xml.text(addr, "country"));
    }

    private static List<Specimen> readSpecimens(Element root) {
        List<Specimen> specimens = new ArrayList<>();
        Element list = Xml.child(root, "container_list");
        if (list == null) {
            return specimens;
        }
        for (Element c : Xml.descendants(list, "container")) {
            specimens.add(new Specimen(
                    Xml.text(c, "barcode"),
                    Xml.text(c, "spectype", "code"),
                    Xml.text(c, "spectype", "label"),
                    SourceTimes.dateAndTime(Xml.text(c, "collection_date"), Xml.text(c, "collection_hour"))));
        }
        return specimens;
    }

    private static List<LabResult> readResults(Element root, String specimenId) {
        List<LabResult> results = new ArrayList<>();
        Element departments = Xml.child(root, "lab_department_list");
        if (departments == null) {
            return results;
        }
        for (Element e : Xml.descendants(departments, "element")) {
            Element group = Xml.ancestor(e, "report_group");
            List<String> comments = new ArrayList<>();
            String comment = Xml.text(e, "comment", "text");
            if (comment != null) {
                comments.add(comment);
            }
            String unit = firstNonNull(Xml.text(e, "unit_code"), Xml.text(e, "unit"));
            boolean textual = "T".equals(Xml.text(e, "result_type"));

            ResultValue value = ResultValueParser.parse(
                    Xml.text(e, "result", "text"), Xml.text(e, "result_numeric"), unit, textual, comments);

            results.add(new LabResult(
                    Xml.text(e, "test", "test_code"),
                    Xml.text(e, "analysis_code"),
                    Xml.text(e, "analysis_properties", "MOLIS_INTERNE_NUMMER"),
                    Xml.text(e, "test_report", "report_name_text"),
                    Xml.text(group, "report_group_code"),
                    firstNonNull(Xml.text(group, "header_text", "text"), Xml.text(group, "label")),
                    value,
                    referenceRange(e, unit),
                    interpretation(Xml.text(e, "limit_indicator")),
                    resultStatus(Xml.text(e, "status")),
                    SourceTimes.compact(Xml.text(e, "measure_datetime")),
                    SourceTimes.compact(Xml.text(e, "result_datetime")),
                    specimenId,
                    comments,
                    accredited(Xml.text(e, "accreditation_marker"))));
        }
        return results;
    }

    private static ReferenceRange referenceRange(Element e, String unit) {
        Element ref = Xml.child(e, "reference");
        BigDecimal low = ResultValueParser.parseDecimal(Xml.text(ref, "lower_standard_value")).orElse(null);
        BigDecimal high = ResultValueParser.parseDecimal(Xml.text(ref, "upper_standard_value")).orElse(null);
        String text = Xml.text(e, "standard_value_text");
        Integer ageTo = null;
        if ("Y".equals(Xml.text(ref, "age_definition"))) {
            Integer end = parseInt(Xml.text(ref, "age_end_date"));
            ageTo = end != null && end < 150 ? end : null;
        }
        ReferenceRange range = new ReferenceRange(low, high, unit, text,
                genderOrNull(Xml.text(ref, "gender")), null, ageTo);
        return range.isEmpty() ? null : range;
    }

    private static boolean hasElementValidation(Element root) {
        for (Element v : Xml.descendants(root, "validation_datetime")) {
            if (!v.getTextContent().isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static ReportStatus reportStatus(List<LabResult> results) {
        if (results.isEmpty()) {
            return ReportStatus.REGISTERED;
        }
        boolean allFinal = results.stream().allMatch(r -> r.status() == ResultStatus.FINAL);
        return allFinal ? ReportStatus.FINAL : ReportStatus.PARTIAL;
    }

    /**
     * Maps the source result status. Only the code for a completed measurement is known
     * from the available data; everything else is reported as unknown and shows up in
     * the evaluation.
     */
    private static ResultStatus resultStatus(String code) {
        return STATUS_MEASURED.equals(code) ? ResultStatus.FINAL : ResultStatus.UNKNOWN;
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

    /** The source marks non-accredited methods with {@code #}. */
    private static Boolean accredited(String marker) {
        if (marker == null) {
            return null;
        }
        return !marker.contains("#");
    }

    private static Gender gender(String code) {
        Gender g = genderOrNull(code);
        return g == null ? Gender.UNKNOWN : g;
    }

    private static Gender genderOrNull(String code) {
        if (code == null) {
            return null;
        }
        return switch (code.strip().toUpperCase()) {
            case "M" -> Gender.MALE;
            case "F", "W" -> Gender.FEMALE;
            case "D", "X" -> Gender.OTHER;
            default -> Gender.UNKNOWN;
        };
    }

    private static List<String> notes(Element root) {
        List<String> notes = new ArrayList<>();
        String disclaimer = Xml.text(root, "disclaimer");
        if (disclaimer != null) {
            notes.add(disclaimer);
        }
        return notes;
    }

    private static void addIdentifier(List<Identifier> ids, String type, String value) {
        if (value != null) {
            ids.add(new Identifier(ID_NS + type, value));
        }
    }

    private static Integer parseInt(String s) {
        try {
            return s == null ? null : Integer.valueOf(s.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }
}
