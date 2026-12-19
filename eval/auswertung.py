"""Wertet einen Lauf von eval/evaluation.sh aus und schreibt Kennzahlen als CSV und SVG.

Aufruf: python eval/auswertung.py AUSGABEORDNER

Ergebnisse im Unterordner auswertung/:
  z1_validierung.csv       Fehler und Warnungen je Befund und Messlauf
  z1_meldungen.csv         Validator-Meldungen nach Ursache gruppiert
  z1_stabilitaet.csv       Vergleich der beiden Laeufe mit Terminologieserver
  z2_elemente.csv          Abbildungsergebnis je Element und Quelle
  z3_terminologie.csv      Abdeckung der lokalen Codes und Einheiten je Quelle
  robustheit.csv           Befunde, die nicht umgewandelt werden konnten
  z1_warnungen_ursache.csv Warnungen nach grober Ursache
  z2_elemente.svg, z1_warnungen.svg
Nur Zaehlungen werden ausgegeben, keine Inhalte der Befunde.
"""
import csv
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

RUNS = ["offline", "tx", "tx-wiederholung"]
OUTCOMES = ["MAPPED", "LOSSY", "UNMAPPED", "DROPPED"]
LABEL = {"MAPPED": "vollständig", "LOSSY": "mit Verlust", "UNMAPPED": "nicht abgebildet", "DROPPED": "verworfen"}
ELEMENT_DE = {
    "ergebnis.code": "Ergebnis: Analysecode", "ergebnis.value": "Ergebnis: Wert", "ergebnis.unit": "Ergebnis: Einheit",
    "ergebnis.referenceRange": "Ergebnis: Referenzbereich", "ergebnis.interpretation": "Ergebnis: Bewertung",
    "ergebnis.effective": "Ergebnis: Zeitpunkt", "ergebnis.performer": "Ergebnis: Gerät und Person",
    "ergebnis.accreditation": "Ergebnis: Akkreditierung", "ergebnis.category": "Ergebnis: Kategorie",
    "ergebnis.result": "Ergebnis: leerer Platzhalter", "specimen.type": "Probe: Material", "specimen.collection": "Probe: Abnahmezeit",
    "patient.identifier": "Patient: Kennung", "laboratory.organization": "Labor", "laboratory.name": "Labor: Name",
    "requester.organization": "Einsender", "order.requested-tests": "Auftrag: Anforderungen",
    "report.attester": "Befund: Freigabe", "report.timestamps": "Befund: Zeitangaben", "report.note": "Befund: Hinweistexte",
}
FIXED_SCOPES = {"patient", "specimen", "order", "report", "laboratory", "requester", "performer"}


def read_csv(path):
    with open(path, encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f, delimiter=";"))


def write_csv(path, header, rows):
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter=";", lineterminator="\n")
        w.writerow(header)
        w.writerows(rows)


def source_of(log_path):
    m = re.search(r"Quellformat: (\w+)", log_path.read_text(encoding="utf-8", errors="replace"))
    return m.group(1) if m else "unbekannt"


def category(message):
    """Fasst Meldungen zusammen, die sich nur in Codes, Zahlen oder Pfaden unterscheiden."""
    m = re.sub(r"'[^']*'|\"[^\"]*\"|“[^”]*”", "'…'", message)
    m = re.sub(r"https?://\S+", "<url>", m)
    m = re.sub(r"urn:uuid:[0-9a-f-]+", "<uuid>", m)
    m = re.sub(r"\b\d[\d.,:-]*\b", "<n>", m)
    m = re.sub(r"\[[^\]]*\]", "[…]", m)
    return m.strip()[:160]


BROAD = [
    ("Vitalzeichen-Werteliste (GC-049)", lambda m: "Vital Signs" in m),
    ("lokales Codesystem der Quelle", lambda m: "urn:labfhir:" in m),
    ("ELGA-Ergänzung am Server unbekannt", lambda m: "elga-laborparameterergaenzung" in m),
    ("ohne Terminologiedienst nicht prüfbar", lambda m: "ohne Terminologiedienste" in m),
    ("mehrere passende Profile", lambda m: "mehrere übereinstimmende Profile" in m),
    ("UCUM-Annotation", lambda m: "annotations" in m),
    ("LOINC-Status DISCOURAGED", lambda m: "DISCOURAGED" in m),
]


def broad(message):
    for name, test in BROAD:
        if test(message):
            return name
    return "sonstige"


def files(base, run):
    """Alle Befunde eines Laufs: (Gruppe, Name, Ordner)."""
    for summary in sorted((base / run).glob("*/zusammenfassung.csv")):
        for row in read_csv(summary):
            yield summary.parent.name, row, summary.parent


def element_name(scope, item):
    return f"{scope}.{item}" if scope in FIXED_SCOPES else f"ergebnis.{item}"


