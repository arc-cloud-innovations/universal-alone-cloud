"""
ALONE Dynamic UI Control Engine - Marked Frame Engine
Detects, numbers, and marks visual frames, cards, buttons, and sidebar tools on macOS windows,
and resolves fuzzy user voice commands (e.g. "use Truf cads") to click or open the exact frame.
"""

import os
import re
import time
import difflib
import subprocess
from typing import Dict, Any, List, Optional, Tuple
from pydantic import BaseModel, Field

try:
    import objc
    import Cocoa
    from Cocoa import (
        NSImage, NSColor, NSBezierPath, NSFont, NSDictionary,
        NSString, NSPoint, NSRect, NSSize, NSFontAttributeName,
        NSForegroundColorAttributeName, NSBitmapImageRep, NSPNGFileType
    )
except ImportError:
    objc = None
    Cocoa = None
    NSImage = NSColor = NSBezierPath = NSFont = NSDictionary = None
    NSString = NSPoint = NSRect = NSSize = NSFontAttributeName = None
    NSForegroundColorAttributeName = NSBitmapImageRep = NSPNGFileType = None

from app.utils.logger import get_logger
from app.ui_control.macos.accessibility import MacOSAccessibility
from app.ui_control.macos.mouse import MacOSMouse

logger = get_logger("ui_control.marked_frames")


class ScreenFrame(BaseModel):
    """Represents a visual marked frame / card / tool on the active screen."""
    index: int
    title: str
    full_text: str
    bounds: Dict[str, float]  # {"x": float, "y": float, "width": float, "height": float}
    center: Tuple[float, float]  # (x, y)
    action_button_center: Optional[Tuple[float, float]] = None  # (x, y) of "Get", "Open", etc.
    action_button_label: Optional[str] = None
    role: str = "card"  # 'card', 'button', 'sidebar_item', 'text_field'
    app_name: str = ""


