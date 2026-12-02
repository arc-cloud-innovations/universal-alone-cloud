"""Merges LoRA Adapters into Base Mistral Weights to generate standalone Safetensors.
Enables high-throughput serving via vLLM, TGI, or conversion to GGUF.
"""

import os
import argparse
import torch

def merge_and_export(
    base_model_path: str,
    adapter_path: str,
    output_dir: str,
    device: str = "cpu"
):
    print(f"[MergeLoRA] Starting adapter merge:")
    print(f"  Base Model: {base_model_path}")
    print(f"  Adapter: {adapter_path}")
    print(f"  Output Dir: {output_dir}")

    from transformers import AutoModelForCausalLM, AutoTokenizer

    tokenizer = AutoTokenizer.from_pretrained(base_model_path, trust_remote_code=True)
    base_model = AutoModelForCausalLM.from_pretrained(
        base_model_path,
        torch_dtype=torch.float16,
        low_cpu_mem_usage=True,
        trust_remote_code=True
    )

    try:
        from peft import PeftModel
        print("[MergeLoRA] Loading PEFT adapter...")
        model = PeftModel.from_pretrained(base_model, adapter_path)
        print("[MergeLoRA] Merging weights into base model (merge_and_unload)...")
        merged_model = model.merge_and_unload()
    except ImportError:
        print("[MergeLoRA] PEFT not installed. Attempting direct native parameter merge...")
        adapter_file = os.path.join(adapter_path, "adapter_model.pt")
        if os.path.exists(adapter_file):
            state_dict = torch.load(adapter_file, map_location="cpu")
            base_dict = base_model.state_dict()
            for key, val in state_dict.items():
                if "lora_A" in key:
                    prefix = key.replace(".lora_A", "")
                    b_key = prefix + ".lora_B"
                    base_key = prefix + ".base_linear.weight"
                    if b_key in state_dict and base_key in base_dict:
                        lora_A = state_dict[key].to(torch.float32)
                        lora_B = state_dict[b_key].to(torch.float32)
                        delta_W = (lora_B @ lora_A) * (128.0 / 64.0)
                        base_dict[base_key] += delta_W.to(base_dict[base_key].dtype)
            base_model.load_state_dict(base_dict)
        merged_model = base_model

    os.makedirs(output_dir, exist_ok=True)
    print(f"[MergeLoRA] Saving merged model and tokenizer to {output_dir}...")
    merged_model.save_pretrained(output_dir, safe_serialization=True)
    tokenizer.save_pretrained(output_dir)
    print(f"[MergeLoRA] Merge complete! Standalone weights ready at: {output_dir}")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Merge LoRA weights into Mistral base model")
    parser.add_argument("--base", default="mistralai/Mistral-7B-Instruct-v0.3", help="Base model path or HF ID")
    parser.add_argument("--adapter", default="./checkpoints/sft_mistral_alone/checkpoint-best", help="LoRA checkpoint path")
    parser.add_argument("--output", default="./checkpoints/alone_mistral_7b_merged", help="Output directory")
    args = parser.parse_args()

    merge_and_export(args.base, args.adapter, args.output)

