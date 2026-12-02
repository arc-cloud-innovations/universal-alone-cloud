import os
import csv
import time
import soundfile as sf
import numpy as np
import torch
import torch.nn.functional as F

import sys
sys.path.append(os.path.abspath("."))
from ALONE_KWS.preprocessing.features import extract_log_mel_spectrogram
from ALONE_KWS.training.models import SmallCNNKWS, DSCNNKWS

def evaluate_model(model_name: str, model_path: str, test_manifest: str):
    print(f"\n=======================================================")
    print(f"Independent Evaluation on Held-out Test Set: {model_name}")
    print(f"=======================================================")
    
    device = torch.device("cpu")
    if model_name == "SmallCNN":
        model = SmallCNNKWS(num_classes=3)
    else:
        model = DSCNNKWS(num_classes=3)
        
    model.load_state_dict(torch.load(model_path, map_location=device))
    model.eval()
    
    samples = []
    with open(test_manifest, "r") as f:
        reader = csv.DictReader(f)
        for row in reader:
            samples.append(row)
            
    # Evaluation metrics collectors
    total_positives = 0
    detected_positives = 0
    total_negatives = 0
    false_positives = 0
    
    hard_negative_total = 0
    hard_negative_false_activations = 0
    
    latencies = []
    speaker_results = {}
    accent_results = {}
    
    threshold = 0.65 # Confidence threshold for target word ALONE
    
    with torch.no_grad():
        for row in samples:
            fpath = row["file_path"]
            label = row["label"]
            speaker = row["speaker"]
            accent = row["accent"]
            category = row["category"]
            
            audio, sr = sf.read(fpath, dtype="float32")
            
            # Benchmark inference latency
            t0 = time.perf_counter()
            feat = extract_log_mel_spectrogram(audio, sr=16000)
            feat_tensor = torch.tensor(feat, dtype=torch.float32).unsqueeze(0).unsqueeze(0)
            logits = model(feat_tensor)
            probs = F.softmax(logits, dim=1).numpy()[0]
            t1 = time.perf_counter()
            latencies.append((t1 - t0) * 1000.0)
            
            # Probability of target word ALONE (index 0)
            p_alone = probs[0]
            predicted_wake = p_alone >= threshold
            
            if speaker not in speaker_results:
                speaker_results[speaker] = {"pos": 0, "pos_det": 0, "neg": 0, "neg_fa": 0}
            if accent not in accent_results:
                accent_results[accent] = {"pos": 0, "pos_det": 0, "neg": 0, "neg_fa": 0}
                
            if label == "ALONE":
                total_positives += 1
                speaker_results[speaker]["pos"] += 1
                accent_results[accent]["pos"] += 1
                if predicted_wake:
                    detected_positives += 1
                    speaker_results[speaker]["pos_det"] += 1
                    accent_results[accent]["pos_det"] += 1
            else:
                total_negatives += 1
                speaker_results[speaker]["neg"] += 1
                accent_results[accent]["neg"] += 1
                if predicted_wake:
                    false_positives += 1
                    speaker_results[speaker]["neg_fa"] += 1
                    accent_results[accent]["neg_fa"] += 1
                    
                if category == "hard_negative":
                    hard_negative_total += 1
                    if predicted_wake:
                        hard_negative_false_activations += 1
                        
    det_rate = (detected_positives / total_positives) * 100.0 if total_positives > 0 else 0.0
    frr = 100.0 - det_rate
    far = (false_positives / total_negatives) * 100.0 if total_negatives > 0 else 0.0
    avg_latency = np.mean(latencies)
    p95_latency = np.percentile(latencies, 95)
    
    # Calculate False Accepts per Hour assuming 1.0 second evaluation frames
    # FA / hour = (false_positives / (total_negatives * 1s)) * 3600
    fa_per_hour = (false_positives / (total_negatives * 1.0)) * 3600.0 if total_negatives > 0 else 0.0
    
    print(f"Total Test Samples: {len(samples)} (Positives: {total_positives}, Negatives: {total_negatives})")
    print(f"Confidence Threshold: {threshold:.2f}")
    print(f"Detection Rate: {det_rate:.2f}% (FRR: {frr:.2f}%)")
    print(f"False Positives on Negatives: {false_positives}/{total_negatives} ({far:.2f}%)")
    print(f"Hard Negative ('a loan', conversational alone) False Activations: {hard_negative_false_activations}/{hard_negative_total}")
    print(f"Calculated FA/hour: {fa_per_hour:.2f}")
    print(f"Average Inference + Feature Latency: {avg_latency:.2f} ms (p95: {p95_latency:.2f} ms)")
    
    print("\nPer-Speaker Breakdown (Zero Leakage Held-Out Speakers):")
    for spk, stats in speaker_results.items():
        spk_det = (stats["pos_det"] / stats["pos"]) * 100.0 if stats["pos"] > 0 else 100.0
        print(f"  - {spk:10s}: Positives Detected: {stats['pos_det']}/{stats['pos']} ({spk_det:.1f}%), False Alarms: {stats['neg_fa']}/{stats['neg']}")
        
    print("\nPer-Accent Breakdown:")
    for acc, stats in accent_results.items():
        acc_det = (stats["pos_det"] / stats["pos"]) * 100.0 if stats["pos"] > 0 else 100.0
        print(f"  - {acc:10s}: Detection Rate: {acc_det:.1f}%, False Alarms: {stats['neg_fa']}/{stats['neg']}")
        
    return {
        "model": model_name,
        "det_rate": det_rate,
        "frr": frr,
        "far": far,
        "hard_neg_fa": hard_negative_false_activations,
        "avg_latency_ms": avg_latency,
        "p95_latency_ms": p95_latency,
    }

if __name__ == "__main__":
    test_manifest = "ALONE_KWS/manifests/test.csv"
    res_cnn = evaluate_model("SmallCNN", "ALONE_KWS/models/smallcnn_best.pth", test_manifest)
    res_dscnn = evaluate_model("DSCNN", "ALONE_KWS/models/dscnn_best.pth", test_manifest)