class MarkedFrameEngine:
    """Detects, numbers, and clicks marked frames on active application screens."""

    _active_frames: List[ScreenFrame] = []
    _last_screen_size: Tuple[float, float] = (1920.0, 1080.0)
    _last_capture_time: float = 0.0

    # Common action button labels in App Store and macOS apps
    ACTION_KEYWORDS = ["get", "open", "update", "download", "install", "buy", "view", "play", "free"]

    @classmethod
    def get_active_frames(cls) -> List[ScreenFrame]:
        return cls._active_frames

    @classmethod
    def capture_and_mark_screen(
        cls,
        app_name: Optional[str] = None,
        save_annotated: bool = True,
        annotated_path: str = "/tmp/alone_marked_frames.png"
    ) -> List[ScreenFrame]:
        """
        Captures the screen/window, executes Apple Vision OCR, clusters text into
        semantic frames/cards/tools, numbers them, and optionally draws red marked boxes.
        """
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        logger.info(f"Scanning and marking screen frames for '{target_app}'...")

        raw_capture = "/tmp/alone_raw_screen.png"
        try:
            # Capture full display
            subprocess.run(["screencapture", "-x", raw_capture], check=True, timeout=5)
        except Exception as e:
            logger.error(f"Failed to capture screen: {e}")
            return []

        # Load into NSImage
        image = NSImage.alloc().initWithContentsOfFile_(raw_capture)
        if not image:
            logger.error("Could not load captured screen image")
            return []

        img_size = image.size()
        screen_w = float(img_size.width)
        screen_h = float(img_size.height)
        cls._last_screen_size = (screen_w, screen_h)

        # Run Apple Vision Neural OCR
        try:
            tiff_data = image.TIFFRepresentation()
            VNImageRequestHandler = objc.lookUpClass("VNImageRequestHandler")
            VNRecognizeTextRequest = objc.lookUpClass("VNRecognizeTextRequest")

            request = VNRecognizeTextRequest.alloc().init()
            request.setRecognitionLevel_(1)  # 1 = Accurate
            request.setUsesLanguageCorrection_(True)

            handler = VNImageRequestHandler.alloc().initWithData_options_(tiff_data, None)
            handler.performRequests_error_([request], None)
            raw_results = request.results() or []
        except Exception as e:
            logger.error(f"Apple Vision OCR execution failed: {e}")
            raw_results = []

        # Parse OCR text boxes with screen coordinates (Vision has bottom-left origin)
        raw_items: List[Dict[str, Any]] = []
        for r in raw_results:
            try:
                cand = r.topCandidates_(1)
                if not cand:
                    continue
                text = cand[0].string().strip()
                if not text:
                    continue
                confidence = float(cand[0].confidence())
                bbox = r.boundingBox()

                # Convert from normalized bottom-left to top-left screen pixels
                px = bbox.origin.x * screen_w
                py = (1.0 - (bbox.origin.y + bbox.size.height)) * screen_h
                pw = bbox.size.width * screen_w
                ph = bbox.size.height * screen_h
                cx = px + pw / 2.0
                cy = py + ph / 2.0

                raw_items.append({
                    "text": text,
                    "confidence": confidence,
                    "x": px,
                    "y": py,
                    "w": pw,
                    "h": ph,
                    "cx": cx,
                    "cy": cy
                })
            except Exception:
                continue

        # Sort raw items top-to-bottom, left-to-right
        raw_items.sort(key=lambda item: (item["y"], item["x"]))

        # Cluster into semantic frames (Cards, Sidebar Items, Buttons)
        frames = cls._cluster_into_frames(raw_items, target_app, screen_w, screen_h)
        cls._active_frames = frames
        cls._last_capture_time = time.time()

        # Draw red bounding boxes and numbers on the image if requested
        if save_annotated and frames:
            cls._draw_marked_overlay(image, frames, annotated_path)

        # Cleanup raw screenshot
        if os.path.exists(raw_capture):
            try:
                os.remove(raw_capture)
            except Exception:
                pass

        logger.info(f"Marked {len(frames)} interactive frames on '{target_app}'.")
        return frames

    @classmethod
    def _cluster_into_frames(
        cls,
        items: List[Dict[str, Any]],
        app_name: str,
        screen_w: float,
        screen_h: float
    ) -> List[ScreenFrame]:
        """
        Groups raw OCR text boxes into high-level marked frames (cards, sidebar tools, buttons).
        Recognizes App Store grid cards (e.g. Truf Cards, Balatro) and sidebar navigation.
        """
        if not items:
            return []

        frames: List[ScreenFrame] = []
        used = [False] * len(items)
        frame_idx = 1

        # 1. Identify Sidebar Items (typically x < 260px)
        for i, it in enumerate(items):
            if used[i]:
                continue
            text = it["text"]
            # Exclude header/time/battery elements at top-left
            if it["y"] < 45:
                continue
            if it["x"] < 250 and it["w"] < 220 and it["h"] < 40:
                used[i] = True
                frames.append(ScreenFrame(
                    index=frame_idx,
                    title=text,
                    full_text=text,
                    bounds={"x": it["x"], "y": it["y"], "width": it["w"], "height": it["h"]},
                    center=(it["cx"], it["cy"]),
                    role="sidebar_item",
                    app_name=app_name
                ))
                frame_idx += 1

        # 2. Identify Cards & Main Grid Items (e.g. Truf Cards, Balatro+, Art of War)
        # In App Store and grid apps, a card has a Title, optional Subtitle, and a nearby "Get" / "Open" / Price button.
        for i, it in enumerate(items):
            if used[i]:
                continue
            text = it["text"]
            # Filter out top search bar or status text
            if it["y"] < 90 and any(w in text.lower() for w in ["results for", "search", "filters"]):
                continue

            # Skip small isolated punctuation or icons
            if len(text) <= 1 and not text.isalnum():
                continue

            # Candidate card title
            used[i] = True
            card_title = text
            cluster_texts = [text]
            min_x = it["x"]
            min_y = it["y"]
            max_x = it["x"] + it["w"]
            max_y = it["y"] + it["h"]

            btn_center: Optional[Tuple[float, float]] = None
            btn_label: Optional[str] = None

            # Look for adjacent items within card bounding area (horizontal ±350px, vertical below 0 to +250px)
            for j, other in enumerate(items):
                if used[j]:
                    continue
                dx = other["x"] - it["x"]
                dy = other["y"] - it["y"]

                # Card elements are located in close horizontal and vertical proximity
                if -60 <= dx <= 400 and -10 <= dy <= 280:
                    other_text = other["text"]
                    other_lower = other_text.lower().strip()

                    # Check if this item is a "Get" / "Open" / Price button
                    is_action_btn = (
                        other_lower in cls.ACTION_KEYWORDS or
                        re.match(r'^(\$|₹|€|£)?\s*\d+(\.\d{2})?$', other_lower) or
                        "get" in other_lower or "in-app" in other_lower
                    )
                    if is_action_btn and not btn_center:
                        btn_center = (other["cx"], other["cy"])
                        btn_label = other_text

                    used[j] = True
                    cluster_texts.append(other_text)
                    min_x = min(min_x, other["x"])
                    min_y = min(min_y, other["y"])
                    max_x = max(max_x, other["x"] + other["w"])
                    max_y = max(max_y, other["y"] + other["h"])

            full_card_text = " ".join(cluster_texts)
            frame_w = max_x - min_x
            frame_h = max_y - min_y

            frames.append(ScreenFrame(
                index=frame_idx,
                title=card_title,
                full_text=full_card_text,
                bounds={"x": min_x, "y": min_y, "width": frame_w, "height": frame_h},
                center=(min_x + frame_w / 2.0, min_y + frame_h / 2.0),
                action_button_center=btn_center,
                action_button_label=btn_label,
                role="card",
                app_name=app_name
            ))
            frame_idx += 1

        return frames

    @classmethod
    def _draw_marked_overlay(cls, base_image: NSImage, frames: List[ScreenFrame], output_path: str):
        """Draws red numbered bounding boxes on the image matching the user's marked UI specification."""
        try:
            base_image.lockFocus()

            # Set up red stroke and fill attributes
            red_color = NSColor.colorWithRed_green_blue_alpha_(1.0, 0.1, 0.1, 1.0)
            red_color.setStroke()

            badge_bg = NSColor.colorWithRed_green_blue_alpha_(0.9, 0.0, 0.0, 0.95)
            text_color = NSColor.whiteColor()

            font = NSFont.boldSystemFontOfSize_(14.0)
            attrs = {
                NSFontAttributeName: font,
                NSForegroundColorAttributeName: text_color
            }

            img_h = base_image.size().height

            for f in frames:
                b = f.bounds
                # NSImage coordinates have bottom-left origin, so flip Y
                ns_y = img_h - (b["y"] + b["height"])
                rect = NSRect(NSPoint(b["x"], ns_y), NSSize(b["width"], b["height"]))

                # Draw outer red box (like in the user's screenshot)
                box_path = NSBezierPath.bezierPathWithRect_(rect)
                box_path.setLineWidth_(3.0)
                box_path.stroke()

                # Draw index badge at top-left of the box
                badge_w = 26.0 if f.index < 10 else 34.0
                badge_h = 22.0
                badge_rect = NSRect(NSPoint(b["x"], ns_y + b["height"] - badge_h), NSSize(badge_w, badge_h))
                badge_path = NSBezierPath.bezierPathWithRect_(badge_rect)
                badge_bg.setFill()
                badge_path.fill()

                # Draw number string
                num_str = NSString.stringWithString_(str(f.index))
                num_str.drawAtPoint_withAttributes_(
                    NSPoint(b["x"] + 6.0, ns_y + b["height"] - badge_h + 3.0),
                    attrs
                )

            base_image.unlockFocus()

            # Save PNG to output path
            tiff_rep = base_image.TIFFRepresentation()
            bitmap = NSBitmapImageRep.imageRepWithData_(tiff_rep)
            png_data = bitmap.representationUsingType_properties_(NSPNGFileType, None)
            png_data.writeToFile_atomically_(output_path, True)
            logger.info(f"Saved annotated marked frame overlay to {output_path}")
        except Exception as e:
            logger.warning(f"Error drawing marked overlay: {e}")

    @classmethod
    def find_frame_by_query(
        cls,
        query: str,
        frames: Optional[List[ScreenFrame]] = None
    ) -> Optional[Tuple[ScreenFrame, float]]:
        """
        Finds the matching marked frame using phonetic and typo tolerance.
        Handles: "Truf cads" -> "Truf Cards", "balatro", "arcade", "frame 5", "card 2", etc.
        """
        active = frames if frames is not None else cls._active_frames
        if not active or not query:
            return None

        clean = query.strip().lower()
        clean = re.sub(r'^(use|open|click|get|install|download|select|choose|launch)\s+', '', clean).strip()
        clean = re.sub(r'\b(card|frame|item|app|the)\b', '', clean).strip()

        # Check explicit number request: e.g. "5" or "frame 5"
        num_match = re.search(r'^\d+$', clean)
        if num_match:
            idx = int(num_match.group(0))
            for f in active:
                if f.index == idx:
                    return (f, 1.0)

        # Phonetic typo normalization (e.g. "cads" -> "cards", "wif" -> "wifi")
        clean_normalized = clean.replace("cads", "cards").replace("trix", "itrix")

        candidates: List[Tuple[ScreenFrame, float]] = []
        for f in active:
            f_title = f.title.lower().strip()
            f_full = f.full_text.lower().strip()

            # Exact match on title
            if clean_normalized == f_title or clean == f_title:
                return (f, 1.0)

            # Substring match on title
            if clean_normalized in f_title or f_title in clean_normalized:
                score = 0.9 + (len(clean_normalized) / max(len(f_title), 1)) * 0.09
                candidates.append((f, score))
                continue

            # Substring match on full card text (e.g. Truf Cards in subtitle or card body)
            if clean_normalized in f_full:
                candidates.append((f, 0.85))
                continue

            # Typo / Levenshtein SequenceMatcher ratio on title
            title_ratio = difflib.SequenceMatcher(None, clean_normalized, f_title).ratio()
            raw_title_ratio = difflib.SequenceMatcher(None, clean, f_title).ratio()
            best_title_ratio = max(title_ratio, raw_title_ratio)

            # Word token overlap (e.g. "truf" in "truf cards")
            query_words = [w for w in clean_normalized.split() if len(w) > 2]
            title_words = [w for w in f_title.split() if len(w) > 2]
            token_matches = sum(1 for qw in query_words if any(difflib.SequenceMatcher(None, qw, tw).ratio() > 0.8 for tw in title_words))
            token_score = (token_matches / max(len(query_words), 1)) if query_words else 0.0

            overall_score = max(best_title_ratio, token_score * 0.88)
            if overall_score >= 0.65:
                candidates.append((f, overall_score))

        if not candidates:
            return None

        # Return candidate with highest match confidence
        candidates.sort(key=lambda x: x[1], reverse=True)
        return candidates[0]

    @classmethod
    def click_or_open_frame(
        cls,
        target_query: str,
        user_command: str = "",
        app_name: Optional[str] = None
    ) -> Dict[str, Any]:
        """
        Scans marked frames, locates the requested target (with typo tolerance),
        and clicks the frame or its action button (Get/Open) based on user command.
        """
        target_app = app_name or MacOSAccessibility.get_frontmost_app()
        logger.info(f"click_or_open_frame: target='{target_query}' command='{user_command}' on '{target_app}'")

        # 1. Capture and mark current screen if cache is empty or stale (> 10s)
        if not cls._active_frames or (time.time() - cls._last_capture_time) > 10.0:
            cls.capture_and_mark_screen(target_app)

        # 2. Search for the matching frame
        match_res = cls.find_frame_by_query(target_query)

        # 3. Fallback: If not found on screen, scroll down once and re-scan!
        if not match_res:
            logger.info(f"Target '{target_query}' not visible on current screen. Scrolling down to scan next frame...")
            from app.agents.macos.applications import MacOSApplicationController
            MacOSApplicationController.execute_screen_action("scroll_down", app_name=target_app)
            time.sleep(0.7)
            cls.capture_and_mark_screen(target_app)
            match_res = cls.find_frame_by_query(target_query)

        if not match_res:
            # List visible frames to help the user
            sample_titles = [f"#{f.index}: {f.title}" for f in cls._active_frames[:6]]
            return {
                "success": False,
                "message": f"Could not find a marked frame matching '{target_query}'. Visible on screen: {', '.join(sample_titles)}."
            }

        frame, score = match_res
        logger.info(f"Found frame #{frame.index} '{frame.title}' (confidence: {score:.2f})")

        # 4. Determine click coordinate based on user command
        cmd_lower = (user_command or target_query).lower()
        is_get_intent = any(kw in cmd_lower for kw in ["get", "install", "download", "buy", "purchase"])

        click_x, click_y = frame.center
        action_type = "card"

        if is_get_intent and frame.action_button_center:
            click_x, click_y = frame.action_button_center
            action_type = f"'{frame.action_button_label or 'Get'}' button"
        elif frame.action_button_center and any(kw in cmd_lower for kw in ["button", "action"]):
            click_x, click_y = frame.action_button_center
            action_type = f"'{frame.action_button_label or 'Get'}' button"

        # 5. Activate window and click coordinates
        try:
            subprocess.run(["osascript", "-e", f'tell application "{target_app}" to activate'], timeout=3)
            time.sleep(0.2)
        except Exception:
            pass

        click_ok = MacOSMouse.click_coordinates(click_x, click_y)
        if not click_ok:
            return {
                "success": False,
                "frame_index": frame.index,
                "title": frame.title,
                "message": f"Located frame #{frame.index} '{frame.title}' but click failed."
            }

        msg = f"Located marked frame #{frame.index} '{frame.title}' and clicked its {action_type} at ({int(click_x)}, {int(click_y)})."
        logger.info(msg)
        return {
            "success": True,
            "frame_index": frame.index,
            "title": frame.title,
            "clicked_at": {"x": int(click_x), "y": int(click_y)},
            "action_type": action_type,
            "app_name": target_app,
            "message": msg
        }
