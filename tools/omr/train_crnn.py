"""Entraînement et évaluation du prototype OMR CRNN + CTC avec export ONNX."""

import argparse
from concurrent.futures import ProcessPoolExecutor
import json
import os
from pathlib import Path
import random
import time
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F
from torch.utils.data import DataLoader, Dataset

from model_crnn import DOWNSAMPLE_W, INPUT_HEIGHT, OmrCrnn, count_parameters, export_onnx
from omr_vocab import (
    BLANK_ID,
    TOKEN_TO_ID,
    VOCAB,
    ctc_greedy_decode,
    decode_tokens_to_score,
    evaluate_prediction,
)
from render_synth import batch_pad_images, render_sample, save_eval_contact_sheet
from openscore_loader import load_openscore_fragments
from score_generator import generate_synthetic_score

PRESETS: Dict[str, Dict[str, object]] = {
    "smoke": {"train_samples": 400, "val_samples": 80, "epochs": 10, "batch_size": 16, "patience": 5},
    "prototype": {"train_samples": 4000, "val_samples": 400, "epochs": 28, "batch_size": 24, "patience": 7},
    "large": {"train_samples": 20000, "val_samples": 1000, "epochs": 35, "batch_size": 32, "patience": 8},
    "full": {"train_samples": 50000, "val_samples": 2000, "epochs": 50, "batch_size": 32, "patience": 8},
}


def _build_one_sample(
    args: Tuple[int, bool, int, int, Optional[Tuple[str, List[str]]]],
) -> Tuple[np.ndarray, List[int], List[str]]:
    seed, augment, min_measures, max_measures, prebuilt = args
    if prebuilt is not None:
        xml_str, tokens = prebuilt
    else:
        xml_str, tokens, _ = generate_synthetic_score(
            seed=seed,
            min_measures=min_measures,
            max_measures=max_measures,
        )
    min_width = max(128, (len(tokens) + 8) * DOWNSAMPLE_W)
    img_f32 = render_sample(xml_str, seed=seed + 100_000, augment=augment, min_width=min_width)
    # Stockage uint8 (4x plus compact en RAM pour 20k-50k portées).
    img_u8 = np.clip(np.round(img_f32 * 255.0), 0, 255).astype(np.uint8)
    token_ids = [TOKEN_TO_ID[t] for t in tokens]
    return img_u8, token_ids, tokens


class SyntheticStaffDataset(Dataset):
    """Jeu synthétique (et optionnellement OpenScore CC0) conservé en mémoire."""

    def __init__(
        self,
        num_samples: int,
        base_seed: int,
        augment: bool,
        min_measures: int = 2,
        max_measures: int = 4,
        workers: int = 4,
        openscore_fragments: Optional[Sequence[Tuple[str, List[str], Dict[str, object]]]] = None,
        openscore_ratio: float = 0.0,
    ) -> None:
        rng = random.Random(base_seed + 99_999)
        tasks: List[Tuple[int, bool, int, int, Optional[Tuple[str, List[str]]]]] = []
        frags = list(openscore_fragments) if openscore_fragments else []
        for i in range(num_samples):
            prebuilt: Optional[Tuple[str, List[str]]] = None
            if frags and openscore_ratio > 0.0 and rng.random() < openscore_ratio:
                xml_str, toks, _ = rng.choice(frags)
                prebuilt = (xml_str, toks)
            tasks.append((base_seed + i, augment, min_measures, max_measures, prebuilt))
        if workers > 1 and num_samples >= 32:
            with ProcessPoolExecutor(max_workers=workers) as pool:
                self.samples = list(pool.map(_build_one_sample, tasks, chunksize=16))
        else:
            self.samples = [_build_one_sample(t) for t in tasks]

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, idx: int) -> Tuple[np.ndarray, List[int], List[str]]:
        return self.samples[idx]


