import numpy as np

SAMPLE_RATE = 16000
WINDOW_SIZE_MS = 25
HOP_SIZE_MS = 10
N_MELS = 40
N_FFT = 512
TARGET_LENGTH_SEC = 1.0 # 1-second audio clip -> 100 frames

def hz_to_mel(hz):
    return 2595.0 * np.log10(1.0 + hz / 700.0)

def mel_to_hz(mel):
    return 700.0 * (10.0 ** (mel / 2595.0) - 1.0)

def get_mel_filterbank(sr=SAMPLE_RATE, n_fft=N_FFT, n_mels=N_MELS, fmin=20.0, fmax=4000.0):
    mel_min = hz_to_mel(fmin)
    mel_max = hz_to_mel(fmax)
    mel_points = np.linspace(mel_min, mel_max, n_mels + 2)
    hz_points = mel_to_hz(mel_points)
    bin_points = np.floor((n_fft + 1) * hz_points / sr).astype(int)
    
    filterbank = np.zeros((n_mels, int(n_fft // 2 + 1)), dtype=np.float32)
    for m in range(1, n_mels + 1):
        f_m_minus = bin_points[m - 1]
        f_m = bin_points[m]
        f_m_plus = bin_points[m + 1]
        
        for k in range(f_m_minus, f_m):
            if f_m != f_m_minus:
                filterbank[m - 1, k] = (k - f_m_minus) / (f_m - f_m_minus)
        for k in range(f_m, f_m_plus):
            if f_m_plus != f_m:
                filterbank[m - 1, k] = (f_m_plus - k) / (f_m_plus - f_m)
                
    return filterbank

MEL_FILTERBANK = get_mel_filterbank()

def extract_log_mel_spectrogram(audio: np.ndarray, sr: int = SAMPLE_RATE) -> np.ndarray:
    """
    Extracts 40-band log-Mel spectrogram matching the target Android inference implementation.
    Input: 1D audio array (float32, normalized to [-1, 1], 16kHz)
    Output: (100, 40) float32 array
    """
    frame_len = int(SAMPLE_RATE * (WINDOW_SIZE_MS / 1000.0)) # 400 samples
    hop_len = int(SAMPLE_RATE * (HOP_SIZE_MS / 1000.0))      # 160 samples
    target_samples = int(SAMPLE_RATE * TARGET_LENGTH_SEC)    # 16000 samples
    
    # Pad or center-crop to 1 second
    if len(audio) < target_samples:
        pad_width = target_samples - len(audio)
        audio = np.pad(audio, (0, pad_width), mode='constant')
    elif len(audio) > target_samples:
        # Take the most energetic 1-second segment or center slice
        mid = len(audio) // 2
        start = max(0, mid - target_samples // 2)
        audio = audio[start:start + target_samples]
        if len(audio) < target_samples:
            audio = np.pad(audio, (0, target_samples - len(audio)), mode='constant')
            
    # Framing with Hann window
    num_frames = 1 + (target_samples - frame_len) // hop_len # 1 + (16000-400)/160 = 98 ~ 100 frames
    window = np.hanning(frame_len)
    
    frames = []
    for i in range(num_frames):
        start = i * hop_len
        end = start + frame_len
        frame = audio[start:end] * window
        fft_mag = np.abs(np.fft.rfft(frame, n=N_FFT))
        frames.append(fft_mag)
        
    mag_spectrogram = np.array(frames) # (num_frames, 257)
    
    # Apply Mel filterbank
    mel_energies = np.dot(mag_spectrogram, MEL_FILTERBANK.T) # (num_frames, 40)
    log_mel = np.log(mel_energies + 1e-6)
    
    # Pad/crop to exactly 100 frames
    if log_mel.shape[0] < 100:
        pad = 100 - log_mel.shape[0]
        log_mel = np.pad(log_mel, ((0, pad), (0, 0)), mode='edge')
    elif log_mel.shape[0] > 100:
        log_mel = log_mel[:100, :]
        
    # Standard normalization per sample
    mean = np.mean(log_mel)
    std = np.std(log_mel) + 1e-6
    normalized_mel = (log_mel - mean) / std
    
    return normalized_mel.astype(np.float32)

if __name__ == "__main__":
    dummy_audio = np.random.normal(0, 0.1, 16000).astype(np.float32)
    feat = extract_log_mel_spectrogram(dummy_audio)
    print(f"Log-Mel feature shape: {feat.shape}, dtype={feat.dtype}, mean={feat.mean():.4f}, std={feat.std():.4f}")
