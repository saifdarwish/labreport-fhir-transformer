package at.darwish.labfhir.core.fhir;

/**
 * Canonical URLs and fixed codes from the HL7 Europe Laboratory Report IG 2.1.0 and
 * the HL7 Europe Base IG 2.0.1.
 */
public final class EuLab {

    public static final String BUNDLE = "http://hl7.eu/fhir/laboratory/StructureDefinition/Bundle-eu-lab";
    public static final String COMPOSITION = "http://hl7.eu/fhir/laboratory/StructureDefinition/Composition-eu-lab";
    public static final String DIAGNOSTIC_REPORT = "http://hl7.eu/fhir/laboratory/StructureDefinition/DiagnosticReport-eu-lab";
    public static final String OBSERVATION = "http://hl7.eu/fhir/laboratory/StructureDefinition/Observation-resultslab-eu-lab";
    public static final String SPECIMEN = "http://hl7.eu/fhir/laboratory/StructureDefinition/Specimen-eu-lab";
    public static final String SERVICE_REQUEST = "http://hl7.eu/fhir/laboratory/StructureDefinition/ServiceRequest-eu-lab";
    public static final String PATIENT = "http://hl7.eu/fhir/base/StructureDefinition/patient-eu-core";
    public static final String ORGANIZATION = "http://hl7.eu/fhir/base/StructureDefinition/organization-eu-core";

    public static final String EXT_COMPOSITION_REPORT =
            "http://hl7.eu/fhir/extensions/StructureDefinition/composition-diagnosticReportReference";
    public static final String EXT_REPORT_COMPOSITION =
            "http://hl7.org/fhir/5.0/StructureDefinition/extension-DiagnosticReport.composition";

    public static final String LOINC = "http://loinc.org";
    public static final String SNOMED = "http://snomed.info/sct";
    public static final String UCUM = "http://unitsofmeasure.org";
    public static final String OBSERVATION_CATEGORY = "http://terminology.hl7.org/CodeSystem/observation-category";
    public static final String INTERPRETATION = "http://terminology.hl7.org/CodeSystem/v3-ObservationInterpretation";
    public static final String DATA_ABSENT_REASON = "http://terminology.hl7.org/CodeSystem/data-absent-reason";

    public static final String LAB_REPORT_CODE = "11502-2";
    public static final String LAB_REPORT_DISPLAY = "Laboratory report";
    public static final String LAB_STUDIES_CODE = "26436-6";
    public static final String LAB_STUDIES_DISPLAY = "Laboratory studies (set)";

    /** German LOINC displays (Austrian variant where available), used for documents in German. */
    public static final String LAB_REPORT_DISPLAY_DE = "Laborbefund";
    public static final String LAB_STUDIES_DISPLAY_DE = "Laboruntersuchungen";

    private EuLab() {
    }
}
