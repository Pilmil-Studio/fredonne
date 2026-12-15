"""Détecteur léger de portées sur page entière (1 classe, sans ancre, compatible MPL-2.0)."""

import argparse
from concurrent.futures import ProcessPoolExecutor
import json
import os
from pathlib import Path
import random
import time
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw
import torch
import torch.nn as nn
import torch.nn.functional as F
from torch.utils.data import DataLoader, Dataset

from openscore_loader import load_openscore_fragments
from page_generator import PAGE_INPUT_SIZE, generate_full_page_sample

GRID_SIZE = 40  # 640 / 16


class DepthwiseSepBlock(nn.Module):
    def __init__(self, in_c: int, out_c: int, stride: int = 1) -> None:
        super().__init__()
        self.dw = nn.Conv2d(in_c, in_c, kernel_size=3, stride=stride, padding=1, groups=in_c, bias=False)
        self.bn1 = nn.BatchNorm2d(in_c)
        self.pw = nn.Conv2d(in_c, out_c, kernel_size=1, bias=False)
        self.bn2 = nn.BatchNorm2d(out_c)
        self.act = nn.SiLU(inplace=True)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        x = self.act(self.bn1(self.dw(x)))
        return self.act(self.bn2(self.pw(x)))


class StaffDetectorNet(nn.Module):
    """Détecteur 1-classe (portée) sur grille 40x40 avec contexte horizontal large, exportable ONNX."""

    def __init__(self) -> None:
        super().__init__()
        self.stem = nn.Sequential(
            nn.Conv2d(1, 24, kernel_size=3, stride=2, padding=1, bias=False),  # 320
            nn.BatchNorm2d(24),
            nn.SiLU(inplace=True),
            DepthwiseSepBlock(24, 48, stride=2),   # 160
            DepthwiseSepBlock(48, 48, stride=1),
            DepthwiseSepBlock(48, 96, stride=2),   # 80
            DepthwiseSepBlock(96, 96, stride=1),
            DepthwiseSepBlock(96, 128, stride=2),  # 40
            DepthwiseSepBlock(128, 128, stride=1),
        )
        # Pyramide légère 40 -> 20 -> 10 -> 40 pour voir toute la largeur de la portée
        self.down20 = DepthwiseSepBlock(128, 160, stride=2)
        self.down10 = DepthwiseSepBlock(160, 192, stride=2)
        self.proj10 = nn.Conv2d(192, 128, kernel_size=1, bias=False)
        self.proj20 = nn.Conv2d(160, 128, kernel_size=1, bias=False)
        self.horiz = nn.Sequential(
            nn.Conv2d(128, 128, kernel_size=(3, 9), padding=(1, 4), groups=128, bias=False),
            nn.BatchNorm2d(128),
            nn.SiLU(inplace=True),
            nn.Conv2d(128, 128, kernel_size=1, bias=False),
            nn.BatchNorm2d(128),
            nn.SiLU(inplace=True),
        )
        self.head = nn.Sequential(
            DepthwiseSepBlock(128, 128, stride=1),
            nn.Conv2d(128, 5, kernel_size=1),  # [obj_logit, dx, dy, w, h]
        )

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        p40 = self.stem(x)
        p20 = self.down20(p40)
        p10 = self.down10(p20)
        up20 = self.proj20(p20) + F.interpolate(self.proj10(p10), size=p20.shape[-2:], mode="bilinear", align_corners=False)
        fused = p40 + F.interpolate(up20, size=p40.shape[-2:], mode="bilinear", align_corners=False)
        return self.head(self.horiz(fused))


def _box_iou_xyxy(a: Tuple[float, float, float, float], b: Tuple[float, float, float, float]) -> float:
    ix0 = max(a[0], b[0])
    iy0 = max(a[1], b[1])
    ix1 = min(a[2], b[2])
    iy1 = min(a[3], b[3])
    iw = max(0.0, ix1 - ix0)
    ih = max(0.0, iy1 - iy0)
    inter = iw * ih
    if inter <= 0.0:
        return 0.0
    area_a = max(0.0, a[2] - a[0]) * max(0.0, a[3] - a[1])
    area_b = max(0.0, b[2] - b[0]) * max(0.0, b[3] - b[1])
    return inter / max(area_a + area_b - inter, 1e-6)


