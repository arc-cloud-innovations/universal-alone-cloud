import os
import csv
import random
import soundfile as sf
import numpy as np
import torch
import torch.nn as nn
import torch.optim as optim
from torch.utils.data import Dataset, DataLoader

import sys
sys.path.append(os.path.abspath("."))
from ALONE_KWS.preprocessing.features import extract_log_mel_spectrogram
from ALONE_KWS.training.models import SmallCNNKWS, DSCNNKWS

LABEL_MAP = {
    "ALONE": 0,
    "UNKNOWN": 1,
    "BACKGROUND": 2
}

class KWSDataset(Dataset):
    def __init__(self, manifest_csv: str, augment: bool = False):
        self.samples = []
        self.augment = augment
        with open(manifest_csv, "r") as f:
            reader = csv.DictReader(f)
            for row in reader:
                self.samples.append(row)
                
    def __len__(self):
        return len(self.samples)
        
    def __getitem__(self, idx):
        row = self.samples[idx]
        file_path = row["file_path"]
        label_str = row["label"]
        label = LABEL_MAP[label_str]
        
        audio, sr = sf.read(file_path, dtype="float32")
        
        # Audio Augmentation during training:
        if self.augment:
            # 1. Random gain / volume variation (+- 4dB)
            gain = random.uniform(0.7, 1.3)
            audio = audio * gain
            # 2. Add light random Gaussian noise / jitter
            if random.random() < 0.5:
                noise_amp = random.uniform(0.001, 0.01)
                audio = audio + np.random.normal(0, noise_amp, len(audio)).astype(np.float32)
            # 3. Random time shift
            if random.random() < 0.4 and len(audio) > 1000:
                shift = random.randint(-800, 800)
                audio = np.roll(audio, shift)
                
        feat = extract_log_mel_spectrogram(audio, sr=16000) # (100, 40)
        feat_tensor = torch.tensor(feat, dtype=torch.float32).unsqueeze(0) # (1, 100, 40)
        return feat_tensor, torch.tensor(label, dtype=torch.long)

def train_model(model_name: str, num_epochs: int = 15, lr: float = 0.003):
    print(f"\n==========================================")
    print(f"Starting Training: {model_name}")
    print(f"==========================================")
    
    device = torch.device("cpu")
    
    train_dataset = KWSDataset("ALONE_KWS/manifests/train.csv", augment=True)
    val_dataset = KWSDataset("ALONE_KWS/manifests/val.csv", augment=False)
    
    train_loader = DataLoader(train_dataset, batch_size=16, shuffle=True)
    val_loader = DataLoader(val_dataset, batch_size=16, shuffle=False)
    
    if model_name == "SmallCNN":
        model = SmallCNNKWS(num_classes=3).to(device)
    elif model_name == "DSCNN":
        model = DSCNNKWS(num_classes=3).to(device)
    else:
        raise ValueError(f"Unknown model {model_name}")
        
    # Calculate class weights for imbalance: ALONE (35), UNKNOWN (150), BACKGROUND (12)
    # Give higher weight to ALONE and BACKGROUND to prevent UNKNOWN bias
    class_weights = torch.tensor([4.0, 1.0, 5.0], dtype=torch.float32).to(device)
    criterion = nn.CrossEntropyLoss(weight=class_weights)
    optimizer = optim.AdamW(model.parameters(), lr=lr, weight_decay=1e-4)
    scheduler = optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=num_epochs)
    
    best_val_acc = 0.0
    best_state_dict = None
    
    for epoch in range(1, num_epochs + 1):
        model.train()
        total_loss = 0.0
        correct = 0
        total = 0
        
        for feats, labels in train_loader:
            feats, labels = feats.to(device), labels.to(device)
            optimizer.zero_grad()
            outputs = model(feats)
            loss = criterion(outputs, labels)
            loss.backward()
            optimizer.step()
            
            total_loss += loss.item() * len(labels)
            preds = outputs.argmax(dim=1)
            correct += (preds == labels).sum().item()
            total += len(labels)
            
        scheduler.step()
        train_loss = total_loss / total
        train_acc = correct / total
        
        # Validation
        model.eval()
        v_loss = 0.0
        v_correct = 0
        v_total = 0
        with torch.no_grad():
            for feats, labels in val_loader:
                feats, labels = feats.to(device), labels.to(device)
                outputs = model(feats)
                loss = criterion(outputs, labels)
                v_loss += loss.item() * len(labels)
                preds = outputs.argmax(dim=1)
                v_correct += (preds == labels).sum().item()
                v_total += len(labels)
                
        val_loss = v_loss / v_total
        val_acc = v_correct / v_total
        
        if val_acc > best_val_acc:
            best_val_acc = val_acc
            best_state_dict = model.state_dict()
            
        if epoch % 3 == 0 or epoch == num_epochs:
            print(f"Epoch [{epoch:02d}/{num_epochs:02d}] Train Loss: {train_loss:.4f} Acc: {train_acc*100:.1f}% | Val Loss: {val_loss:.4f} Acc: {val_acc*100:.1f}%")
            
    # Save best model
    out_path = f"ALONE_KWS/models/{model_name.lower()}_best.pth"
    torch.save(best_state_dict, out_path)
    print(f"Saved best {model_name} model (Val Acc: {best_val_acc*100:.2f}%) to {out_path}")
    return out_path

if __name__ == "__main__":
    train_model("SmallCNN", num_epochs=15, lr=0.003)
    train_model("DSCNN", num_epochs=15, lr=0.003)