def svg_stacked(path, title, rows, colors):
    """Waagrechtes gestapeltes Balkendiagramm; rows = [(Beschriftung, {Ergebnis: Anteil})]."""
    w, left, bar, gap, top = 760, 230, 20, 8, 46
    h = top + len(rows) * (bar + gap) + 60
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" font-family="Segoe UI, Arial, sans-serif">',
           f'<rect width="{w}" height="{h}" fill="#fff"/>',
           f'<text x="10" y="24" font-size="15" font-weight="600" fill="#222">{title}</text>']
    span = w - left - 20
    for i, (label, shares) in enumerate(rows):
        y = top + i * (bar + gap)
        out.append(f'<text x="{left - 8}" y="{y + 15}" font-size="12" text-anchor="end" fill="#333">{label}</text>')
        x = left
        for key, color in colors:
            v = shares.get(key, 0)
            if v <= 0:
                continue
            wd = span * v
            out.append(f'<rect x="{x:.1f}" y="{y}" width="{wd:.1f}" height="{bar}" fill="{color}"/>')
            if wd > 34:
                out.append(f'<text x="{x + wd / 2:.1f}" y="{y + 14}" font-size="11" text-anchor="middle" fill="#fff">{v * 100:.0f} %</text>')
            x += wd
    y = h - 26
    x = left
    for key, color in colors:
        out.append(f'<rect x="{x}" y="{y - 11}" width="12" height="12" fill="{color}"/>'
                   f'<text x="{x + 17}" y="{y}" font-size="12" fill="#333">{LABEL.get(key, key)}</text>')
        x += 140
    out.append("</svg>")
    path.write_text("\n".join(out), encoding="utf-8")


def svg_hbars(path, title, rows, series):
    """Waagrechtes gruppiertes Balkendiagramm; rows = [(Beschriftung, [Wert je Serie])]."""
    w, left, bar, top = 760, 270, 14, 46
    gh = bar * len(series) + 12
    h = top + len(rows) * gh + 50
    vmax = max([max(v) for _, v in rows] + [1])
    span = w - left - 70
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" font-family="Segoe UI, Arial, sans-serif">',
           f'<rect width="{w}" height="{h}" fill="#fff"/>',
           f'<text x="10" y="24" font-size="15" font-weight="600" fill="#222">{title}</text>']
    for i, (label, vals) in enumerate(rows):
        y = top + i * gh
        out.append(f'<text x="{left - 8}" y="{y + bar + 4}" font-size="12" text-anchor="end" fill="#333">{label}</text>')
        for j, ((name, color), v) in enumerate(zip(series, vals)):
            wd = span * v / vmax
            yy = y + j * bar
            out.append(f'<rect x="{left}" y="{yy}" width="{max(wd, 1):.1f}" height="{bar - 2}" fill="{color}"/>'
                       f'<text x="{left + wd + 5:.1f}" y="{yy + bar - 4}" font-size="11" fill="#333">{v}</text>')
    x = left
    for name, color in series:
        out.append(f'<rect x="{x}" y="{h - 26}" width="12" height="12" fill="{color}"/>'
                   f'<text x="{x + 17}" y="{h - 15}" font-size="12" fill="#333">{name}</text>')
        x += 210
    out.append("</svg>")
    path.write_text("\n".join(out), encoding="utf-8")