def _cxcywh_to_xyxy(box: Tuple[float, float, float, float]) -> Tuple[float, float, float, float]:
    cx, cy, w, h = box
    return (cx - w * 0.5, cy - h * 0.5, cx + w * 0.5, cy + h * 0.5)


def _same_staff_row(a: Tuple[float, float, float, float], b: Tuple[float, float, float, float]) -> bool:
    ax0, ay0, ax1, ay1 = a
    bx0, by0, bx1, by1 = b
    vy = max(0.0, min(ay1, by1) - max(ay0, by0))
    vx = max(0.0, min(ax1, bx1) - max(ax0, bx0))
    min_h = max(1e-6, min(ay1 - ay0, by1 - by0))
    return (vy / min_h) >= 0.55 and vx > 0.0


def decode_staff_boxes(
    pred_map: np.ndarray,
    conf_thresh: float = 0.42,
    iou_thresh: float = 0.35,
) -> List[Tuple[float, float, float, float, float]]:
    """
    Décode une carte `(5, 40, 40)` en boîtes `(cx, cy, w, h, score)` triées de haut en bas.
    """
    _, gh, gw = pred_map.shape
    candidates: List[Tuple[float, float, float, float, float]] = []
    obj_logits = pred_map[0]
    probs = 1.0 / (1.0 + np.exp(-np.clip(obj_logits, -20.0, 20.0)))

    ys, xs = np.where(probs >= conf_thresh)
    for gy, gx in zip(ys.tolist(), xs.tolist()):
        score = float(probs[gy, gx])
        dx = float(1.0 / (1.0 + np.exp(-np.clip(pred_map[1, gy, gx], -20.0, 20.0))))
        dy = float(1.0 / (1.0 + np.exp(-np.clip(pred_map[2, gy, gx], -20.0, 20.0))))
        bw = float(1.0 / (1.0 + np.exp(-np.clip(pred_map[3, gy, gx], -20.0, 20.0))))
        bh = float(1.0 / (1.0 + np.exp(-np.clip(pred_map[4, gy, gx], -20.0, 20.0))))
        cx = (gx + dx) / gw
        cy = (gy + dy) / gh
        candidates.append((cx, cy, bw, bh, score))

    candidates.sort(key=lambda item: item[4], reverse=True)
    kept: List[Tuple[float, float, float, float, float]] = []
    for cand in candidates:
        c_xyxy = _cxcywh_to_xyxy(cand[:4])
        if all(
            _box_iou_xyxy(c_xyxy, _cxcywh_to_xyxy(k[:4])) < iou_thresh
            and not _same_staff_row(c_xyxy, _cxcywh_to_xyxy(k[:4]))
            for k in kept
        ):
            kept.append(cand)

    kept.sort(key=lambda item: item[1])
    return kept


def _build_page_task(
    args: Tuple[int, bool, Optional[Sequence[Tuple[str, List[str], Dict[str, object]]]]],
) -> Tuple[np.ndarray, np.ndarray, List[Tuple[float, float, float, float]]]:
    seed, augment, frags = args
    ink, boxes = generate_full_page_sample(seed=seed, openscore_fragments=frags, augment=augment)
    img_u8 = np.clip(np.round(ink * 255.0), 0, 255).astype(np.uint8)
    return img_u8, _encode_target_grid(boxes), boxes


def _encode_target_grid(boxes: Sequence[Tuple[float, float, float, float]]) -> np.ndarray:
    target = np.zeros((5, GRID_SIZE, GRID_SIZE), dtype=np.float32)
    for cx, cy, bw, bh in boxes:
        gx = min(GRID_SIZE - 1, max(0, int(cx * GRID_SIZE)))
        gy = min(GRID_SIZE - 1, max(0, int(cy * GRID_SIZE)))
        dx = max(1e-4, min(1.0 - 1e-4, cx * GRID_SIZE - gx))
        dy = max(1e-4, min(1.0 - 1e-4, cy * GRID_SIZE - gy))
        target[0, gy, gx] = 1.0
        target[1, gy, gx] = dx
        target[2, gy, gx] = dy
        target[3, gy, gx] = max(0.01, min(0.99, bw))
        target[4, gy, gx] = max(0.01, min(0.99, bh))
    return target


