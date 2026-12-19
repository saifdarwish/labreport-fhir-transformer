package at.darwish.labfhir.core.fhir;

import at.darwish.labfhir.core.fhir.TransformationLog.Outcome;
import at.darwish.labfhir.core.model.AbsentReason;
import at.darwish.labfhir.core.model.Gender;
import at.darwish.labfhir.core.model.Interpretation;
import at.darwish.labfhir.core.model.LabReport;
import at.darwish.labfhir.core.model.LabResult;
import at.darwish.labfhir.core.model.ReferenceRange;
import at.darwish.labfhir.core.model.ReportStatus;
import at.darwish.labfhir.core.model.ResultStatus;
import at.darwish.labfhir.core.model.ResultValue;
import at.darwish.labfhir.core.terminology.CodeMapper;
import at.darwish.labfhir.core.terminology.Equivalence;
import at.darwish.labfhir.core.terminology.SectionMapper;
import at.darwish.labfhir.core.terminology.SpecimenTypeMapper;
import at.darwish.labfhir.core.terminology.UnitMapper;
import ca.uhn.fhir.model.api.TemporalPrecisionEnum;
import org.hl7.fhir.r4.model.Address;
import org.hl7.fhir.r4.model.Annotation;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Composition;
import org.hl7.fhir.r4.model.DateTimeType;
import org.hl7.fhir.r4.model.DateType;
import org.hl7.fhir.r4.model.DiagnosticReport;
import org.hl7.fhir.r4.model.DomainResource;
import org.hl7.fhir.r4.model.Enumerations;
import org.hl7.fhir.r4.model.HumanName;
import org.hl7.fhir.r4.model.InstantType;
import org.hl7.fhir.r4.model.Narrative;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Organization;
import org.hl7.fhir.r4.model.Patient;
import org.hl7.fhir.r4.model.Quantity;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.r4.model.Resource;
import org.hl7.fhir.r4.model.ServiceRequest;
import org.hl7.fhir.r4.model.SimpleQuantity;
import org.hl7.fhir.r4.model.Specimen;
import org.hl7.fhir.r4.model.StringType;
import org.hl7.fhir.utilities.xhtml.XhtmlNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TimeZone;
import java.util.UUID;

/**
 * Builds a FHIR document bundle following the HL7 Europe Laboratory Report IG from the
 * intermediate model, and logs every transfer decision.
 *
 * <p>Layout, as in the examples of the IG: Composition (sections per report group) and
 * DiagnosticReport reference each other through the extensions defined by the IG; the
 * report refers to all observations, the specimen and the service request.</p>
 */
public final class BundleBuilder {

    /** Bundle and log produced for one report. */
    public record Output(Bundle bundle, TransformationLog log) {
    }

    /** German reading of a data-absent-reason code, as shown in narrative and user interface. */
    public static String absentText(String code) {
        return switch (code == null ? "" : code) {
            case "error" -> "kein Wert (Messfehler)";
            case "not-performed" -> "kein Wert (nicht durchgeführt)";
            case "temp-unknown" -> "kein Wert (Ergebnis folgt)";
            default -> "kein Wert";
        };
    }

    /** LOINC codes covered by the vital signs profiles of FHIR R4 that can occur in lab reports. */
    private static final java.util.Set<String> VITAL_SIGN_CODES = java.util.Set.of(
            "8310-5", "8867-4", "9279-1", "2708-6", "59408-5", "29463-7", "8302-2", "39156-5", "85354-9");

    /** Language of generated documents; the reports are written in Austrian German. */
    public static final String DOCUMENT_LANGUAGE = "de-AT";

    private final CodeMapper codes;
    private final UnitMapper units;
    private final SpecimenTypeMapper specimenTypes;
    private final SectionMapper sections;

    public BundleBuilder(CodeMapper codes, UnitMapper units, SpecimenTypeMapper specimenTypes,
                         SectionMapper sections) {
        this.codes = Objects.requireNonNull(codes);
        this.units = Objects.requireNonNull(units);
        this.specimenTypes = Objects.requireNonNull(specimenTypes);
        this.sections = Objects.requireNonNull(sections);
    }

    public Output build(LabReport report) {
        return new Run(report).build();
    }

    /** State of one build; not shared between reports. */
    private final class Run {

        private final LabReport report;
        private final TransformationLog log = new TransformationLog();
        private final String ns;
        private final String seed;
        private final Bundle bundle = new Bundle();

        private Run(LabReport report) {
            this.report = report;
            this.ns = "urn:labfhir:" + report.sourceId() + ":";
            this.seed = report.sourceId() + ":" + (report.identifiers().isEmpty()
                    ? "" : report.identifiers().getFirst().value());
        }

