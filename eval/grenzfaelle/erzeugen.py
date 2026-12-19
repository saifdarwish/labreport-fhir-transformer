"""Erzeugt die synthetischen Grenzfaelle der Evaluation aus den synthetischen Testbefunden.

Jeder Grenzfall aendert genau eine Eigenschaft eines synthetischen Befunds, damit sein
Einfluss auf Abbildung und Validierung einzeln sichtbar wird. Alle Werte sind erfunden.
Aufruf: python eval/grenzfaelle/erzeugen.py
"""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(__file__).resolve().parent
LX = (ROOT / "labfhir-app/src/test/resources/lx/lx_bga_venoes_synthetisch.xml").read_text(encoding="utf-8")
MOLIS = (ROOT / "labfhir-app/src/test/resources/molis/molis_gemischt_synthetisch.xml").read_text(encoding="utf-8")


def element(xml, code):
    """Bereich des LX-Ergebnisses mit dem lokalen Analysecode."""
    i = xml.index(f"<analysis_code>{code}</analysis_code>")
    return xml.rindex("<element>", 0, i), xml.index("</element>", i)


def lx_element(xml, code, old, new):
    a, b = element(xml, code)
    part = xml[a:b]
    assert old in part, (code, old)
    return xml[:a] + part.replace(old, new) + xml[b:]


def block(xml, code):
    i = xml.index(f'id="{code}"')
    return xml.rindex("<Block", 0, i), xml.index("</Block>", i)


def molis_block(xml, code, old, new):
    a, b = block(xml, code)
    part = xml[a:b]
    assert old in part, (code, old)
    return xml[:a] + part.replace(old, new) + xml[b:]


def note(xml, text):
    """Ersetzt den Kopfkommentar, damit jede Datei ihren Grenzfall nennt."""
    return re.sub(r"<!--.*?-->", f"<!-- Synthetischer Grenzfall: {text} Alle Werte sind erfunden. -->", xml, count=1, flags=re.S)


cases = {}

x = re.sub(r"<(measure|result)_datetime>\d+</\1_datetime>", r"<\1_datetime></\1_datetime>", LX)
cases["lx_ohne_messzeit"] = note(x, "keine Mess- und Ergebniszeiten.")

x = re.sub(r"<collection_(date|hour)>\d+</collection_\1>", r"<collection_\1></collection_\1>", x)
cases["lx_ohne_zeiten"] = note(x, "weder Mess- noch Abnahmezeiten.")

x = LX.replace("<analysis_code>PHVABB</analysis_code>", "<analysis_code>XYZ01</analysis_code>")
x = lx_element(x, "XYZ01", "<test_code>PH_BGA</test_code>", "<test_code>XYZ_BGA</test_code>")
cases["lx_unbekannter_code"] = note(x, "lokaler Analysecode ohne Eintrag in der Code-Tabelle.")

a, b = element(LX, "LAKTVABB")
x = LX[:a] + re.sub(r"<unit>[^<]*</unit>", "<unit>Skt</unit>", re.sub(r"<unit_code>[^<]*</unit_code>", "<unit_code>Skt</unit_code>", LX[a:b])) + LX[b:]
cases["lx_unbekannte_einheit"] = note(x, "Einheit ohne UCUM-Entsprechung.")

a, b = element(LX, "THBV")
part = LX[a:b].replace("<result_numeric>12.9</result_numeric>", "<result_numeric></result_numeric>").replace("<text>12.9</text>", "<text>Messung angehalten</text>")
cases["lx_messung_angehalten"] = note(LX[:a] + part + LX[b:], "Messung angehalten, kein Wert.")

cases["lx_ohne_laborname"] = note(LX.replace("<name_report>Beispiel-Laboratorium</name_report>", "<name_report></name_report>"), "Labor ohne Namen.")

x = molis_block(MOLIS, "LDL", 'efmt="A"', 'efmt="T"')
x = molis_block(x, "LDL", ">90</Result>", ">siehe Kommentar</Result>")
x = molis_block(x, "LDL", 'res_type="N"', 'res_type="T"')
cases["molis_textergebnis"] = note(x, "Textergebnis statt Zahl.")

cases["molis_ohne_probennummer"] = note(re.sub(r"\s*<SampleId>\d+</SampleId>", "", MOLIS), "keine Probennummern an den Ergebnissen.")

cases["molis_unbekannte_einheit"] = note(molis_block(MOLIS, "ASAT", "<Unit>U/L</Unit>", "<Unit>Skt</Unit>"), "Einheit ohne UCUM-Entsprechung.")

mikro = """			<Section id="MIKROBIOLOGIE" code="60">
				<Group code="6010">
					<Block efmt="T" id="KULT">
						<Name>Kultur</Name>
						<Result validation="f">kein Wachstum</Result>
						<CDA nbint="601" mat="U" res_type="T" res_state="4" mat_name="Harn" />
						<RefNeu fmt="D"><p1 /><p2 /><p3 /><unit /></RefNeu>
					</Block>
				</Group>
			</Section>
		</Body>"""
cases["molis_fremder_fachbereich"] = note(MOLIS.replace("\t\t</Body>", mikro, 1), "Fachbereich ausserhalb des Umfangs (Mikrobiologie).")

cases["kaputt_abgeschnitten"] = LX[: len(LX) // 2]
cases["kaputt_fremdes_format"] = """<?xml version="1.0" encoding="UTF-8"?>
<!-- Synthetischer Grenzfall: Dokument in einem nicht unterstuetzten Format. -->
<ClinicalDocument xmlns="urn:hl7-org:v3"><title>Laborbefund</title></ClinicalDocument>
"""

for name, xml in cases.items():
    assert name.startswith("kaputt") or xml != LX and xml != MOLIS, name
    (OUT / f"{name}.xml").write_text(xml, encoding="utf-8", newline="\n")
print(f"{len(cases)} Grenzfaelle geschrieben nach {OUT}")
