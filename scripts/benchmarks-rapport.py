#!/usr/bin/env python3
"""Agrège les rapports JUnit de benchmarks (dictée, métronome, MusicXML/MXL, clavier) en JSON et tableau."""

from __future__ import annotations

import json
from pathlib import Path
import xml.etree.ElementTree as ET


def collect_metrics(directories: list[Path], prefix: str) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    for directory in directories:
        if not directory.is_dir():
            continue
        for xml_file in sorted(directory.glob("TEST-*.xml")):
            for stdout in ET.parse(xml_file).iter("system-out"):
                for line in (stdout.text or "").splitlines():
                    if line.startswith(prefix):
                        fields = dict(
                            part.split("=", 1) for part in line.split()[1:] if "=" in part
                        )
                        if fields:
                            rows.append(fields)
    return rows


def main() -> None:
    report_dirs = [
        Path("core/music/build/test-results/jvmTest"),
        Path("shared/build/test-results/testDebugUnitTest"),
    ]
    benchmarks = collect_metrics(report_dirs, "BENCHMARK_METRIC ")
    hum_pcm = collect_metrics(report_dirs, "HUM_PCM ")

    if not benchmarks:
        raise SystemExit("Aucune métrique BENCHMARK_METRIC trouvée dans les rapports Gradle.")

    report = {
        "benchmarks": benchmarks,
        "hum_pcm": hum_pcm,
    }
    out_path = Path("core/music/build/benchmarks-rapport.json")
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print("| Suite | Métriques |")
    print("|---|---|")
    for row in benchmarks:
        suite = row.get("suite", "?")
        details = ", ".join(f"{k}={v}" for k, v in row.items() if k != "suite")
        print(f"| {suite} | {details} |")
    print(f"\nRapport écrit : {out_path} ({len(benchmarks)} benchmark(s), {len(hum_pcm)} cas HUM_PCM)")


if __name__ == "__main__":
    main()