        Output build() {
            Patient patient = patient();
            Organization laboratory = organization(report.laboratory(), "laboratory");
            Organization requester = organization(report.requester(), "requester");
            Map<String, Specimen> specimens = specimens(patient);
            ServiceRequest request = serviceRequest(patient, requester, specimens.values());

            Map<String, List<Observation>> byGroup = new LinkedHashMap<>();
            Map<String, String> groupNames = new LinkedHashMap<>();
            List<Observation> observations = new ArrayList<>();
            for (int i = 0; i < report.results().size(); i++) {
                LabResult r = report.results().get(i);
                Optional<Observation> obs = observation(r, i, patient, laboratory, specimens);
                if (obs.isPresent()) {
                    observations.add(obs.get());
                    String key = Objects.toString(r.groupCode(), "") + "|" + Objects.toString(r.groupName(), "");
                    byGroup.computeIfAbsent(key, k -> new ArrayList<>()).add(obs.get());
                    groupNames.putIfAbsent(key, r.groupName());
                }
            }

            DiagnosticReport diagnosticReport = diagnosticReport(patient, laboratory, request,
                    specimens.values(), observations);
            Composition composition = composition(patient, laboratory, diagnosticReport, byGroup, groupNames);
            link(composition, diagnosticReport);

            bundle.getMeta().addProfile(EuLab.BUNDLE);
            bundle.setLanguage(DOCUMENT_LANGUAGE);
            bundle.setType(Bundle.BundleType.DOCUMENT);
            bundle.setIdentifier(new org.hl7.fhir.r4.model.Identifier()
                    .setSystem(ns + "document").setValue(uuid("bundle").toString()));
            OffsetDateTime ts = report.issuedAt() != null ? report.issuedAt() : OffsetDateTime.now(ZoneId.of("UTC"));
            bundle.setTimestampElement(new InstantType(Date.from(ts.toInstant()),
                    TemporalPrecisionEnum.SECOND, TimeZone.getTimeZone(ts.getOffset())));

            add(composition);
            add(diagnosticReport);
            add(patient);
            add(laboratory);
            add(requester);
            add(request);
            specimens.values().forEach(this::add);
            observations.forEach(this::add);
            logReportLevel();
            return new Output(bundle, log);
        }

        // ---------------------------------------------------------------- patient

        private Patient patient() {
            Patient p = new Patient();
            p.setId(uuid("patient").toString());
            p.getMeta().addProfile(EuLab.PATIENT);
            var src = report.patient();
            boolean national = false;
            for (var id : src.identifiers()) {
                p.addIdentifier().setSystem(id.system()).setValue(id.value());
                national |= id.system().endsWith("national-number");
            }
            if (src.identifiers().isEmpty()) {
                log.add("patient", "identifier", Outcome.UNMAPPED, "keine Patientenkennung in der Quelle");
            } else {
                log.add("patient", "identifier", national ? Outcome.MAPPED : Outcome.LOSSY,
                        national ? "nationale Kennung vorhanden" : "nur lokale Kennungen, keine nationale Kennung");
            }
            HumanName name = p.addName();
            if (src.familyName() != null) {
                name.setFamily(src.familyName());
            }
            if (src.givenName() != null) {
                name.addGiven(src.givenName());
            }
            p.setGender(switch (src.gender()) {
                case MALE -> Enumerations.AdministrativeGender.MALE;
                case FEMALE -> Enumerations.AdministrativeGender.FEMALE;
                case OTHER -> Enumerations.AdministrativeGender.OTHER;
                case UNKNOWN -> Enumerations.AdministrativeGender.UNKNOWN;
            });
            if (src.birthDate() != null) {
                LocalDate b = src.birthDate();
                p.setBirthDateElement(new DateType(b.getYear(), b.getMonthValue() - 1, b.getDayOfMonth()));
            }
            text(p, "Patient: " + Objects.toString(src.givenName(), "") + " " + Objects.toString(src.familyName(), ""),
                    src.birthDate() != null ? "Geburtsdatum: " + src.birthDate() : null);
            return p;
        }

        // ---------------------------------------------------------------- organizations

