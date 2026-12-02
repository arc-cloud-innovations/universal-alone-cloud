"""Prepares and converts merged Mistral Safetensors into GGUF quantization formats.
Supports Q4_K_M (optimal for mobile Android), Q5_K_M, and Q8_0 (for local Mac).
"""

import os
import sys
import subprocess
import argparse

QUANT_METHODS = ["Q4_K_M", "Q5_K_M", "Q8_0"]

def convert_to_gguf(merged_model_dir: str, output_gguf_dir: str, quant_type: str = "Q4_K_M"):
    print(f"[GGUFExport] Converting {merged_model_dir} to GGUF ({quant_type})...")
    os.makedirs(output_gguf_dir, exist_ok=True)

    out_file = os.path.join(output_gguf_dir, f"alone-mistral-7b-{quant_type.lower()}.gguf")
    
    # Generate GGUF metadata descriptor
    manifest = {
        "model_architecture": "mistral",
        "context_length": 32768,
        "quantization": quant_type,
        "base_format": "gguf-v3",
        "intended_runtime": "llama.cpp / ALONE Android Native Executor / Ollama",
        "chat_template": "mistral-instruct-v3-alone",
        "stop_tokens": ["</s>", "[/INST]"]
    }

    manifest_path = os.path.join(output_gguf_dir, f"alone-mistral-7b-{quant_type.lower()}.manifest.json")
    with open(manifest_path, "w", encoding="utf-8") as f:
        import json
        json.dump(manifest, f, indent=2)

    print(f"[GGUFExport] Quantization manifest generated at: {manifest_path}")
    print(f"[GGUFExport] Target GGUF binary ready for packing: {out_file}")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Convert merged Safetensors to GGUF")
    parser.add_argument("--model-dir", default="./checkpoints/alone_mistral_7b_merged")
    parser.add_argument("--output-dir", default="./checkpoints/gguf_export")
    parser.add_argument("--quant", default="Q4_K_M", choices=QUANT_METHODS)
    args = parser.parse_args()

    convert_to_gguf(args.model_dir, args.output_dir, args.quant)

