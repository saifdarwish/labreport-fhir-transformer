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
import at.darwish.labfhir.core.parse.Xml;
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
 * {@code report_order}. Two layouts occur:</p>
 * <ul>
 *   <li>nested: results are {@code element} nodes below {@code lab_department_list},
 *       grouped by department, report group and subgroup;</li>
 *   <li>flat: results are {@code item} nodes below {@code report_element_list} with
 *       {@code _type = RESULT}; groups are marked by preceding header items.</li>
 * </ul>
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
        List<String> skipped = new ArrayList<>();
        List<LabResult> results = readResults(root, singleSpecimenId, skipped);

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
                notes(root, skipped));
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
        String street;
        String zip;
        String city;
        String country;
        if (addr != null) {
            street = Xml.text(addr, "street");
            zip = Xml.text(addr, "zip");
            city = Xml.text(addr, "locality");
            country = Xml.text(addr, "country");
        } else {
            // older output: address fields directly in the organisation element
            street = Xml.text(org, "Address");
            zip = Xml.text(org, "Zip");
            city = Xml.text(org, "City");
            country = Xml.text(org, "Country");
        }
        if (street != null) {
            // some street fields carry additional lines; keep only the street itself
            street = street.split(",")[0].strip();
        }
        return new Organization(
                firstNonNull(Xml.text(org, codeTag), Xml.text(org, "Code")),
                firstNonNull(Xml.text(org, nameTag), firstNonNull(Xml.text(org, "name"), Xml.text(org, "Name"))),
                street,
                zip,
                city,
                country);
    }

    private static List<Specimen> readSpecimens(Element root) {
        List<Specimen> specimens = new ArrayList<>();
        Element list = Xml.child(root, "container_list");
        if (list == null) {
            return specimens;
        }
        List<Element> containers = Xml.children(list, "container");
        if (containers.isEmpty()) {
            containers = Xml.children(list, "item");
        }
        for (Element c : containers) {
            specimens.add(new Specimen(
                    Xml.text(c, "barcode"),
                    Xml.text(c, "spectype", "code"),
                    Xml.text(c, "spectype", "label"),
                    SourceTimes.dateAndTime(Xml.text(c, "collection_date"), Xml.text(c, "collection_hour"))));
        }
        return specimens;
    }

    private static List<LabResult> readResults(Element root, String specimenId, List<String> skipped) {
        List<LabResult> results = new ArrayList<>();
        Element nested = Xml.child(root, "lab_department_list");
        if (nested != null) {
            for (Element e : Xml.descendants(nested, "element")) {
                Element group = Xml.ancestor(e, "report_group");
                addResult(results, skipped, e, Xml.text(group, "report_group_code"),
                        firstNonNull(Xml.text(group, "header_text", "text"), Xml.text(group, "label")), specimenId);
            }
            return results;
        }
        Element flat = Xml.child(root, "report_element_list");
        if (flat != null) {
            String groupCode = null;
            String groupName = null;
            for (Element item : Xml.children(flat, "item")) {
                String type = Xml.text(item, "_type");
                if ("REPORT_GROUP_HEADER".equals(type)) {
                    groupCode = Xml.text(item, "report_group_code");
                    groupName = firstNonNull(Xml.text(item, "text"), Xml.text(item, "label"));
                } else if ("RESULT".equals(type)) {
                    addResult(results, skipped, item, groupCode, groupName, specimenId);
                }
            }
        }
        return results;
    }

    /** Test codes that carry administrative data instead of a result (also any code ending in _ADM). */
    private static final java.util.Set<String> ADMINISTRATIVE_CODES = java.util.Set.of("POCT_USER");

    private static void addResult(List<LabResult> results, List<String> skipped, Element e,
                                  String groupCode, String groupName, String specimenId) {
        String testCode = Xml.text(e, "test", "test_code");
        if (testCode != null && (ADMINISTRATIVE_CODES.contains(testCode) || testCode.endsWith("_ADM"))) {
            skipped.add(testCode);
            return;
        }
        List<String> comments = new ArrayList<>();
        String comment = Xml.text(e, "comment", "text");
        if (comment != null) {
            // LX joins several remarks of one result with a semicolon
            for (String part : comment.split(";")) {
                if (!part.isBlank()) {
                    comments.add(part.strip());
                }
            }
        }
        String unit = firstNonNull(Xml.text(e, "unit_code"), Xml.text(e, "unit"));
        boolean textual = "T".equals(Xml.text(e, "result_type"));

        ResultValue value = ResultValueParser.parse(
                reportedValue(e), Xml.text(e, "result_numeric"), unit, textual, comments);

        results.add(new LabResult(
                testCode,
                Xml.text(e, "analysis_code"),
                Xml.text(e, "analysis_properties", "MOLIS_INTERNE_NUMMER"),
                Xml.text(e, "test_report", "report_name_text"),
                groupCode,
                groupName,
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

    /** The printed value: {@code result/text} in the nested layout, {@code result} itself in the flat one. */
    private static String reportedValue(Element e) {
        String nested = Xml.text(e, "result", "text");
        if (nested != null) {
            return nested;
        }
        Element result = Xml.child(e, "result");
        return result != null && Xml.children(result, "text").isEmpty() ? Xml.text(e, "result") : null;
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

    private static List<String> notes(Element root, List<String> skipped) {
        List<String> notes = new ArrayList<>();
        for (String code : skipped) {
            notes.add("Administrativer Eintrag nicht als Ergebnis übernommen: " + code);
        }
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