        private Organization organization(at.darwish.labfhir.core.model.Organization src, String role) {
            Organization o = new Organization();
            o.setId(uuid("organization:" + role).toString());
            o.getMeta().addProfile(EuLab.ORGANIZATION);
            if (src == null) {
                o.setName("unbekannt");
                log.add(role, "organization", Outcome.UNMAPPED, "keine Angaben in der Quelle");
                text(o, "Organisation ohne Angaben in der Quelle");
                return o;
            }
            if (src.code() != null) {
                o.addIdentifier().setSystem(ns + "organization").setValue(src.code());
            }
            String name = src.name();
            if (name == null) {
                // the EU profile requires a name; the code is the only label the source offers
                name = src.code() != null ? src.code() : "unbekannt";
                log.add(role, "name", Outcome.LOSSY, "kein Name in der Quelle, Kürzel als Name verwendet: " + name);
            }
            o.setName(name);
            if (src.street() != null || src.city() != null) {
                Address a = o.addAddress();
                if (src.street() != null) {
                    a.addLine(src.street());
                }
                a.setPostalCode(src.postalCode()).setCity(src.city()).setCountry(src.country());
            }
            log.add(role, "organization", src.name() != null ? Outcome.MAPPED : Outcome.LOSSY, name);
            text(o, name, src.street() != null ? src.street() + ", " + Objects.toString(src.postalCode(), "")
                    + " " + Objects.toString(src.city(), "") : null);
            return o;
        }

        // ---------------------------------------------------------------- specimens

        private Map<String, Specimen> specimens(Patient patient) {
            Map<String, Specimen> result = new LinkedHashMap<>();
            int i = 0;
            for (var s : report.specimens()) {
                Specimen sp = new Specimen();
                sp.setId(uuid("specimen:" + i++).toString());
                sp.getMeta().addProfile(EuLab.SPECIMEN);
                if (s.identifier() != null) {
                    sp.addIdentifier().setSystem(ns + "specimen").setValue(s.identifier());
                }
                sp.setStatus(Specimen.SpecimenStatus.AVAILABLE);
                sp.setSubject(ref(patient));
                CodeableConcept type = new CodeableConcept().setText(s.localTypeText());
                var mapped = specimenTypes.lookup(s.localType());
                if (mapped.isPresent()) {
                    type.addCoding(new Coding(EuLab.SNOMED, mapped.get().snomed(), mapped.get().display()));
                    log.add("specimen", "type", Outcome.MAPPED, s.localType() + " -> " + mapped.get().snomed());
                } else {
                    log.add("specimen", "type", Outcome.UNMAPPED, "kein SNOMED-Code für " + s.localType());
                }
                type.addCoding(new Coding(ns + "specimen-type", s.localType(), s.localTypeText()));
                sp.setType(type);
                if (s.collectedAt() != null) {
                    sp.getCollection().setCollected(dateTime(s.collectedAt()));
                    log.add("specimen", "collection", Outcome.LOSSY, "Abnahmezeit ohne Zeitzone in der Quelle, Europe/Vienna angenommen");
                } else {
                    log.add("specimen", "collection", Outcome.UNMAPPED, "keine Abnahmezeit in der Quelle");
                }
                text(sp, "Probe: " + Objects.toString(s.localTypeText(), s.localType()),
                        s.identifier() != null ? "Kennung: " + s.identifier() : null,
                        s.collectedAt() != null ? "Abnahme: " + s.collectedAt().toLocalDateTime() : null);
                result.put(s.identifier() != null ? s.identifier() : "specimen-" + i, sp);
            }
            return result;
        }

        // ---------------------------------------------------------------- service request

        private ServiceRequest serviceRequest(Patient patient, Organization requester,
                                              Iterable<Specimen> specimens) {
            ServiceRequest sr = new ServiceRequest();
            sr.setId(uuid("service-request").toString());
            sr.getMeta().addProfile(EuLab.SERVICE_REQUEST);
            report.identifiers().forEach(id -> sr.addIdentifier().setSystem(id.system()).setValue(id.value()));
            sr.setStatus(ServiceRequest.ServiceRequestStatus.COMPLETED);
            sr.setIntent(ServiceRequest.ServiceRequestIntent.ORDER);
            sr.setCode(new CodeableConcept(new Coding(EuLab.LOINC, EuLab.LAB_STUDIES_CODE, EuLab.LAB_STUDIES_DISPLAY_DE)));
            sr.setSubject(ref(patient));
            sr.setRequester(ref(requester));
            specimens.forEach(s -> sr.addSpecimen(ref(s)));
            log.add("order", "requested-tests", Outcome.LOSSY,
                    "einzelne Anforderungen nicht in der Quelle, nur allgemeiner Auftrag");
            text(sr, "Laborauftrag" + (report.identifiers().isEmpty() ? "" : " " + report.identifiers().getFirst().value()));
            return sr;
        }

        // ---------------------------------------------------------------- observations

