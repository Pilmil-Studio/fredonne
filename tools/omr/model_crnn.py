"""Modèle CRNN léger (CNN préservant l'axe vertical + BiLSTM + CTC) et export ONNX."""

from pathlib import Path

import torch
import torch.nn as nn

INPUT_HEIGHT = 128
DOWNSAMPLE_W = 4  # Deux MaxPool2d(2, 2) en largeur : T = W // 4


class OmrCrnn(nn.Module):
    """
    Encodeur convolutif + BiLSTM pour reconnaissance de portée monophonique par perte CTC.

    Entrée : `(B, 1, 128, W)` flottant dans `[0, 1]` (0 = papier, 1 = encre), `W` multiple de 4.
    Sortie : logits `(B, W // 4, num_classes)`.
    """

    def __init__(self, num_classes: int, hidden_size: int = 192, dropout: float = 0.2) -> None:
        super().__init__()
        self.num_classes = num_classes
        self.cnn = nn.Sequential(
            # 128 x W -> 64 x W/2
            nn.Conv2d(1, 32, kernel_size=3, padding=1, bias=False),
            nn.BatchNorm2d(32),
            nn.ReLU(inplace=True),
            nn.MaxPool2d(kernel_size=(2, 2), stride=(2, 2)),
            # 64 x W/2 -> 32 x W/4
            nn.Conv2d(32, 64, kernel_size=3, padding=1, bias=False),
            nn.BatchNorm2d(64),
            nn.ReLU(inplace=True),
            nn.MaxPool2d(kernel_size=(2, 2), stride=(2, 2)),
            # 32 x W/4 -> 16 x W/4
            nn.Conv2d(64, 128, kernel_size=3, padding=1, bias=False),
            nn.BatchNorm2d(128),
            nn.ReLU(inplace=True),
            nn.MaxPool2d(kernel_size=(2, 1), stride=(2, 1)),
            # 16 x W/4 -> 8 x W/4 (préserve 8 bandes verticales pour la hauteur des notes)
            nn.Conv2d(128, 128, kernel_size=3, padding=1, bias=False),
            nn.BatchNorm2d(128),
            nn.ReLU(inplace=True),
            nn.MaxPool2d(kernel_size=(2, 1), stride=(2, 1)),
            # Raffinement contextuel horizontal/vertical
            nn.Conv2d(128, 128, kernel_size=3, padding=1, bias=False),
            nn.BatchNorm2d(128),
            nn.ReLU(inplace=True),
        )
        # 128 canaux * 8 bandes verticales = 1024 caractéristiques par tranche temporelle
        self.proj = nn.Sequential(
            nn.Linear(128 * 8, 256),
            nn.LayerNorm(256),
            nn.ReLU(inplace=True),
            nn.Dropout(dropout),
        )
        self.rnn = nn.LSTM(
            input_size=256,
            hidden_size=hidden_size,
            num_layers=2,
            bidirectional=True,
            batch_first=True,
            dropout=dropout,
        )
        self.head = nn.Linear(hidden_size * 2, num_classes)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        feat = self.cnn(x)  # (B, 128, 8, W/4)
        # (B, W/4, 128, 8) -> (B, W/4, 1024) en ordre canal-puis-hauteur
        seq = feat.permute(0, 3, 1, 2).flatten(2)
        seq = self.proj(seq)
        seq, _ = self.rnn(seq)
        return self.head(seq)


def count_parameters(model: nn.Module) -> int:
    return sum(p.numel() for p in model.parameters() if p.requires_grad)


def export_onnx(model: OmrCrnn, onnx_path: Path, opset: int = 17) -> None:
    """Exporte le modèle en ONNX avec axes dynamiques (lot et largeur de portée)."""
    model.eval()
    cpu_model = model.to("cpu")
    dummy = torch.zeros((1, 1, INPUT_HEIGHT, 512), dtype=torch.float32)
    onnx_path.parent.mkdir(parents=True, exist_ok=True)
    export_kwargs = {
        "export_params": True,
        "opset_version": opset,
        "do_constant_folding": True,
        "input_names": ["staff_image"],
        "output_names": ["logits"],
        "dynamic_axes": {
            "staff_image": {0: "batch", 3: "width"},
            "logits": {0: "batch", 1: "time"},
        },
    }
    try:
        # PyTorch >= 2.5 accepte dynamo=False pour garder l'export TorchScript compatible LSTM dynamique.
        torch.onnx.export(cpu_model, dummy, str(onnx_path), dynamo=False, **export_kwargs)
    except TypeError:
        torch.onnx.export(cpu_model, dummy, str(onnx_path), **export_kwargs)
