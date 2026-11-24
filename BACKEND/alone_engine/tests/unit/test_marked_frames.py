import pytest
from app.ai.intent import RuleBasedIntentDetector
from app.ui_control.marked_frames import MarkedFrameEngine, ScreenFrame


def test_marked_frame_intent_detection():
    # User's exact prompt example: "use Truf cads"
    res1 = RuleBasedIntentDetector.detect("use Truf cads")
    assert res1 is not None
    assert res1.tool_name == "marked_frame_control"
    assert "truf cads" in res1.parameters.get("target", "").lower()

    # "open Truf Cards"
    res2 = RuleBasedIntentDetector.detect("open Truf Cards")
    assert res2 is not None
    assert res2.tool_name == "marked_frame_control"
    assert "truf cards" in res2.parameters.get("target", "").lower()

    # "get Truf Cards"
    res3 = RuleBasedIntentDetector.detect("get Truf Cards")
    assert res3 is not None
    assert res3.tool_name == "marked_frame_control"

    # "click Arcade"
    res4 = RuleBasedIntentDetector.detect("click Arcade")
    assert res4 is not None
    assert res4.tool_name == "marked_frame_control"
    assert "arcade" in res4.parameters.get("target", "").lower()

    # "click frame 5"
    res5 = RuleBasedIntentDetector.detect("click frame 5")
    assert res5 is not None
    assert res5.tool_name == "marked_frame_control"
    assert res5.parameters.get("target") == "5"

    # "mark the screen"
    res6 = RuleBasedIntentDetector.detect("mark the screen")
    assert res6 is not None
    assert res6.tool_name == "mark_screen_tools"


def test_marked_frame_fuzzy_matching():
    frames = [
        ScreenFrame(index=1, title="Discover", full_text="Discover", bounds={"x": 10, "y": 150, "width": 100, "height": 30}, center=(60, 165), role="sidebar_item"),
        ScreenFrame(index=2, title="Arcade", full_text="Arcade", bounds={"x": 10, "y": 190, "width": 100, "height": 30}, center=(60, 205), role="sidebar_item"),
        ScreenFrame(index=3, title="Create", full_text="Create", bounds={"x": 10, "y": 230, "width": 100, "height": 30}, center=(60, 245), role="sidebar_item"),
        ScreenFrame(index=4, title="Balatro+", full_text="Apple Arcade Balatro+ When Poker Meets Solitaire Get", bounds={"x": 300, "y": 200, "width": 400, "height": 300}, center=(500, 350), action_button_center=(680, 220), action_button_label="Get", role="card"),
        ScreenFrame(index=5, title="The Art of War: Card Game", full_text="The Art of War: Card Game Non collectible tactical game Get", bounds={"x": 750, "y": 200, "width": 400, "height": 300}, center=(950, 350), action_button_center=(1130, 220), action_button_label="Get", role="card"),
        ScreenFrame(index=6, title="Truf Cards", full_text="Truf Cards A fresh trick-taking card game Get", bounds={"x": 750, "y": 550, "width": 400, "height": 200}, center=(950, 650), action_button_center=(1130, 560), action_button_label="Get", role="card"),
    ]

    # Typo match: "use Truf cads" -> "Truf Cards"
    match1 = MarkedFrameEngine.find_frame_by_query("use Truf cads", frames)
    assert match1 is not None
    frame1, score1 = match1
    assert frame1.title == "Truf Cards"
    assert frame1.index == 6
    assert score1 >= 0.85

    # Substring match: "open Balatro"
    match2 = MarkedFrameEngine.find_frame_by_query("open Balatro", frames)
    assert match2 is not None
    frame2, _ = match2
    assert "Balatro" in frame2.title

    # Exact number match: "frame 5"
    match3 = MarkedFrameEngine.find_frame_by_query("frame 5", frames)
    assert match3 is not None
    frame3, _ = match3
    assert frame3.index == 5
    assert frame3.title == "The Art of War: Card Game"

    # Action button detection on card frame
    assert frame1.action_button_center == (1130, 560)
    assert frame1.action_button_label == "Get"