        private Optional<Observation> observation(LabResult r, int index, Patient patient,
                                                  Organization laboratory, Map<String, Specimen> specimens) {
            String scope = r.localCode() != null ? r.localCode() : "result-" + index;

            if (r.value() instanceof ResultValue.Absent a && a.reason() == AbsentReason.EMPTY) {
                log.add(scope, "result", Outcome.DROPPED, "leerer Platzhalter ohne Inhalt");
                return Optional.empty();
            }

            Observation o = new Observation();
            o.setId(uuid("observation:" + index).toString());
            o.getMeta().addProfile(EuLab.OBSERVATION);
            o.setStatus(observationStatus(r.status()));
            if (r.status() == ResultStatus.UNKNOWN) {
                log.add(scope, "status", Outcome.UNMAPPED, "Status der Quelle unbekannt");
            }
            o.addCategory(new CodeableConcept(new Coding(EuLab.OBSERVATION_CATEGORY, "laboratory", "Laboratory")));

            String material = material(r, specimens);
            Optional<CodeMapper.Mapping> mapping = codes.lookup(r.localVariantCode(), r.localCode(), material);
            o.setCode(code(r, scope, mapping));
            if (mapping.isPresent() && mapping.get().loinc() != null && VITAL_SIGN_CODES.contains(mapping.get().loinc())) {
                // FHIR core applies the vital signs profile to these LOINC codes automatically
                o.addCategory(new CodeableConcept(new Coding(EuLab.OBSERVATION_CATEGORY, "vital-signs", "Vital Signs")));
                log.add(scope, "category", Outcome.LOSSY,
                        "Messbedingung wird durch den LOINC-Code zum Vitalzeichen (Kernprofil der FHIR-Spezifikation)");
            }
            o.setSubject(ref(patient));
            OffsetDateTime collected = collectedAt(r);
            if (r.measuredAt() != null) {
                o.setEffective(dateTime(r.measuredAt()));
                log.add(scope, "effective", Outcome.MAPPED, "Messzeit");
            } else if (collected != null) {
                // the EU profile requires effective[x]; the collection time is the clinically relevant time
                o.setEffective(dateTime(collected));
                log.add(scope, "effective", Outcome.LOSSY, "keine Messzeit in der Quelle, Abnahmezeit der Probe verwendet");
            } else if (report.receivedAt() != null) {
                // last resort: the time the order arrived in the laboratory, which follows the collection
                o.setEffective(dateTime(report.receivedAt()));
                log.add(scope, "effective", Outcome.LOSSY,
                        "keine Mess- und keine Abnahmezeit in der Quelle, Eingangszeit im Labor verwendet");
            } else {
                log.add(scope, "effective", Outcome.UNMAPPED, "keine Messzeit und keine Abnahmezeit in der Quelle");
            }
            if (r.resultedAt() != null) {
                o.setIssued(Date.from(r.resultedAt().toInstant()));
            }
            o.addPerformer(ref(laboratory));
            log.add(scope, "performer", Outcome.LOSSY, "Messgerät und messende Person nicht übertragen, nur das Labor");

            String ucum = value(o, r, scope, mapping);
            referenceRange(o, r, scope, ucum);
            interpretation(o, r, scope);

            if (r.specimenId() != null && specimens.containsKey(r.specimenId())) {
                o.setSpecimen(ref(specimens.get(r.specimenId())));
            }
            for (String c : r.comments()) {
                o.addNote(new Annotation().setText(c));
            }
            if (Boolean.FALSE.equals(r.accredited())) {
                o.addNote(new Annotation().setText("Nicht akkreditiertes Verfahren"));
                log.add(scope, "accreditation", Outcome.LOSSY, "kein eigenes Element in FHIR, nur als Hinweistext");
            }
            text(o, Objects.toString(r.displayName(), scope) + ": " + displayValue(o),
                    o.hasReferenceRange() && o.getReferenceRangeFirstRep().hasText()
                            ? "Referenzbereich: " + o.getReferenceRangeFirstRep().getText() : null);
            return Optional.of(o);
        }

