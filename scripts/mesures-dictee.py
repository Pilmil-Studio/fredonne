"""Extrait les mesures de dictée des rapports JUnit produits par Gradle."""

import hashlib
import json
import os
from pathlib import Path
import xml.etree.ElementTree as ET


def mesures(dossier):
    for fichier in sorted(dossier.glob("TEST-*HumBenchmarkTest.xml")):
        for sortie in ET.parse(fichier).iter("system-out"):
            for ligne in (sortie.text or "").splitlines():
                if ligne.startswith("HUM_PCM "):
                    print(ligne)
                    yield dict(champ.split("=", 1) for champ in ligne.split()[1:] if "=" in champ)


def empreinte(dossier):
    contenu = hashlib.sha256()
    for fichier in sorted(dossier.rglob("HumBenchmark*.kt")):
        contenu.update(fichier.name.encode())
        contenu.update(fichier.read_bytes())
    return contenu.hexdigest()


def publier():
    racine = Path("core/music")
    resultats = list(mesures(racine / "build/test-results/jvmTest"))
    revision = os.environ.get("GITHUB_SHA", "local")
    corpus = empreinte(racine / "src/test")
    rapport = {"revision": revision, "corpus_sha256": corpus, "mesures": resultats}
    sortie = racine / "build/mesures-dictee.json"
    sortie.parent.mkdir(parents=True, exist_ok=True)
    sortie.write_text(
        json.dumps(rapport, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as resume:
            print("### Dictée · corpus synthétique JVM", file=resume)
            print(f"Révision `{revision}` · corpus `{corpus[:12]}`\n", file=resume)
            for mesure in resultats:
                print("    " + " ".join(f"{k}={v}" for k, v in mesure.items()), file=resume)
            if not resultats:
                print("Mesures indisponibles. Vérifier la compilation et les tests JVM.", file=resume)
    if not resultats:
        raise SystemExit("Aucune mesure HUM_PCM dans les rapports JVM.")


if __name__ == "__main__":
    publier()