def main(base):
    res = base / "auswertung"
    res.mkdir(exist_ok=True)

    # Z1 Validierung je Befund und Lauf
    z1, robust = [], []
    per_run = defaultdict(dict)
    sources = {}
    for run in RUNS:
        for group, row, folder in files(base, run):
            name = row["datei"]
            log = folder / f"{name}.log"
            if row["exitcode"] not in ("0", "2"):
                if run == "offline":
                    msg = [l for l in log.read_text(encoding="utf-8", errors="replace").splitlines() if "nicht lesbar" in l]
                    robust.append([group, name, row["exitcode"], msg[0] if msg else ""])
                continue
            sources[(group, name)] = source_of(log)
            z1.append([run, group, name, sources[(group, name)], row["ergebnisse"], row["fehler"], row["warnungen"], row["sekunden"]])
            per_run[run][(group, name)] = (int(row["fehler"] or 0), int(row["warnungen"] or 0))
    write_csv(res / "z1_validierung.csv", ["lauf", "gruppe", "datei", "quelle", "ergebnisse", "fehler", "warnungen", "sekunden"], z1)
    write_csv(res / "robustheit.csv", ["gruppe", "datei", "exitcode", "meldung"], robust)

    # Z1 Meldungen nach Ursache
    cats = Counter()
    cat_files = defaultdict(set)
    broad_counts = Counter()
    for run in RUNS:
        for group, row, folder in files(base, run):
            f = folder / f"{row['datei']}.meldungen.csv"
            if not f.exists():
                continue
            for issue in read_csv(f):
                if issue["schweregrad"] == "information":
                    continue
                if issue["schweregrad"] == "warning":
                    broad_counts[(run, broad(issue["meldung"]))] += 1
                key = (run, issue["schweregrad"], category(issue["meldung"]))
                cats[key] += 1
                cat_files[key].add((group, row["datei"]))
    write_csv(res / "z1_meldungen.csv", ["lauf", "schweregrad", "ursache", "anzahl", "befunde"],
              [[*k, n, len(cat_files[k])] for k, n in sorted(cats.items(), key=lambda kv: (kv[0][0], kv[0][1], -kv[1]))])

    write_csv(res / "z1_warnungen_ursache.csv", ["ursache", *RUNS],
              [[n, *(broad_counts.get((r, n), 0) for r in RUNS)] for n in [b for b, _ in BROAD] + ["sonstige"]])

    # Z1 Stabilitaet der Laeufe mit Terminologieserver
    stab = []
    for key in sorted(per_run["tx"]):
        a, b = per_run["tx"][key], per_run["tx-wiederholung"].get(key)
        stab.append([*key, *a, *(b or ("", "")), "gleich" if a == b else "abweichend"])
    write_csv(res / "z1_stabilitaet.csv", ["gruppe", "datei", "fehler_tx", "warnungen_tx", "fehler_wdh", "warnungen_wdh", "vergleich"], stab)

    # Z2 Elemente und Z3 Terminologie, aus dem Lauf ohne Terminologieserver
    elements = defaultdict(Counter)
    codes = defaultdict(Counter)
    units = defaultdict(Counter)
    for group, row, folder in files(base, "offline"):
        f = folder / f"{row['datei']}.protokoll.csv"
        if not f.exists() or (group, row["datei"]) not in sources:
            continue
        src = sources[(group, row["datei"])]
        for e in read_csv(f):
            elements[(src, element_name(e["bereich"], e["element"]))][e["ergebnis"]] += 1
            if e["bereich"] not in FIXED_SCOPES and e["element"] == "code":
                codes[src][e["ergebnis"]] += 1
            if e["bereich"] not in FIXED_SCOPES and e["element"] == "unit":
                kind = "ohne Einheit" if "keine Einheit in der Quelle" in e["detail"] else e["ergebnis"]
                units[src][kind] += 1
    rows = []
    for (src, el), c in sorted(elements.items()):
        total = sum(c.values())
        rows.append([src, el, total, *(c.get(o, 0) for o in OUTCOMES)])
    write_csv(res / "z2_elemente.csv", ["quelle", "element", "gesamt", *[LABEL[o] for o in OUTCOMES]], rows)

    z3 = []
    for src in sorted(codes):
        c, u = codes[src], units[src]
        ct, ut = sum(c.values()), sum(u.values()) - u.get("ohne Einheit", 0)
        z3.append([src, "code", ct, c.get("MAPPED", 0), c.get("LOSSY", 0), c.get("UNMAPPED", 0),
                   f"{(c.get('MAPPED', 0) + c.get('LOSSY', 0)) / ct * 100:.1f}" if ct else ""])
        z3.append([src, "einheit", ut, u.get("MAPPED", 0), u.get("LOSSY", 0), u.get("UNMAPPED", 0),
                   f"{(u.get('MAPPED', 0) + u.get('LOSSY', 0)) / ut * 100:.1f}" if ut else ""])
    write_csv(res / "z3_terminologie.csv", ["quelle", "art", "gesamt", "aequivalent", "breiter_oder_verlust", "ohne_zuordnung", "abdeckung_prozent"], z3)

    # Grafiken
    colors = [("MAPPED", "#2E7D32"), ("LOSSY", "#E0A100"), ("UNMAPPED", "#C62828"), ("DROPPED", "#9E9E9E")]
    bars = []
    for src in sorted({s for s, _ in elements}):
        for (s, el), c in sorted(elements.items()):
            if s != src or sum(c.values()) < 3:
                continue
            t = sum(c.values())
            bars.append((f"{src.upper()} {ELEMENT_DE.get(el, el)}", {o: c.get(o, 0) / t for o in OUTCOMES}))
    svg_stacked(res / "z2_elemente.svg", "Abbildung je Element und Quelle (Anteil der Einträge)", bars, colors)

    names = [n for n in [b for b, _ in BROAD] + ["sonstige"] if broad_counts.get(("offline", n)) or broad_counts.get(("tx", n))]
    rows = []
    for n in names:
        rows.append((n, [broad_counts.get(("offline", n), 0), broad_counts.get(("tx", n), 0)]))
    svg_hbars(res / "z1_warnungen.svg", "Validator-Warnungen über alle Befunde nach Ursache", rows,
              [("ohne Terminologieserver", "#9E9E9E"), ("mit tx.fhir.org", "#2E6DB4")])
    print(f"Auswertung geschrieben: {res}")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