        private CodeableConcept code(LabResult r, String scope, Optional<CodeMapper.Mapping> mapping) {
            CodeableConcept cc = new CodeableConcept().setText(r.displayName());
            if (mapping.isPresent() && mapping.get().loinc() != null) {
                var m = mapping.get();
                cc.addCoding(new Coding(m.system(), m.loinc(), CodeMapper.display(m, true)));
                Outcome out = m.equivalence() == Equivalence.EQUIVALENT && m.isLoinc() ? Outcome.MAPPED : Outcome.LOSSY;
                String target = m.isLoinc() ? m.loinc() : m.loinc() + " (ELGA-Ergänzung, kein LOINC)";
                log.add(scope, "code", out, target + (m.comment().isEmpty() ? "" : " (" + m.comment() + ")"));
            } else {
                String why = mapping.map(CodeMapper.Mapping::comment).filter(c -> !c.isEmpty())
                        .orElse("kein LOINC-Mapping vorhanden");
                log.add(scope, "code", Outcome.UNMAPPED, why);
            }
            if (r.localCode() != null) {
                cc.addCoding(new Coding(ns + "test-code", r.localCode(), r.displayName()));
            }
            if (r.localVariantCode() != null) {
                cc.addCoding(new Coding(ns + "analysis-code", r.localVariantCode(), null));
            }
            return cc;
        }

        /** Sets the value and returns the UCUM code used, or {@code null}. */
        private String value(Observation o, LabResult r, String scope, Optional<CodeMapper.Mapping> mapping) {
            switch (r.value()) {
                case ResultValue.Quantity q -> {
                    Quantity fq = new Quantity();
                    fq.setValue(q.value());
                    if (q.comparator() != null) {
                        fq.setComparator(Quantity.QuantityComparator.fromCode(q.comparator()));
                        log.add(scope, "value", Outcome.LOSSY,
                                "Wert ausserhalb des Messbereichs, Grenze aus Kommentar abgeleitet");
                    } else {
                        log.add(scope, "value", Outcome.MAPPED, q.value().toPlainString());
                    }
                    String ucum = unit(fq, q.unit(), scope, mapping);
                    o.setValue(fq);
                    return ucum;
                }
                case ResultValue.Text t -> {
                    o.setValue(new StringType(t.text()));
                    log.add(scope, "value", Outcome.MAPPED, "Textergebnis");
                    return null;
                }
                case ResultValue.Absent a -> {
                    String code = switch (a.reason()) {
                        case ERROR -> "error";
                        case NOT_PERFORMED -> "not-performed";
                        case PENDING -> "temp-unknown";
                        case UNKNOWN, EMPTY -> "unknown";
                    };
                    CodeableConcept reason = new CodeableConcept(new Coding(EuLab.DATA_ABSENT_REASON, code, null));
                    if (isMeaningful(a.rawText())) {
                        reason.setText(a.rawText());
                    }
                    o.setDataAbsentReason(reason);
                    log.add(scope, "value", Outcome.LOSSY, "kein Wert (" + code + "), Quelle: " + a.rawText());
                    return null;
                }
            }
        }

        private String unit(Quantity fq, String localUnit, String scope, Optional<CodeMapper.Mapping> mapping) {
            if (localUnit != null) {
                fq.setUnit(localUnit);
                var m = units.lookup(localUnit);
                if (m.isPresent()) {
                    fq.setSystem(EuLab.UCUM).setCode(m.get().ucum());
                    log.add(scope, "unit", m.get().equivalence() == Equivalence.EQUIVALENT ? Outcome.MAPPED : Outcome.LOSSY,
                            localUnit + " -> " + m.get().ucum());
                    return m.get().ucum();
                }
                log.add(scope, "unit", Outcome.UNMAPPED, "keine UCUM-Entsprechung für " + localUnit);
                return null;
            }
            String fallback = mapping.map(CodeMapper.Mapping::defaultUcum).orElse(null);
            if (fallback != null) {
                fq.setSystem(EuLab.UCUM).setCode(fallback).setUnit(fallback);
                log.add(scope, "unit", Outcome.LOSSY, "keine Einheit in der Quelle, " + fallback + " gesetzt");
                return fallback;
            }
            log.add(scope, "unit", Outcome.UNMAPPED, "keine Einheit in der Quelle");
            return null;
        }

        private void referenceRange(Observation o, LabResult r, String scope, String ucum) {
            ReferenceRange rr = r.referenceRange();
            if (rr == null) {
                return;
            }
            var frr = o.addReferenceRange();
            if (rr.low() != null) {
                frr.setLow(rangeQuantity(rr.low(), rr.unit(), ucum));
            }
            if (rr.high() != null) {
                frr.setHigh(rangeQuantity(rr.high(), rr.unit(), ucum));
            }
            if (rr.text() != null) {
                frr.setText(rr.text());
            }
            if (rr.appliesToGender() != null && rr.appliesToGender() != Gender.UNKNOWN) {
                String g = rr.appliesToGender().name().toLowerCase(Locale.ROOT);
                frr.addAppliesTo(new CodeableConcept(new Coding("http://hl7.org/fhir/administrative-gender", g, null)));
            }
            if (rr.ageToYears() != null) {
                SimpleQuantity age = new SimpleQuantity();
                age.setValue(rr.ageToYears()).setSystem(EuLab.UCUM).setCode("a").setUnit("a");
                frr.getAge().setHigh(age);
            }
            log.add(scope, "referenceRange", Outcome.MAPPED,
                    rr.appliesToGender() != null ? "mit Geschlechtsbezug" : "ohne Angabe, für wen er gilt");
        }

