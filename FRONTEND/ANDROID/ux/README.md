# Android Frontend — UX Design Tokens & Resource Architecture

## 1. Overview
The `ux/` directory centralizes all interaction design resources, XML layout hierarchies, vector drawables, custom fonts, animation definitions, and design system tokens for the ALONE Android Device Application.

## 2. Directory Structure
```
frontend/android/ux/
├── layouts/                # XML screen hierarchies (activity_main, assistant overlay, cards)
├── drawables/              # 90+ vector assets, glassmorphic card shapes, gradients, icons
├── fonts/                  # Custom typography families (Outfit, Inter, Space Grotesk)
├── design_tokens/          # Colors (dark/light themes), dimensions, styles, strings
└── accessibility/          # Accessibility service XML configs and window overlay flags
```

## 3. UX Design Principles
- **Touch Targets & Ergonomics**: Minimum 48dp interactive areas aligned with thumb reach zones.
- **Ambient Feedback**: Visual states (idle, listening, thinking, executing, speaking) signaled by border glows and particle transitions.
- **System Overlay Integration**: Floats seamlessly above active applications without stealing window focus.