class FullPageStaffDataset(Dataset):
    def __init__(
        self,
        num_samples: int,
        base_seed: int,
        augment: bool,
        openscore_fragments: Optional[Sequence[Tuple[str, List[str], Dict[str, object]]]] = None,
        workers: int = 4,
    ) -> None:
        frags = list(openscore_fragments) if openscore_fragments else None
        tasks = [(base_seed + i, augment, frags) for i in range(num_samples)]
        if workers > 1 and num_samples >= 32:
            with ProcessPoolExecutor(max_workers=workers) as pool:
                self.samples = list(pool.map(_build_page_task, tasks, chunksize=8))
        else:
            self.samples = [_build_page_task(t) for t in tasks]

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, idx: int) -> Tuple[np.ndarray, np.ndarray, List[Tuple[float, float, float, float]]]:
        return self.samples[idx]


def collate_pages(
    batch: Sequence[Tuple[np.ndarray, np.ndarray, List[Tuple[float, float, float, float]]]],
) -> Tuple[torch.Tensor, torch.Tensor, List[List[Tuple[float, float, float, float]]]]:
    imgs = np.stack([b[0].astype(np.float32) / 255.0 for b in batch], axis=0)[:, None, :, :]
    targets = np.stack([b[1] for b in batch], axis=0)
    boxes = [b[2] for b in batch]
    return torch.from_numpy(imgs), torch.from_numpy(targets), boxes


def detector_loss(pred: torch.Tensor, target: torch.Tensor) -> torch.Tensor:
    obj_pred = pred[:, 0]
    obj_tgt = target[:, 0]
    bce = F.binary_cross_entropy_with_logits(obj_pred, obj_tgt, reduction="none")
    probs = torch.sigmoid(obj_pred)
    pt = obj_tgt * probs + (1.0 - obj_tgt) * (1.0 - probs)
    focal_weight = (1.0 - pt) ** 2.0
    pos_weight = 1.0 + obj_tgt * 6.0
    obj_loss = (bce * focal_weight * pos_weight).mean()

    pos_mask = obj_tgt > 0.5
    if not pos_mask.any():
        return obj_loss

    box_pred = torch.sigmoid(pred[:, 1:5]).permute(0, 2, 3, 1)[pos_mask]
    box_tgt = target[:, 1:5].permute(0, 2, 3, 1)[pos_mask]
    box_loss = F.smooth_l1_loss(box_pred, box_tgt, beta=0.05)

    # Perte IoU directe sur les centres/tailles dans la grille
    pos_indices = pos_mask.nonzero(as_tuple=False)
    gx = pos_indices[:, 2].float()
    gy = pos_indices[:, 1].float()
    p_cx = (gx + box_pred[:, 0]) / GRID_SIZE
    p_cy = (gy + box_pred[:, 1]) / GRID_SIZE
    t_cx = (gx + box_tgt[:, 0]) / GRID_SIZE
    t_cy = (gy + box_tgt[:, 1]) / GRID_SIZE
    px0, py0 = p_cx - box_pred[:, 2] * 0.5, p_cy - box_pred[:, 3] * 0.5
    px1, py1 = p_cx + box_pred[:, 2] * 0.5, p_cy + box_pred[:, 3] * 0.5
    tx0, ty0 = t_cx - box_tgt[:, 2] * 0.5, t_cy - box_tgt[:, 3] * 0.5
    tx1, ty1 = t_cx + box_tgt[:, 2] * 0.5, t_cy + box_tgt[:, 3] * 0.5
    inter = (torch.min(px1, tx1) - torch.max(px0, tx0)).clamp(min=0.0) * (
        torch.min(py1, ty1) - torch.max(py0, ty0)
    ).clamp(min=0.0)
    union = (box_pred[:, 2] * box_pred[:, 3]) + (box_tgt[:, 2] * box_tgt[:, 3]) - inter + 1e-6
    iou_loss = (1.0 - inter / union).mean()
    return obj_loss + 4.0 * box_loss + 2.0 * iou_loss