def collate_batch(
    batch: Sequence[Tuple[np.ndarray, List[int], List[str]]],
) -> Tuple[torch.Tensor, torch.Tensor, torch.Tensor, torch.Tensor, List[List[str]]]:
    images = [item[0].astype(np.float32) / 255.0 for item in batch]
    padded, widths = batch_pad_images(images)
    input_lengths = torch.from_numpy(widths // DOWNSAMPLE_W).to(torch.long)

    flat_targets: List[int] = []
    target_lengths: List[int] = []
    raw_tokens: List[List[str]] = []
    for _, ids, toks in batch:
        flat_targets.extend(ids)
        target_lengths.append(len(ids))
        raw_tokens.append(toks)

    return (
        torch.from_numpy(padded),
        input_lengths,
        torch.tensor(flat_targets, dtype=torch.long),
        torch.tensor(target_lengths, dtype=torch.long),
        raw_tokens,
    )


def run_epoch_train(
    model: OmrCrnn,
    loader: DataLoader,
    criterion: nn.CTCLoss,
    optimizer: torch.optim.Optimizer,
    device: torch.device,
) -> float:
    model.train()
    total_loss = 0.0
    total_items = 0
    for imgs, in_lens, targets, tgt_lens, _ in loader:
        imgs = imgs.to(device, non_blocking=True)
        in_lens = in_lens.to(device, non_blocking=True)
        targets = targets.to(device, non_blocking=True)
        tgt_lens = tgt_lens.to(device, non_blocking=True)

        optimizer.zero_grad(set_to_none=True)
        logits = model(imgs)  # (B, T, C)
        log_probs = F.log_softmax(logits.float(), dim=-1).permute(1, 0, 2)  # (T, B, C)
        loss = criterion(log_probs, targets, in_lens, tgt_lens)
        if torch.isfinite(loss):
            loss.backward()
            nn.utils.clip_grad_norm_(model.parameters(), 5.0)
            optimizer.step()
            bs = imgs.size(0)
            total_loss += float(loss.item()) * bs
            total_items += bs
    return total_loss / max(total_items, 1)


@torch.no_grad()
def evaluate(
    model: OmrCrnn,
    loader: DataLoader,
    criterion: nn.CTCLoss,
    device: torch.device,
) -> Tuple[float, Dict[str, float], List[Dict[str, object]]]:
    model.eval()
    total_loss = 0.0
    total_items = 0
    ser_sum = 0.0
    ner_sum = 0.0
    header_sum = 0.0
    rhythm_sum = 0.0
    exact_seq_sum = 0.0
    exact_notes_sum = 0.0
    sample_records: List[Dict[str, object]] = []

    for imgs, in_lens, targets, tgt_lens, raw_tokens in loader:
        imgs = imgs.to(device, non_blocking=True)
        in_lens_dev = in_lens.to(device, non_blocking=True)
        targets_dev = targets.to(device, non_blocking=True)
        tgt_lens_dev = tgt_lens.to(device, non_blocking=True)

        logits = model(imgs)
        log_probs = F.log_softmax(logits.float(), dim=-1).permute(1, 0, 2)
        loss = criterion(log_probs, targets_dev, in_lens_dev, tgt_lens_dev)
        bs = imgs.size(0)
        if torch.isfinite(loss):
            total_loss += float(loss.item()) * bs

        pred_ids_batch = logits.argmax(dim=-1).cpu().tolist()
        for i in range(bs):
            valid_t = int(in_lens[i].item())
            pred_toks = ctc_greedy_decode(pred_ids_batch[i][:valid_t])
            tgt_toks = raw_tokens[i]
            metrics = evaluate_prediction(pred_toks, tgt_toks)
            ser_sum += metrics["ser"]
            ner_sum += metrics["ner"]
            header_sum += metrics["header_ok"]
            rhythm_sum += metrics["rhythm_valid_rate"]
            exact_seq_sum += metrics["exact_sequence"]
            exact_notes_sum += metrics["exact_notes"]
            total_items += 1
            if len(sample_records) < 20:
                pred_notes = [sig[1] for sig in decode_tokens_to_score(pred_toks).event_signatures()]
                tgt_notes = [sig[1] for sig in decode_tokens_to_score(tgt_toks).event_signatures()]
                sample_records.append({
                    "ser": round(metrics["ser"], 4),
                    "ner": round(metrics["ner"], 4),
                    "header_ok": metrics["header_ok"],
                    "rhythm_valid_rate": round(metrics["rhythm_valid_rate"], 4),
                    "target_tokens": tgt_toks,
                    "pred_tokens": pred_toks,
                    "target_notes": tgt_notes,
                    "pred_notes": pred_notes,
                })

    n = max(total_items, 1)
    summary = {
        "val_ser": ser_sum / n,
        "val_ner": ner_sum / n,
        "val_header_acc": header_sum / n,
        "val_rhythm_valid_rate": rhythm_sum / n,
        "val_exact_sequence": exact_seq_sum / n,
        "val_exact_notes": exact_notes_sum / n,
    }
    return total_loss / n, summary, sample_records


def verify_and_quantize_onnx(
    model: OmrCrnn,
    val_dataset: SyntheticStaffDataset,
    out_dir: Path,
) -> Dict[str, object]:
    """Exporte en ONNX, vérifie la parité numérique avec PyTorch et tente une quantification INT8."""
    onnx_fp32 = out_dir / "fredonne_omr_crnn.onnx"
    export_onnx(model, onnx_fp32)
    info: Dict[str, object] = {"onnx_fp32_bytes": onnx_fp32.stat().st_size}

    try:
        import onnxruntime as ort

        sample_img, _, _ = val_dataset[0]
        inp = (sample_img.astype(np.float32) / 255.0)[None, None, :, :]

        model.eval().to("cpu")
        with torch.no_grad():
            pt_out = model(torch.from_numpy(inp)).numpy()

        sess = ort.InferenceSession(str(onnx_fp32), providers=["CPUExecutionProvider"])
        ort_out = sess.run(["logits"], {"staff_image": inp})[0]
        info["onnx_max_diff"] = float(np.max(np.abs(pt_out - ort_out)))

        try:
            from onnxruntime.quantization import QuantType, quantize_dynamic

            onnx_int8 = out_dir / "fredonne_omr_crnn.int8.onnx"
            quantize_dynamic(
                model_input=str(onnx_fp32),
                model_output=str(onnx_int8),
                weight_type=QuantType.QUInt8,
            )
            info["onnx_int8_bytes"] = onnx_int8.stat().st_size
            sess_q = ort.InferenceSession(str(onnx_int8), providers=["CPUExecutionProvider"])
            ort_q_out = sess_q.run(["logits"], {"staff_image": inp})[0]
            q_tokens = ctc_greedy_decode(ort_q_out[0].argmax(axis=-1).tolist())
            fp_tokens = ctc_greedy_decode(ort_out[0].argmax(axis=-1).tolist())
            info["onnx_int8_token_match_sample0"] = (q_tokens == fp_tokens)

            # Audit INT8 complet sur tout le jeu de validation
            ser_sum = 0.0
            ner_sum = 0.0
            header_sum = 0.0
            rhythm_sum = 0.0
            exact_notes_sum = 0.0
            n_val = len(val_dataset)
            for idx in range(n_val):
                v_img, _, v_toks = val_dataset[idx]
                v_inp = (v_img.astype(np.float32) / 255.0)[None, None, :, :]
                v_out = sess_q.run(["logits"], {"staff_image": v_inp})[0]
                v_pred = ctc_greedy_decode(v_out[0].argmax(axis=-1).tolist())
                m = evaluate_prediction(v_pred, v_toks)
                ser_sum += m["ser"]
                ner_sum += m["ner"]
                header_sum += m["header_ok"]
                rhythm_sum += m["rhythm_valid_rate"]
                exact_notes_sum += m["exact_notes"]
            denom = max(n_val, 1)
            info["int8_val_samples"] = n_val
            info["int8_val_ser"] = round(ser_sum / denom, 5)
            info["int8_val_ner"] = round(ner_sum / denom, 5)
            info["int8_val_header_acc"] = round(header_sum / denom, 5)
            info["int8_val_rhythm_valid_rate"] = round(rhythm_sum / denom, 5)
            info["int8_val_exact_notes"] = round(exact_notes_sum / denom, 5)
        except Exception as qe:
            info["onnx_int8_error"] = f"{type(qe).__name__}: {qe}"
    except Exception as e:
        info["onnx_verify_error"] = f"{type(e).__name__}: {e}"

    return info


def main() -> None:
    parser = argparse.ArgumentParser(description="Entraînement prototype OMR CRNN/CTC")
    parser.add_argument("--preset", choices=sorted(PRESETS.keys()), default="prototype")
    parser.add_argument("--train-samples", type=int, default=None)
    parser.add_argument("--val-samples", type=int, default=None)
    parser.add_argument("--epochs", type=int, default=None)
    parser.add_argument("--batch-size", type=int, default=None)
    parser.add_argument("--lr", type=float, default=1.2e-3)
    parser.add_argument("--patience", type=int, default=None)
    parser.add_argument("--seed", type=int, default=20261214)
    parser.add_argument("--min-measures", type=int, default=2)
    parser.add_argument("--max-measures", type=int, default=4)
    parser.add_argument("--workers", type=int, default=min(4, os.cpu_count() or 2))
    parser.add_argument("--out-dir", type=Path, default=Path("omr_out"))
    parser.add_argument("--resume", type=Path, default=None)
    parser.add_argument("--openscore-files", type=int, default=80, help="Nombre de fichiers .mxl OpenScore CC0 à charger (0 = désactivé)")
    parser.add_argument("--openscore-ratio", type=float, default=0.5, help="Part d'échantillons OpenScore CC0 dans train/val")
    parser.add_argument("--openscore-cache", type=Path, default=None)
    args = parser.parse_args()

    cfg = dict(PRESETS[args.preset])
    train_n = int(args.train_samples or cfg["train_samples"])
    val_n = int(args.val_samples or cfg["val_samples"])
    epochs = int(args.epochs or cfg["epochs"])
    batch_size = int(args.batch_size or cfg["batch_size"])
    patience = int(args.patience or cfg["patience"])

    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)

    out_dir: Path = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "vocab.json").write_text(json.dumps(VOCAB, ensure_ascii=False, indent=2), encoding="utf-8")

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print(f"[omr] device={device} preset={args.preset} train={train_n} val={val_n} epochs={epochs} bs={batch_size}")

    train_frags: List[Tuple[str, List[str], Dict[str, object]]] = []
    val_frags: List[Tuple[str, List[str], Dict[str, object]]] = []
    if args.openscore_files > 0 and args.openscore_ratio > 0.0:
        cache_dir = args.openscore_cache or (out_dir.parent / "openscore_cache")
        all_frags = load_openscore_fragments(
            cache_dir=cache_dir,
            max_files=args.openscore_files,
            min_measures=args.min_measures,
            max_measures=args.max_measures,
            download=True,
            seed=args.seed,
        )
        if all_frags:
            rng_split = random.Random(args.seed + 77)
            rng_split.shuffle(all_frags)
            split_idx = max(1, int(len(all_frags) * 0.85))
            train_frags = all_frags[:split_idx]
            val_frags = all_frags[split_idx:] or all_frags[:1]
            print(f"[omr] OpenScore CC0 : {len(train_frags)} fragments train, {len(val_frags)} val")

    t0 = time.time()
    train_ds = SyntheticStaffDataset(
        train_n,
        base_seed=args.seed,
        augment=True,
        min_measures=args.min_measures,
        max_measures=args.max_measures,
        workers=args.workers,
        openscore_fragments=train_frags,
        openscore_ratio=args.openscore_ratio,
    )
    val_ds = SyntheticStaffDataset(
        val_n,
        base_seed=args.seed + 500_000,
        augment=True,
        min_measures=args.min_measures,
        max_measures=args.max_measures,
        workers=args.workers,
        openscore_fragments=val_frags,
        openscore_ratio=args.openscore_ratio,
    )
    clean_n = min(val_n, 200)
    val_clean_ds = SyntheticStaffDataset(
        clean_n,
        base_seed=args.seed + 500_000,
        augment=False,
        min_measures=args.min_measures,
        max_measures=args.max_measures,
        workers=args.workers,
        openscore_fragments=val_frags,
        openscore_ratio=args.openscore_ratio,
    )
    gen_sec = time.time() - t0
    print(f"[omr] dataset prêt en {gen_sec:.1f}s (vocab={len(VOCAB)})")

    train_loader = DataLoader(
        train_ds,
        batch_size=batch_size,
        shuffle=True,
        collate_fn=collate_batch,
        pin_memory=(device.type == "cuda"),
    )
    val_loader = DataLoader(
        val_ds,
        batch_size=batch_size,
        shuffle=False,
        collate_fn=collate_batch,
        pin_memory=(device.type == "cuda"),
    )

    model = OmrCrnn(num_classes=len(VOCAB)).to(device)
    param_count = count_parameters(model)
    print(f"[omr] paramètres={param_count:,}")

    criterion = nn.CTCLoss(blank=BLANK_ID, zero_infinity=True)
    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=epochs, eta_min=args.lr * 0.05)

    start_epoch = 1
    best_ser = float("inf")
    best_epoch = 0
    best_metrics: Dict[str, float] = {}
    history: List[Dict[str, object]] = []
    no_improve = 0

    if args.resume and args.resume.exists():
        ckpt = torch.load(args.resume, map_location=device, weights_only=False)
        model.load_state_dict(ckpt["model"])
        optimizer.load_state_dict(ckpt["optimizer"])
        start_epoch = int(ckpt["epoch"]) + 1
        best_ser = float(ckpt.get("best_ser", best_ser))
        best_epoch = int(ckpt.get("best_epoch", 0))
        history = list(ckpt.get("history", []))
        print(f"[omr] reprise depuis l'époque {start_epoch - 1} (meilleur SER={best_ser:.4f})")

    best_samples: List[Dict[str, object]] = []

    for epoch in range(start_epoch, epochs + 1):
        ep_t0 = time.time()
        train_loss = run_epoch_train(model, train_loader, criterion, optimizer, device)
        val_loss, val_summary, val_samples = evaluate(model, val_loader, criterion, device)
        scheduler.step()
        ep_sec = time.time() - ep_t0

        row = {
            "epoch": epoch,
            "train_loss": round(train_loss, 5),
            "val_loss": round(val_loss, 5),
            "val_ser": round(val_summary["val_ser"], 5),
            "val_ner": round(val_summary["val_ner"], 5),
            "val_exact_sequence": round(val_summary["val_exact_sequence"], 5),
            "val_exact_notes": round(val_summary["val_exact_notes"], 5),
            "lr": round(optimizer.param_groups[0]["lr"], 7),
            "epoch_sec": round(ep_sec, 2),
        }
        history.append(row)
        print(
            f"[ep {epoch:02d}/{epochs}] train_loss={train_loss:.4f} val_loss={val_loss:.4f} "
            f"SER={val_summary['val_ser']*100:.2f}% NER={val_summary['val_ner']*100:.2f}% "
            f"exact_notes={val_summary['val_exact_notes']*100:.1f}% ({ep_sec:.1f}s)"
        )

        if val_summary["val_ser"] < best_ser - 1e-4:
            best_ser = val_summary["val_ser"]
            best_epoch = epoch
            best_metrics = dict(val_summary)
            best_samples = val_samples
            no_improve = 0
            torch.save(
                {"epoch": epoch, "model": model.state_dict(), "best_ser": best_ser, "vocab": VOCAB},
                out_dir / "best.pt",
            )
        else:
            no_improve += 1

        torch.save(
            {
                "epoch": epoch,
                "model": model.state_dict(),
                "optimizer": optimizer.state_dict(),
                "best_ser": best_ser,
                "best_epoch": best_epoch,
                "history": history,
            },
            out_dir / "last.pt",
        )

        if no_improve >= patience:
            print(f"[omr] arrêt anticipé à l'époque {epoch} (meilleure époque={best_epoch}, SER={best_ser*100:.2f}%)")
            break

    # Recharge le meilleur point de contrôle pour l'export ONNX et l'évaluation propre vs photo
    if (out_dir / "best.pt").exists():
        best_ckpt = torch.load(out_dir / "best.pt", map_location="cpu", weights_only=False)
        model.load_state_dict(best_ckpt["model"])

    val_clean_loader = DataLoader(
        val_clean_ds,
        batch_size=batch_size,
        shuffle=False,
        collate_fn=collate_batch,
        pin_memory=(device.type == "cuda"),
    )
    model_dev = model.to(device)
    _, clean_metrics, _ = evaluate(model_dev, val_clean_loader, criterion, device)
    print(
        f"[omr] éval gravure propre : SER={clean_metrics['val_ser']*100:.2f}% "
        f"NER={clean_metrics['val_ner']*100:.2f}% exact_notes={clean_metrics['val_exact_notes']*100:.1f}%"
    )

    preview_items = []
    for idx in range(min(8, len(val_ds), len(best_samples))):
        img_arr, _, _ = val_ds[idx]
        rec = best_samples[idx]
        tgt_preview = " ".join(rec["target_notes"][:6])
        pred_preview = " ".join(rec["pred_notes"][:6]) or "<vide>"
        preview_items.append((img_arr.astype(np.float32) / 255.0, f"Cible: {tgt_preview}  |  Préd: {pred_preview}"))
    save_eval_contact_sheet(preview_items, str(out_dir / "eval_preview.png"))

    onnx_info = verify_and_quantize_onnx(model, val_ds, out_dir)

    report = {
        "device": str(device),
        "preset": args.preset,
        "train_samples": train_n,
        "val_samples": val_n,
        "val_clean_samples": clean_n,
        "input_height": INPUT_HEIGHT,
        "vocab_size": len(VOCAB),
        "param_count": param_count,
        "dataset_gen_sec": round(gen_sec, 2),
        "best_epoch": best_epoch,
        "best_metrics": {k: round(v, 5) for k, v in best_metrics.items()},
        "best_clean_metrics": {k: round(v, 5) for k, v in clean_metrics.items()},
        "onnx": onnx_info,
        "history": history,
    }
    (out_dir / "metrics.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    (out_dir / "samples_eval.json").write_text(
        json.dumps(best_samples, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(f"[omr] terminé. Rapport écrit dans {out_dir / 'metrics.json'}")


if __name__ == "__main__":
    main()
