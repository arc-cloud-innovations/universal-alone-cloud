import torch
import torch.nn as nn

import sys
sys.path.append(".")
from ALONE_KWS.training.models import SmallCNNKWS

def export_to_onnx():
    device = torch.device("cpu")
    model = SmallCNNKWS(num_classes=3)
    model.load_state_dict(torch.load("ALONE_KWS/models/smallcnn_best.pth", map_location=device))
    model.eval()

    dummy_input = torch.randn(1, 1, 100, 40, dtype=torch.float32)
    output_onnx_path = "ALONE_KWS/export/alone_kws_smallcnn.onnx"
    
    torch.onnx.export(
        model,
        dummy_input,
        output_onnx_path,
        export_params=True,
        opset_version=13,
        do_constant_folding=True,
        input_names=["input_spectrogram"],
        output_names=["logits"],
        dynamic_axes={"input_spectrogram": {0: "batch_size"}, "logits": {0: "batch_size"}}
    )
    print(f"Exported ONNX model successfully to {output_onnx_path}")
    
    # Also copy to Android assets
    android_assets_dir = "FRONTEND/ANDROID/alone/app/src/main/assets/kws"
    import os
    os.makedirs(android_assets_dir, exist_ok=True)
    android_onnx_path = os.path.join(android_assets_dir, "alone_kws.onnx")
    import shutil
    shutil.copyfile(output_onnx_path, android_onnx_path)
    print(f"Copied ONNX model to Android assets at {android_onnx_path}")

if __name__ == "__main__":
    export_to_onnx()
