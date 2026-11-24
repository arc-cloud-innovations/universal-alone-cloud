"""Unit tests for ALONE Live Voice Wave Interface."""

import os
import pytest
import tkinter as tk
from app.core.state import AssistantState
from ui.floating_orb.wave_state import WaveState, map_assistant_state_to_wave
from ui.floating_orb.wave_animation import WaveAnimationEngine
from ui.floating_orb.alone_wave import AloneLiveVoiceWave
from ui.floating_orb.floating_window import FloatingWaveWindow
from app.voice.audio_visualizer import get_audio_visualizer


@pytest.fixture(scope="module")
def tk_root():
    """Headless/test Tk root window."""
    try:
        root = tk.Tk()
        root.withdraw()
        yield root
        root.destroy()
    except Exception as e:
        pytest.skip(f"Tkinter display not available: {e}")


def test_wave_state_mapping():
    """Verifies that AssistantState maps accurately to WaveState."""
    assert map_assistant_state_to_wave(AssistantState.IDLE) == WaveState.IDLE
    assert map_assistant_state_to_wave(AssistantState.LISTENING) == WaveState.LISTENING
    assert map_assistant_state_to_wave(AssistantState.THINKING) == WaveState.THINKING
    assert map_assistant_state_to_wave(AssistantState.EXECUTING) == WaveState.WORKING
    assert map_assistant_state_to_wave(AssistantState.RESPONDING) == WaveState.SPEAKING
    assert map_assistant_state_to_wave(AssistantState.SLEEPING) == WaveState.SLEEPING
    assert map_assistant_state_to_wave(AssistantState.ERROR) == WaveState.ERROR


def test_wave_animation_engine_layers():
    """Verifies that the math engine generates 4 layered curves with proper coordinates."""
    engine = WaveAnimationEngine(sample_points=32)
    engine.update(dt=0.05)

    layers = engine.compute_wave_layers(
        center_x=100.0,
        center_y=100.0,
        base_radius=40.0,
        state=WaveState.IDLE
    )

    assert "purple" in layers
    assert "pink" in layers
    assert "orange" in layers
    assert "white" in layers

    # Check coordinate point counts
    assert len(layers["purple"]) == 33
    assert len(layers["pink"]) == 33
    assert len(layers["orange"]) == 33
    assert len(layers["white"]) == 33

    # Points should encircle the center roughly within radius bounds
    for x, y in layers["purple"]:
        dist = ((x - 100.0) ** 2 + (y - 100.0) ** 2) ** 0.5
        assert 25.0 <= dist <= 75.0


def test_audio_reactivity_scales_wave():
    """Verifies that increasing audio level increases wave amplitude."""
    engine = WaveAnimationEngine(sample_points=16)
    
    # 1. Idle quiet wave
    engine.set_audio_level(0.0)
    for _ in range(5):
        engine.update(dt=0.05)
    layers_quiet = engine.compute_wave_layers(100.0, 100.0, 40.0, WaveState.LISTENING)
    quiet_radius = ((layers_quiet["purple"][0][0] - 100.0) ** 2 + (layers_quiet["purple"][0][1] - 100.0) ** 2) ** 0.5

    # 2. Loud energetic wave
    engine.set_audio_level(1.0)
    for _ in range(15):
        engine.update(dt=0.05)
    layers_loud = engine.compute_wave_layers(100.0, 100.0, 40.0, WaveState.LISTENING)
    loud_radius = ((layers_loud["purple"][0][0] - 100.0) ** 2 + (layers_loud["purple"][0][1] - 100.0) ** 2) ** 0.5

    # Loud radius must be significantly higher due to audio amplitude scaling
    assert loud_radius > quiet_radius


def test_audio_visualizer_singleton_and_dispatch():
    """Tests AudioVisualizer event emission."""
    viz = get_audio_visualizer()
    received = []

    def on_level(lvl):
        received.append(lvl)

    viz.add_listener(on_level)
    viz.emit_level(0.75)
    assert 0.75 in received
    assert viz.current_level == 0.75

    viz.remove_listener(on_level)
    viz.emit_level(0.1)
    # Listener removed, should not receive new value
    assert 0.1 not in received


def test_alone_live_voice_wave_component(tk_root):
    """Tests AloneLiveVoiceWave state changes and mode expansion."""
    wave = AloneLiveVoiceWave(master=tk_root)
    assert wave.wave_state == WaveState.IDLE
    assert wave.is_expanded is False

    # Setting LISTENING should auto-expand the wave
    wave.set_state(WaveState.LISTENING, "Listening to voice...")
    assert wave.wave_state == WaveState.LISTENING
    assert wave.is_expanded is True
    assert wave.status_text == "Listening to voice..."

    # Setting SLEEPING should collapse back
    wave.set_state(WaveState.SLEEPING)
    assert wave.wave_state == WaveState.SLEEPING
    assert wave.is_expanded is False

    # Test toggle_expand
    wave.toggle_expand()
    assert wave.is_expanded is True
    wave.toggle_expand()
    assert wave.is_expanded is False

    wave.destroy()


def test_floating_window_position_persistence(tk_root, tmp_path):
    """Tests window position load and save."""
    test_state_file = str(tmp_path / "ui_state.json")
    
    # Temporarily point to tmp_path
    orig_file = FloatingWaveWindow.STATE_FILE
    FloatingWaveWindow.STATE_FILE = test_state_file
    try:
        win = FloatingWaveWindow(master=tk_root)
        win.pos_x = 123
        win.pos_y = 456
        win.save_position()

        # Check that file was created
        assert os.path.exists(test_state_file)

        # Reopen and check loaded position
        win2 = FloatingWaveWindow(master=tk_root)
        assert win2.pos_x == 123
        assert win2.pos_y == 456
        win.destroy()
        win2.destroy()
    finally:
        FloatingWaveWindow.STATE_FILE = orig_file
