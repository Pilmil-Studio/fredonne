"""Lanceur Kaggle (API REST v1) pour le prototype OMR de Fredonne, sans aucun secret dans le dépôt."""

import argparse
import base64
import json
import os
from pathlib import Path
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from typing import Any, Dict, List, Optional

KAGGLE_API = "https://www.kaggle.com/api/v1"
OMR_DIR = Path(__file__).resolve().parent
SOURCE_FILES = (
    "omr_vocab.py",
    "score_generator.py",
    "openscore_loader.py",
    "render_synth.py",
    "model_crnn.py",
    "train_crnn.py",
    "page_generator.py",
    "staff_detector.py",
    "eval_full_page.py",
)
DEFAULT_SLUG = "fredonne-omr-prototype"
DEFAULT_TITLE = "Fredonne OMR Prototype"


def load_token() -> str:
    env_tok = os.environ.get("KAGGLE_API_TOKEN", "").strip()
    if env_tok:
        return env_tok
    token_path = Path.home() / ".kaggle" / "access_token"
    if token_path.exists():
        tok = token_path.read_text(encoding="utf-8").strip()
        if tok:
            return tok
    raise RuntimeError("Jeton Kaggle introuvable (KAGGLE_API_TOKEN ou ~/.kaggle/access_token).")


def api_request(
    method: str,
    path: str,
    token: str,
    payload: Optional[Dict[str, Any]] = None,
    timeout: int = 30,
) -> Any:
    url = f"{KAGGLE_API}/{path.lstrip('/')}"
    headers = {
        "Authorization": f"Bearer {token}",
        "User-Agent": "fredonne-omr-runner/1.0",
    }
    data = None
    if payload is not None:
        data = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw.strip() else {}
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"Erreur Kaggle HTTP {e.code} sur {path}: {body}") from e


def current_username(token: str) -> str:
    res = api_request("GET", "hello", token)
    user = str(res.get("userName", "")).strip()
    if not user:
        raise RuntimeError(f"Impossible de récupérer le nom d'utilisateur Kaggle: {res}")
    return user


def build_kernel_script(train_args: List[str], entry_script: str = "train_crnn.py") -> str:
    """Construit un script Kaggle autonome embarquant les fichiers locaux `tools/omr/`."""
    encoded_files = {
        name: base64.b64encode((OMR_DIR / name).read_bytes()).decode("ascii")
        for name in SOURCE_FILES
    }
    args_repr = json.dumps(train_args)
    files_repr = json.dumps(encoded_files, indent=2)
    return f'''"""Exécution Kaggle générée par tools/omr/kaggle_run.py (prototype OMR Fredonne)."""
import base64
import importlib
import json
from pathlib import Path
import subprocess
import sys

def ensure_deps() -> None:
    pkgs = ["verovio", "onnx", "onnxruntime"]
    subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", *pkgs])
    # Tente cairosvg, sinon resvg-py (sans dépendance système libcairo)
    try:
        subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", "cairosvg"])
        import cairosvg  # noqa: F401
    except Exception:
        subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", "resvg-py"])
    # LilyPond (second graveur) : optionnel, jamais bloquant ; repli sur Verovio seul s'il manque.
    try:
        import shutil
        if shutil.which("lilypond") is None:
            subprocess.run("apt-get update -qq && apt-get install -y -qq lilypond",
                           shell=True, check=False, timeout=900,
                           stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        print("[kaggle_run] lilypond :", "présent" if shutil.which("lilypond") else "absent (Verovio seul)", flush=True)
    except Exception as exc:
        print("[kaggle_run] lilypond indisponible :", exc, flush=True)

ensure_deps()

src_dir = Path("/kaggle/working/omr_src")
src_dir.mkdir(parents=True, exist_ok=True)
EMBEDDED = {files_repr}
for fname, b64 in EMBEDDED.items():
    (src_dir / fname).write_bytes(base64.b64decode(b64))

out_dir = Path("/kaggle/working/omr_out")
out_dir.mkdir(parents=True, exist_ok=True)

cmd = [sys.executable, "-B", str(src_dir / {json.dumps(entry_script)}), *{args_repr}, "--out-dir", str(out_dir)]
print("[kaggle_run] lancement :", " ".join(cmd), flush=True)
subprocess.check_call(cmd)
'''


def build_notebook_json(script_text: str) -> str:
    """Enveloppe un script Python dans un notebook Jupyter minimal pour Kaggle."""
    nb = {
        "cells": [
            {
                "cell_type": "code",
                "execution_count": None,
                "metadata": {},
                "outputs": [],
                "source": [line + "\n" for line in script_text.splitlines()],
            }
        ],
        "metadata": {
            "kernelspec": {"display_name": "Python 3", "language": "python", "name": "python3"},
            "language_info": {"name": "python"},
        },
        "nbformat": 4,
        "nbformat_minor": 4,
    }
    return json.dumps(nb, ensure_ascii=False)


