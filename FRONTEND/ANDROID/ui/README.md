# Android Frontend — UI Components & Views Architecture

## 1. Overview
The `ui/` directory houses the core user interface implementation of the ALONE Android Device Application. It contains custom hardware-accelerated Canvas views, fluid particle spheres, audio waveform visualizers, dynamic result cards, and theme token bindings.

## 2. Directory Structure
```
frontend/android/ui/
├── AloneLiquidResultCardHelper.kt  # Dynamic expandable card layout animator & binder
├── AssistantScreen.kt              # Compose/View assistant screen container
├── DotParticleSphereView.kt        # 3D interactive dot particle sphere visualizer
├── FullScreenDotMatrixView.kt      # Matrix particle overlay for idle/listening states
├── GeminiBorderGlowView.kt         # Edge-glow shader animation for active processing
├── GeminiWaveformView.kt           # Real-time multi-harmonic audio waveform renderer
├── JarvisExplainerOverlay.kt       # Transparent system overlay for action explanation
├── ResultCardRenderer.kt           # Rich text, web preview & citation card renderer
├── SearchResultActivity.kt         # Dedicated search result container activity
├── VoiceOrb.kt                     # Pulsing reactive voice orb state machine
├── VoiceWave.kt                    # Linear voice frequency indicator
├── WaterBallWaveView.kt            # Physics-based fluid wave fill view
├── chat/                           # Chat bubble renderers, input bars, adapters
├── export/                         # View capture, screenshot & export helpers
├── icon/                           # Dynamic vector icon binders & tinted badges
├── theme/                          # Color palettes, typography & theme controllers
└── visualizer/                     # Multi-channel FFT audio visualizer modules
```

## 3. Key Design Features
- **Fluid Micro-Animations**: Smooth transitions between listening, thinking, and speaking states.
- **Low-Latency Rendering**: Direct custom view invalidation bypassing heavyweight layout passes for audio visualization.
- **Glassmorphic Presentation**: High-contrast dark mode with semi-transparent surfaces and neon border glow.