def evaluate_detector(
    model: StaffDetectorNet,
    loader: DataLoader,
    device: torch.device,
) -> Dict[str, float]:
    model.eval()
    tp = 0
    fp = 0
    fn = 0
    with torch.no_grad():
        for imgs, _, gt_boxes_batch in loader:
            preds = model(imgs.to(device)).cpu().numpy()
            for pred_map, gt_boxes in zip(preds, gt_boxes_batch):
                pred_boxes = decode_staff_boxes(pred_map, conf_thresh=0.35, iou_thresh=0.35)
                matched = set()
                for pb in pred_boxes:
                    p_xyxy = _cxcywh_to_xyxy(pb[:4])
                    best_iou = 0.0
                    best_idx = -1
                    for idx, gb in enumerate(gt_boxes):
                        if idx in matched:
                            continue
                        iou = _box_iou_xyxy(p_xyxy, _cxcywh_to_xyxy(gb))
                        if iou > best_iou:
                            best_iou = iou
                            best_idx = idx
                    if best_iou >= 0.5 and best_idx >= 0:
                        tp += 1
                        matched.add(best_idx)
                    else:
                        fp += 1
                fn += len(gt_boxes) - len(matched)

    precision = tp / max(tp + fp, 1)
    recall = tp / max(tp + fn, 1)
    f1 = 2 * precision * recall / max(precision + recall, 1e-8)
    return {"precision": precision, "recall": recall, "f1": f1, "tp": float(tp), "fp": float(fp), "fn": float(fn)}


def save_detector_preview(
    model: StaffDetectorNet,
    dataset: FullPageStaffDataset,
    out_path: Path,
    device: torch.device,
) -> None:
    model.eval()
    cols = min(4, len(dataset))
    if cols == 0:
        return
    tile = 320
    canvas = Image.new("RGB", (cols * tile, tile), (245, 245, 245))
    with torch.no_grad():
        for i in range(cols):
            img_u8, _, gt_boxes = dataset[i]
            inp = torch.from_numpy((img_u8.astype(np.float32) / 255.0)[None, None, :, :]).to(device)
            pred_map = model(inp).cpu().numpy()[0]
            pred_boxes = decode_staff_boxes(pred_map, conf_thresh=0.35, iou_thresh=0.35)

            gray = np.clip(255 - img_u8, 0, 255).astype(np.uint8)
            pil_tile = Image.fromarray(gray, mode="L").resize((tile, tile), Image.Resampling.BILINEAR).convert("RGB")
            draw = ImageDraw.Draw(pil_tile)
            for cx, cy, bw, bh in gt_boxes:
                draw.rectangle([(cx - bw / 2) * tile, (cy - bh / 2) * tile, (cx + bw / 2) * tile, (cy + bh / 2) * tile], outline=(0, 160, 0), width=2)
            for cx, cy, bw, bh, _ in pred_boxes:
                draw.rectangle([(cx - bw / 2) * tile, (cy - bh / 2) * tile, (cx + bw / 2) * tile, (cy + bh / 2) * tile], outline=(220, 40, 40), width=2)
            canvas.paste(pil_tile, (i * tile, 0))
    canvas.save(out_path)