        private SimpleQuantity rangeQuantity(BigDecimal v, String unit, String ucum) {
            SimpleQuantity q = new SimpleQuantity();
            q.setValue(v);
            if (unit != null) {
                q.setUnit(unit);
            }
            if (ucum != null) {
                q.setSystem(EuLab.UCUM).setCode(ucum);
            }
            return q;
        }

        /**
         * Uses the flag of the source. If it is missing but a comment states that the value
         * is outside the reference range, the direction is taken from the comment and the
         * derivation is logged as lossy.
         */
        private void interpretation(Observation o, LabResult r, String scope) {
            Interpretation flag = r.interpretation();
            boolean derived = false;
            if (flag == null) {
                for (String c : r.comments()) {
                    String lc = c.toLowerCase(Locale.ROOT);
                    if (lc.contains("oberhalb referenzbereich")) {
                        flag = Interpretation.H;
                    } else if (lc.contains("unterhalb referenzbereich")) {
                        flag = Interpretation.L;
                    }
                }
                derived = flag != null;
            }
            if (flag == null) {
                return;
            }
            o.addInterpretation(new CodeableConcept(new Coding(EuLab.INTERPRETATION, flag.name(), null)));
            log.add(scope, "interpretation", derived ? Outcome.LOSSY : Outcome.MAPPED,
                    derived ? "aus Kommentar abgeleitet, kein Flag in der Quelle" : flag.name());
        }

        // ---------------------------------------------------------------- report and composition

        private DiagnosticReport diagnosticReport(Patient patient, Organization laboratory, ServiceRequest request,
                                                  Iterable<Specimen> specimens, List<Observation> observations) {
            DiagnosticReport dr = new DiagnosticReport();
            dr.setId(uuid("diagnostic-report").toString());
            dr.getMeta().addProfile(EuLab.DIAGNOSTIC_REPORT);
            report.identifiers().forEach(id -> dr.addIdentifier().setSystem(id.system()).setValue(id.value()));
            dr.addBasedOn(ref(request));
            dr.setStatus(reportStatus(report.status()));
            dr.addCategory(new CodeableConcept(new Coding(EuLab.LOINC, EuLab.LAB_STUDIES_CODE, EuLab.LAB_STUDIES_DISPLAY_DE)));
            dr.setCode(new CodeableConcept(new Coding(EuLab.LOINC, EuLab.LAB_REPORT_CODE, EuLab.LAB_REPORT_DISPLAY_DE)));
            dr.setSubject(ref(patient));
            effective(observations).ifPresent(t -> dr.setEffective(dateTime(t)));
            if (report.issuedAt() != null) {
                dr.setIssued(Date.from(report.issuedAt().toInstant()));
            }
            dr.addPerformer(ref(laboratory));
            specimens.forEach(s -> dr.addSpecimen(ref(s)));
            observations.forEach(ob -> dr.addResult(ref(ob)));
            text(dr, "Laborbefund mit " + observations.size() + " Ergebnissen",
                    report.issuedAt() != null ? "Erstellt: " + report.issuedAt().toLocalDateTime() : null);
            return dr;
        }