def cmd_push(args: argparse.Namespace) -> None:
    token = load_token()
    user = args.user or current_username(token)
    slug = args.slug
    kernel_ref = f"{user}/{slug}"
    train_args: List[str] = []
    if args.entry == "train_crnn.py":
        train_args += ["--preset", args.preset]
        if args.min_measures is not None:
            train_args += ["--min-measures", str(args.min_measures)]
        if args.max_measures is not None:
            train_args += ["--max-measures", str(args.max_measures)]
    if args.train_samples is not None:
        train_args += ["--train-samples", str(args.train_samples)]
    if args.val_samples is not None:
        train_args += ["--val-samples", str(args.val_samples)]
    if args.epochs is not None:
        train_args += ["--epochs", str(args.epochs)]
    if args.batch_size is not None:
        train_args += ["--batch-size", str(args.batch_size)]

    script_text = build_kernel_script(train_args, entry_script=args.entry)
    kernel_text = build_notebook_json(script_text) if args.kernel_type == "notebook" else script_text
    payload = {
        "slug": kernel_ref,
        "newTitle": args.title,
        "text": kernel_text,
        "language": "python",
        "kernelType": args.kernel_type,
        "isPrivate": True,
        "enableGpu": not args.cpu,
        "enableInternet": True,
        "datasetDataSources": [],
        "kernelDataSources": [],
        "competitionDataSources": [],
        "modelDataSources": [],
    }
    res = api_request("POST", "kernels/push", token, payload=payload)
    print(f"[kaggle] kernel poussé : {kernel_ref} -> {json.dumps(res, ensure_ascii=False)}")

    if args.wait:
        wait_and_download(token, user, slug, args.out_dir, args.poll_sec)


def get_status(token: str, user: str, slug: str) -> Dict[str, Any]:
    q = urllib.parse.urlencode({"userName": user, "kernelSlug": slug})
    return api_request("GET", f"kernels/status?{q}", token)


def download_outputs(token: str, user: str, slug: str, out_dir: Path) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)
    q = urllib.parse.urlencode({"userName": user, "kernelSlug": slug})
    res = api_request("GET", f"kernels/output?{q}", token, timeout=60)
    log_text = res.get("log") or ""
    if log_text:
        (out_dir / "kaggle_run.log").write_text(log_text, encoding="utf-8")
    for item in res.get("files", []):
        fname = item.get("fileName")
        url = item.get("url")
        if not fname or not url or fname.endswith(".pyc"):
            continue
        # Filtre les fichiers lourds si demandé? Ici on récupère les artefacts du prototype.
        dest = out_dir / Path(fname).name
        req = urllib.request.Request(url, headers={"User-Agent": "fredonne-omr-runner/1.0"})
        with urllib.request.urlopen(req, timeout=120) as resp:
            dest.write_bytes(resp.read())
        print(f"[kaggle] téléchargé : {dest} ({dest.stat().st_size} octets)")


def wait_and_download(token: str, user: str, slug: str, out_dir: Path, poll_sec: int) -> None:
    while True:
        st = get_status(token, user, slug)
        status = st.get("status", "unknown")
        msg = st.get("failureMessage", "")
        print(f"[kaggle] statut={status} {msg}".strip(), flush=True)
        if status in ("complete", "error", "cancelAcknowledged"):
            download_outputs(token, user, slug, out_dir)
            if status != "complete":
                raise RuntimeError(f"Exécution Kaggle terminée en échec : {status} ({msg})")
            return
        time.sleep(poll_sec)


