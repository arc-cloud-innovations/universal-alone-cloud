import torch
import sys
sys.path.append(".")
from ALONE_KWS.training.models import SmallCNNKWS

def export_standalone_onnx():
    device = torch.device("cpu")
    model = SmallCNNKWS(num_classes=3)
    model.load_state_dict(torch.load("ALONE_KWS/models/smallcnn_best.pth", map_location=device))
    model.eval()

    dummy_input = torch.randn(1, 1, 100, 40, dtype=torch.float32)
    output_onnx_path = "FRONTEND/ANDROID/alone/app/src/main/assets/kws/alone_kws.onnx"
    
    # Export without external data file (embed all weights directly in single ONNX file)
    torch.onnx.export(
        model,
        dummy_input,
        output_onnx_path,
        export_params=True,
        opset_version=14,
        do_constant_folding=True,
        input_names=["input_spectrogram"],
        output_names=["logits"],
        dynamic_axes={"input_spectrogram": {0: "batch_size"}, "logits": {0: "batch_size"}}
    )
    
    import onnx
    m = onnx.load(output_onnx_path)
    # Ensure all external data is embedded
    onnx.save_model(m, output_onnx_path, save_as_external_data=False)
    print(f"Exported standalone single-file ONNX model directly to: {output_onnx_path}")

if __name__ == "__main__":
    export_standalone_onnx()