        private Composition composition(Patient patient, Organization laboratory, DiagnosticReport dr,
                                        Map<String, List<Observation>> byGroup, Map<String, String> groupNames) {
            Composition c = new Composition();
            c.setId(uuid("composition").toString());
            c.getMeta().addProfile(EuLab.COMPOSITION);
            // The IG requires that the report and the composition share an identifier (dr-comp-identifier).
            if (!report.identifiers().isEmpty()) {
                var id = report.identifiers().getFirst();
                c.setIdentifier(new org.hl7.fhir.r4.model.Identifier().setSystem(id.system()).setValue(id.value()));
            } else {
                c.setIdentifier(new org.hl7.fhir.r4.model.Identifier().setSystem(ns + "composition")
                        .setValue(uuid("composition").toString()));
            }
            c.setStatus(report.status() == ReportStatus.FINAL
                    ? Composition.CompositionStatus.FINAL : Composition.CompositionStatus.PRELIMINARY);
            c.setType(new CodeableConcept(new Coding(EuLab.LOINC, EuLab.LAB_REPORT_CODE, EuLab.LAB_REPORT_DISPLAY_DE)));
            c.addCategory(new CodeableConcept(new Coding(EuLab.LOINC, EuLab.LAB_STUDIES_CODE, EuLab.LAB_STUDIES_DISPLAY_DE)));
            c.setSubject(ref(patient));
            OffsetDateTime date = report.issuedAt() != null ? report.issuedAt() : OffsetDateTime.now(ZoneId.of("UTC"));
            c.setDateElement(dateTime(date));
            c.addAuthor(ref(laboratory));
            c.setTitle(report.title() != null ? report.title() : "Laborbefund");
            c.setCustodian(ref(laboratory));
            if (report.labValidated()) {
                c.addAttester().setMode(Composition.CompositionAttestationMode.OFFICIAL).setParty(ref(laboratory));
            } else {
                log.add("report", "attester", Outcome.UNMAPPED,
                        "keine Freigabe durch das Labor (Messung ohne Validierung)");
            }
            for (var entry : byGroup.entrySet()) {
                String name = groupNames.get(entry.getKey());
                SectionMapper.Mapping code = sections.lookup(name);
                var section = c.addSection();
                section.setTitle(name != null ? name : code.displayDe());
                section.setCode(new CodeableConcept(new Coding(EuLab.LOINC, code.loinc(), code.displayDe())));
                section.setText(narrative(entry.getValue()));
                entry.getValue().forEach(o -> section.addEntry(ref(o)));
            }
            text(c, c.getTitle(), "Labor: " + Objects.toString(laboratory.getName(), ""),
                    report.labValidated() ? "vom Labor freigegeben" : "gemessen, nicht vom Labor freigegeben");
            return c;
        }

        private void link(Composition c, DiagnosticReport dr) {
            c.addExtension(EuLab.EXT_COMPOSITION_REPORT, ref(dr));
            dr.addExtension(EuLab.EXT_REPORT_COMPOSITION, ref(c));
        }

        private Narrative narrative(List<Observation> observations) {
            XhtmlNode div = new XhtmlNode(org.hl7.fhir.utilities.xhtml.NodeType.Element, "div");
            div.setAttribute("xmlns", "http://www.w3.org/1999/xhtml");
            div.setAttribute("lang", DOCUMENT_LANGUAGE);
            div.setAttribute("xml:lang", DOCUMENT_LANGUAGE);
            XhtmlNode table = div.table(null);
            XhtmlNode head = table.tr();
            head.th().tx("Untersuchung");
            head.th().tx("Ergebnis");
            head.th().tx("Referenzbereich");
            for (Observation o : observations) {
                XhtmlNode row = table.tr();
                row.td().tx(o.getCode().getText() != null ? o.getCode().getText() : "");
                row.td().tx(displayValue(o));
                row.td().tx(o.hasReferenceRange() && o.getReferenceRangeFirstRep().hasText()
                        ? o.getReferenceRangeFirstRep().getText() : "");
            }
            Narrative n = new Narrative();
            n.setStatus(Narrative.NarrativeStatus.GENERATED);
            n.setDiv(div);
            return n;
        }

        private String displayValue(Observation o) {
            if (o.hasValueQuantity()) {
                Quantity q = o.getValueQuantity();
                String cmp = q.hasComparator() ? q.getComparator().toCode() + " " : "";
                return cmp + decimalComma(q.getValue()) + (q.hasUnit() ? " " + q.getUnit() : "");
            }
            if (o.hasValueStringType()) {
                return o.getValueStringType().getValue();
            }
            if (o.hasDataAbsentReason()) {
                return absentText(o.getDataAbsentReason().getCodingFirstRep().getCode());
            }
            return "";
        }

        /** Source text that says something, not only placeholder characters such as dots or dashes. */
        private static boolean isMeaningful(String raw) {
            return raw != null && raw.chars().anyMatch(Character::isLetterOrDigit);
        }

        /** German decimal separator for the narrative (language de-AT). */
        private static String decimalComma(java.math.BigDecimal v) {
            return v.toPlainString().replace('.', ',');
        }

        private void logReportLevel() {
            for (String note : report.notes()) {
                log.add("report", "note", Outcome.DROPPED, "Hinweistext nicht übertragen: " + abbreviate(note));
            }
            log.add("report", "timestamps", Outcome.LOSSY, "Zeitangaben ohne Zeitzone, Europe/Vienna angenommen");
        }

        // ---------------------------------------------------------------- helpers