def main() -> None:
    parser = argparse.ArgumentParser(description="Entraînement du détecteur de portées page entière")
    parser.add_argument("--train-samples", type=int, default=2400)
    parser.add_argument("--val-samples", type=int, default=300)
    parser.add_argument("--epochs", type=int, default=25)
    parser.add_argument("--batch-size", type=int, default=24)
    parser.add_argument("--lr", type=float, default=1.5e-3)
    parser.add_argument("--seed", type=int, default=20261215)
    parser.add_argument("--workers", type=int, default=min(4, os.cpu_count() or 2))
    parser.add_argument("--openscore-files", type=int, default=60)
    parser.add_argument("--out-dir", type=Path, default=Path("omr_detector_out"))
    args = parser.parse_args()

    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)

    out_dir: Path = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")

    frags = []
    if args.openscore_files > 0:
        frags = load_openscore_fragments(out_dir.parent / "openscore_cache", max_files=args.openscore_files, download=True, seed=args.seed)
        print(f"[detector] OpenScore fragments: {len(frags)}")

    t0 = time.time()
    train_ds = FullPageStaffDataset(args.train_samples, base_seed=args.seed, augment=True, openscore_fragments=frags, workers=args.workers)
    val_ds = FullPageStaffDataset(args.val_samples, base_seed=args.seed + 200_000, augment=True, openscore_fragments=frags, workers=args.workers)
    print(f"[detector] dataset prêt en {time.time() - t0:.1f}s (device={device})")

    train_loader = DataLoader(train_ds, batch_size=args.batch_size, shuffle=True, collate_fn=collate_pages)
    val_loader = DataLoader(val_ds, batch_size=args.batch_size, shuffle=False, collate_fn=collate_pages)

    model = StaffDetectorNet().to(device)
    params = sum(p.numel() for p in model.parameters() if p.requires_grad)
    print(f"[detector] paramètres={params:,}")

    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs, eta_min=args.lr * 0.05)

    best_f1 = -1.0
    best_metrics: Dict[str, float] = {}
    history: List[Dict[str, object]] = []

    for epoch in range(1, args.epochs + 1):
        model.train()
        loss_sum = 0.0
        n_items = 0
        for imgs, tgts, _ in train_loader:
            optimizer.zero_grad(set_to_none=True)
            loss = detector_loss(model(imgs.to(device)), tgts.to(device))
            loss.backward()
            optimizer.step()
            bs = imgs.size(0)
            loss_sum += float(loss.item()) * bs
            n_items += bs
        scheduler.step()

        metrics = evaluate_detector(model, val_loader, device)
        row = {"epoch": epoch, "train_loss": round(loss_sum / max(n_items, 1), 4), **{k: round(v, 4) for k, v in metrics.items()}}
        history.append(row)
        print(f"[ep {epoch:02d}/{args.epochs}] loss={row['train_loss']:.4f} P={metrics['precision']*100:.1f}% R={metrics['recall']*100:.1f}% F1={metrics['f1']*100:.1f}%")

        if metrics["f1"] > best_f1:
            best_f1 = metrics["f1"]
            best_metrics = dict(metrics)
            torch.save({"epoch": epoch, "model": model.state_dict(), "metrics": best_metrics}, out_dir / "best_detector.pt")

    if (out_dir / "best_detector.pt").exists():
        ckpt = torch.load(out_dir / "best_detector.pt", map_location="cpu", weights_only=False)
        model.load_state_dict(ckpt["model"])

    save_detector_preview(model.to(device), val_ds, out_dir / "detector_preview.png", device)

    model_cpu = model.to("cpu").eval()
    dummy = torch.zeros(1, 1, PAGE_INPUT_SIZE, PAGE_INPUT_SIZE, dtype=torch.float32)
    onnx_fp32 = out_dir / "fredonne_staff_detector.onnx"
    export_kwargs = {
        "input_names": ["page_image"],
        "output_names": ["detections"],
        "opset_version": 17,
        "do_constant_folding": True,
    }
    try:
        torch.onnx.export(model_cpu, dummy, str(onnx_fp32), dynamo=False, **export_kwargs)
    except TypeError:
        torch.onnx.export(model_cpu, dummy, str(onnx_fp32), **export_kwargs)
    onnx_info: Dict[str, object] = {"onnx_fp32_bytes": onnx_fp32.stat().st_size}
    try:
        from onnxruntime.quantization import QuantType, quantize_dynamic

        onnx_int8 = out_dir / "fredonne_staff_detector.int8.onnx"
        quantize_dynamic(model_input=str(onnx_fp32), model_output=str(onnx_int8), weight_type=QuantType.QUInt8)
        onnx_info["onnx_int8_bytes"] = onnx_int8.stat().st_size
    except Exception as exc:
        onnx_info["onnx_int8_error"] = str(exc)

    report = {
        "device": str(device),
        "param_count": params,
        "best_metrics": {k: round(v, 5) for k, v in best_metrics.items()},
        "onnx": onnx_info,
        "history": history,
    }
    (out_dir / "detector_metrics.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"[detector] terminé. F1={best_f1*100:.2f}%")


if __name__ == "__main__":
    main()
