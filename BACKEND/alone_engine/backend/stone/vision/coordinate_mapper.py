"""
Stone 4.0 - Coordinate Mapper
=============================
Translates and normalizes coordinates between screenshot pixels, screen device
pixels, orientation transformations, and accessibility node bounds (Section 14).
Ensures safe coordinate computation without blind taps.
"""

from typing import Tuple, Dict, Any, Optional
from backend.stone.vision.models import UIElement


class CoordinateMapper:
    """Handles mapping and validation of screen touch coordinates."""

    def __init__(
        self,
        screen_width: int = 1080,
        screen_height: int = 2400,
        status_bar_height: int = 72,
        nav_bar_height: int = 120,
        density: float = 2.625
    ):
        self.screen_width = screen_width
        self.screen_height = screen_height
        self.status_bar_height = status_bar_height
        self.nav_bar_height = nav_bar_height
        self.density = density

    def get_element_center(self, element: UIElement) -> Tuple[int, int]:
        """Calculates center coordinate (x, y) for a UI element."""
        cx, cy = element.center
        return self.clamp_to_screen(cx, cy)

    def clamp_to_screen(self, x: int, y: int) -> Tuple[int, int]:
        """Clamps coordinate within physical screen bounds."""
        clamped_x = max(0, min(x, self.screen_width - 1))
        clamped_y = max(0, min(y, self.screen_height - 1))
        return clamped_x, clamped_y

    def scale_screenshot_point(
        self,
        shot_x: int,
        shot_y: int,
        shot_width: int,
        shot_height: int
    ) -> Tuple[int, int]:
        """Scales coordinates from screenshot image dimensions to physical device screen dimensions."""
        if shot_width <= 0 or shot_height <= 0:
            return self.clamp_to_screen(shot_x, shot_y)

        scale_x = self.screen_width / float(shot_width)
        scale_y = self.screen_height / float(shot_height)

        mapped_x = int(shot_x * scale_x)
        mapped_y = int(shot_y * scale_y)
        return self.clamp_to_screen(mapped_x, mapped_y)

    def is_point_within_element(self, x: int, y: int, element: UIElement) -> bool:
        """Verifies if point lies safely within the element bounds."""
        return element.contains_point(x, y)
