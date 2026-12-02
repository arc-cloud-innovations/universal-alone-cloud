"""Device-Aware Model and Tokenizer Loader for ALONE Mistral Advanced Training.
Supports:
- Apple Silicon (MPS Metal Performance Shaders)
- NVIDIA CUDA Multi-GPU & Single-GPU
- CPU fallback
- LoRA / DoRA adapter injection
"""

import os
import torch
from typing import Tuple, Any, Dict

def get_target_device() -> torch.device:
    """Detects available hardware acceleration with precedence: CUDA -> MPS -> CPU."""
    if torch.cuda.is_available():
        return torch.device("cuda")
    elif hasattr(torch.backends, "mps") and torch.backends.mps.is_available():
        return torch.device("mps")
    else:
        return torch.device("cpu")

def get_torch_dtype(device: torch.device, requested_dtype: str = "bfloat16") -> torch.dtype:
    """Selects optimal floating point precision for target device."""
    if device.type == "cuda":
        return torch.bfloat16 if (requested_dtype == "bfloat16" and torch.cuda.is_bf16_supported()) else torch.float16
    elif device.type == "mps":
        # PyTorch MPS reliably supports float16; bfloat16 is supported on recent macOS versions
        return torch.float16
    else:
        return torch.float32

class NativeLinearLoRALayer(torch.nn.Module):
    """Fallback Native LoRA linear layer when peft is not installed."""
    def __init__(self, base_linear: torch.nn.Linear, r: int = 64, lora_alpha: int = 128, dropout: float = 0.05):
        super().__init__()
        self.base_linear = base_linear
        self.base_linear.weight.requires_grad = False
        if self.base_linear.bias is not None:
            self.base_linear.bias.requires_grad = False

        in_features = base_linear.in_features
        out_features = base_linear.out_features
        self.r = r
        self.scaling = lora_alpha / r
        
        self.lora_A = torch.nn.Parameter(torch.zeros((r, in_features), dtype=base_linear.weight.dtype, device=base_linear.weight.device))
        self.lora_B = torch.nn.Parameter(torch.zeros((out_features, r), dtype=base_linear.weight.dtype, device=base_linear.weight.device))
        self.dropout = torch.nn.Dropout(dropout) if dropout > 0.0 else torch.nn.Identity()

        # Kaiming uniform init for A, zero init for B
        torch.nn.init.kaiming_uniform_(self.lora_A, a=5**0.5)
        torch.nn.init.zeros_(self.lora_B)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        base_out = self.base_linear(x)
        lora_out = (self.dropout(x) @ self.lora_A.T @ self.lora_B.T) * self.scaling
        return base_out + lora_out

def apply_native_lora(model: torch.nn.Module, target_modules: list, r: int = 64, alpha: int = 128, dropout: float = 0.05):
    """Recursively replaces targeted linear layers with NativeLinearLoRALayer."""
    trainable_params = 0
    total_params = 0

    for name, module in list(model.named_modules()):
        total_params += sum(p.numel() for p in module.parameters(recurse=False))
        for target in target_modules:
            if name.endswith(target) and isinstance(module, torch.nn.Linear):
                # Retrieve parent module
                parts = name.split(".")
                parent = model
                for p in parts[:-1]:
                    parent = getattr(parent, p)
                
                # Replace with LoRA
                lora_layer = NativeLinearLoRALayer(module, r=r, lora_alpha=alpha, dropout=dropout)
                setattr(parent, parts[-1], lora_layer)
                trainable_params += (lora_layer.lora_A.numel() + lora_layer.lora_B.numel())

    # Freeze base model parameters
    for name, param in model.named_parameters():
        if "lora_" not in name:
            param.requires_grad = False
        else:
            param.requires_grad = True

    print(f"[ModelLoader] Injected Native LoRA (r={r}, alpha={alpha}). Trainable params: {trainable_params:,} ({trainable_params/total_params*100:.2f}% of {total_params:,})")

def load_mistral_model_and_tokenizer(
    model_name_or_path: str = "mistralai/Mistral-7B-Instruct-v0.3",
    lora_config: Dict[str, Any] = None,
    device: torch.device = None
) -> Tuple[Any, Any]:
    """Loads Mistral model and tokenizer, configuring hardware acceleration and LoRA."""
    from transformers import AutoTokenizer, AutoModelForCausalLM

    if device is None:
        device = get_target_device()

    dtype = get_torch_dtype(device)
    print(f"[ModelLoader] Initializing Mistral on device: {device} ({dtype})")

    # Load Tokenizer
    tokenizer = AutoTokenizer.from_pretrained(
        model_name_or_path,
        use_fast=True,
        trust_remote_code=True
    )
    if tokenizer.pad_token is None:
        tokenizer.pad_token = tokenizer.eos_token

    # Load Base Model
    model = AutoModelForCausalLM.from_pretrained(
        model_name_or_path,
        torch_dtype=dtype,
        trust_remote_code=True,
        low_cpu_mem_usage=True
    )

    # Inject LoRA Adapters if enabled
    if lora_config and lora_config.get("enabled", True):
        r = lora_config.get("r", 64)
        alpha = lora_config.get("lora_alpha", 128)
        dropout = lora_config.get("lora_dropout", 0.05)
        targets = lora_config.get("target_modules", ["q_proj", "k_proj", "v_proj", "o_proj"])

        try:
            from peft import LoraConfig, get_peft_model, TaskType
            peft_config = LoraConfig(
                task_type=TaskType.CAUSAL_LM,
                r=r,
                lora_alpha=alpha,
                lora_dropout=dropout,
                target_modules=targets,
                bias="none"
            )
            model = get_peft_model(model, peft_config)
            print("[ModelLoader] LoRA adapters configured via Hugging Face PEFT.")
        except ImportError:
            print("[ModelLoader] PEFT package not found; using ALONE high-performance Native LoRA injection.")
            apply_native_lora(model, target_modules=targets, r=r, alpha=alpha, dropout=dropout)

    model.to(device)
    return model, tokenizer