def cmd_eval_real(args: argparse.Namespace) -> None:
    token = load_token()
    user = args.user or current_username(token)
    slug = args.slug
    kernel_ref = f"{user}/{slug}"
    det_kernel = args.detector_kernel if "/" in args.detector_kernel else f"{user}/{args.detector_kernel}"
    crnn_kernel = args.crnn_kernel if "/" in args.crnn_kernel else f"{user}/{args.crnn_kernel}"

    encoded_src = {
        name: base64.b64encode((OMR_DIR / name).read_bytes()).decode("ascii")
        for name in SOURCE_FILES
    }
    encoded_imgs: Dict[str, str] = {
        p.name: base64.b64encode(p.read_bytes()).decode("ascii")
        for p in sorted(args.images_dir.iterdir())
        if p.is_file() and p.suffix.lower() in (".png", ".jpg", ".jpeg")
    }

    script_text = f'''import base64
from pathlib import Path
import subprocess
import sys

subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", "onnxruntime", "verovio"])

src_dir = Path("/kaggle/working/omr_src")
src_dir.mkdir(parents=True, exist_ok=True)
for fname, b64 in {json.dumps(encoded_src)}.items():
    (src_dir / fname).write_bytes(base64.b64decode(b64))

imgs_dir = Path("/kaggle/working/real_pages")
imgs_dir.mkdir(parents=True, exist_ok=True)
for fname, b64 in {json.dumps(encoded_imgs)}.items():
    (imgs_dir / fname).write_bytes(base64.b64decode(b64))

det_candidates = list(Path("/kaggle/input").rglob("fredonne_staff_detector.int8.onnx"))
crnn_candidates = list(Path("/kaggle/input").rglob("fredonne_omr_crnn.int8.onnx"))
assert det_candidates, "fredonne_staff_detector.int8.onnx introuvable dans /kaggle/input"
assert crnn_candidates, "fredonne_omr_crnn.int8.onnx introuvable dans /kaggle/input"

out_dir = Path("/kaggle/working/omr_out")
out_dir.mkdir(parents=True, exist_ok=True)
subprocess.check_call([
    sys.executable, "-B", str(src_dir / "eval_full_page.py"),
    "--images-dir", str(imgs_dir),
    "--detector-onnx", str(det_candidates[0]),
    "--crnn-onnx", str(crnn_candidates[0]),
    "--out-dir", str(out_dir),
])
'''
    payload = {
        "slug": kernel_ref,
        "newTitle": "Fredonne OMR Eval Real",
        "text": build_notebook_json(script_text),
        "language": "python",
        "kernelType": "notebook",
        "isPrivate": True,
        "enableGpu": False,
        "enableInternet": True,
        "datasetDataSources": [],
        "competitionDataSources": [],
        "kernelDataSources": [det_kernel, crnn_kernel],
    }
    res = api_request("POST", "kernels/push", token, payload=payload)
    print(f"[kaggle] eval-real poussé : {kernel_ref} -> {json.dumps(res, ensure_ascii=False)}")
    wait_and_download(token, user, slug, args.out_dir, poll_sec=15)


def main() -> None:
    parser = argparse.ArgumentParser(description="Pilote Kaggle pour l'entraînement OMR")
    sub = parser.add_subparsers(dest="command", required=True)

    p_push = sub.add_parser("push", help="Pousse et lance un kernel privé sur Kaggle")
    p_push.add_argument("--user", default=None)
    p_push.add_argument("--slug", default=DEFAULT_SLUG)
    p_push.add_argument("--title", default=DEFAULT_TITLE)
    p_push.add_argument("--entry", choices=("train_crnn.py", "staff_detector.py"), default="train_crnn.py")
    p_push.add_argument("--preset", choices=("smoke", "prototype", "large", "full"), default="prototype")
    p_push.add_argument("--train-samples", type=int, default=None)
    p_push.add_argument("--val-samples", type=int, default=None)
    p_push.add_argument("--epochs", type=int, default=None)
    p_push.add_argument("--batch-size", type=int, default=None)
    p_push.add_argument("--min-measures", type=int, default=None)
    p_push.add_argument("--max-measures", type=int, default=None)
    p_push.add_argument("--kernel-type", choices=("script", "notebook"), default="notebook")
    p_push.add_argument("--cpu", action="store_true")
    p_push.add_argument("--wait", action="store_true")
    p_push.add_argument("--poll-sec", type=int, default=20)
    p_push.add_argument("--out-dir", type=Path, default=Path(".omr-runs/latest"))

    p_st = sub.add_parser("status", help="Affiche le statut d'un kernel")
    p_st.add_argument("--user", default=None)
    p_st.add_argument("--slug", default=DEFAULT_SLUG)

    p_dl = sub.add_parser("download", help="Télécharge les sorties d'un kernel")
    p_dl.add_argument("--user", default=None)
    p_dl.add_argument("--slug", default=DEFAULT_SLUG)
    p_dl.add_argument("--out-dir", type=Path, default=Path(".omr-runs/latest"))

    p_ev = sub.add_parser("eval-real", help="Évalue le pipeline complet sur images réelles via Kaggle CPU")
    p_ev.add_argument("--user", default=None)
    p_ev.add_argument("--slug", default="fredonne-omr-eval-real")
    p_ev.add_argument("--detector-kernel", default="fredonne-staff-detector-v2")
    p_ev.add_argument("--crnn-kernel", default="fredonne-omr-large")
    p_ev.add_argument("--images-dir", type=Path, default=Path(".omr-runs/real-pages"))
    p_ev.add_argument("--out-dir", type=Path, default=Path(".omr-runs/real-eval"))

    args = parser.parse_args()
    if args.command == "push":
        cmd_push(args)
    elif args.command == "status":
        token = load_token()
        user = args.user or current_username(token)
        print(json.dumps(get_status(token, user, args.slug), ensure_ascii=False, indent=2))
    elif args.command == "download":
        token = load_token()
        user = args.user or current_username(token)
        download_outputs(token, user, args.slug, args.out_dir)
    elif args.command == "eval-real":
        cmd_eval_real(args)


if __name__ == "__main__":
    main()