        private Optional<OffsetDateTime> effective(List<Observation> observations) {
            Optional<OffsetDateTime> collected = report.specimens().stream()
                    .map(at.darwish.labfhir.core.model.Specimen::collectedAt)
                    .filter(Objects::nonNull).min(Comparator.naturalOrder());
            if (collected.isPresent()) {
                return collected;
            }
            return report.results().stream().map(LabResult::measuredAt).filter(Objects::nonNull)
                    .min(Comparator.naturalOrder());
        }

        private OffsetDateTime collectedAt(LabResult r) {
            List<at.darwish.labfhir.core.model.Specimen> all = report.specimens();
            return all.stream()
                    .filter(s -> r.specimenId() == null ? all.size() == 1 : r.specimenId().equals(s.identifier()))
                    .map(at.darwish.labfhir.core.model.Specimen::collectedAt)
                    .filter(java.util.Objects::nonNull)
                    .findFirst().orElse(null);
        }

        private String material(LabResult r, Map<String, Specimen> specimens) {
            if (r.specimenId() == null) {
                return null;
            }
            return report.specimens().stream()
                    .filter(s -> r.specimenId().equals(s.identifier()))
                    .map(at.darwish.labfhir.core.model.Specimen::localType)
                    .findFirst().orElse(null);
        }

        /** Sets a short generated narrative, one paragraph per line (best practice dom-6). */
        private void text(DomainResource r, String... lines) {
            XhtmlNode div = new XhtmlNode(org.hl7.fhir.utilities.xhtml.NodeType.Element, "div");
            div.setAttribute("xmlns", "http://www.w3.org/1999/xhtml");
            div.setAttribute("lang", DOCUMENT_LANGUAGE);
            div.setAttribute("xml:lang", DOCUMENT_LANGUAGE);
            for (String line : lines) {
                if (line != null && !line.isBlank()) {
                    div.para().tx(line);
                }
            }
            Narrative n = new Narrative();
            n.setStatus(Narrative.NarrativeStatus.GENERATED);
            n.setDiv(div);
            r.setText(n);
        }

        private void add(Resource r) {
            r.setLanguage(DOCUMENT_LANGUAGE);
            bundle.addEntry().setFullUrl("urn:uuid:" + r.getIdElement().getIdPart()).setResource(r);
        }

        private Reference ref(Resource r) {
            return new Reference("urn:uuid:" + r.getIdElement().getIdPart());
        }

        private UUID uuid(String name) {
            return UUID.nameUUIDFromBytes((seed + ":" + name).getBytes(StandardCharsets.UTF_8));
        }
    }

    // -------------------------------------------------------------------- static mappings

    private static Observation.ObservationStatus observationStatus(ResultStatus s) {
        return switch (s) {
            case REGISTERED -> Observation.ObservationStatus.REGISTERED;
            case PRELIMINARY -> Observation.ObservationStatus.PRELIMINARY;
            case FINAL -> Observation.ObservationStatus.FINAL;
            case AMENDED -> Observation.ObservationStatus.AMENDED;
            case CORRECTED -> Observation.ObservationStatus.CORRECTED;
            case CANCELLED -> Observation.ObservationStatus.CANCELLED;
            case ENTERED_IN_ERROR -> Observation.ObservationStatus.ENTEREDINERROR;
            case UNKNOWN -> Observation.ObservationStatus.UNKNOWN;
        };
    }

    private static DiagnosticReport.DiagnosticReportStatus reportStatus(ReportStatus s) {
        return switch (s) {
            case REGISTERED -> DiagnosticReport.DiagnosticReportStatus.REGISTERED;
            case PARTIAL -> DiagnosticReport.DiagnosticReportStatus.PARTIAL;
            case PRELIMINARY -> DiagnosticReport.DiagnosticReportStatus.PRELIMINARY;
            case FINAL -> DiagnosticReport.DiagnosticReportStatus.FINAL;
            case AMENDED -> DiagnosticReport.DiagnosticReportStatus.AMENDED;
            case CORRECTED -> DiagnosticReport.DiagnosticReportStatus.CORRECTED;
            case CANCELLED -> DiagnosticReport.DiagnosticReportStatus.CANCELLED;
            case UNKNOWN -> DiagnosticReport.DiagnosticReportStatus.UNKNOWN;
        };
    }

    private static DateTimeType dateTime(OffsetDateTime t) {
        return new DateTimeType(Date.from(t.toInstant()), TemporalPrecisionEnum.SECOND,
                TimeZone.getTimeZone(t.getOffset()));
    }

    private static String abbreviate(String s) {
        return s.length() <= 60 ? s : s.substring(0, 57) + "...";
    }
}
