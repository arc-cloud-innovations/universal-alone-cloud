"""
ALONE Dynamic UI Control Engine - Browser Page Observer
Inspects active browser tabs (Chrome, Safari) to discover interactive DOM elements.
"""

import json
import subprocess
from typing import Dict, Any, List, Optional
from app.ui_control.action_primitives import UIElement, ElementBounds
from app.utils.logger import get_logger

logger = get_logger("ui_control.browser.page_observer")


class BrowserPageObserver:
    """Inspects the current webpage structure, URL, title, and interactive DOM elements."""

    # Lightweight JS snippet extracting visible interactive elements
    DOM_INSPECTION_JS = '''
    (function() {
        try {
            const results = [];
            const selector = 'input, textarea, button, [role="button"], [role="search"], [role="textbox"], a[href], video, h1, h2, h3';
            const elements = document.querySelectorAll(selector);
            
            let idCounter = 0;
            for (let el of elements) {
                if (idCounter >= 30) break; // Limit to 30 most prominent elements
                
                const rect = el.getBoundingClientRect();
                const isVisible = rect.width > 0 && rect.height > 0 && 
                                  window.getComputedStyle(el).visibility !== 'hidden' &&
                                  window.getComputedStyle(el).display !== 'none';
                if (!isVisible) continue;

                const tag = el.tagName.toLowerCase();
                const role = el.getAttribute('role') || tag;
                const name = (el.innerText || el.textContent || el.title || el.getAttribute('aria-label') || el.placeholder || '').trim();
                const cleanName = name.replace(/\\s+/g, ' ').substring(0, 80);
                
                results.push({
                    id: el.id || 'elem_' + (idCounter++),
                    tag: tag,
                    role: role,
                    name: cleanName,
                    placeholder: el.placeholder || '',
                    aria_label: el.getAttribute('aria-label') || '',
                    value: el.value || '',
                    href: el.href || '',
                    bounds: {
                        x: Math.round(rect.x),
                        y: Math.round(rect.y),
                        width: Math.round(rect.width),
                        height: Math.round(rect.height)
                    }
                });
            }
            return JSON.stringify({
                title: document.title,
                url: window.location.href,
                elements: results
            });
        } catch(e) {
            return JSON.stringify({ error: e.toString() });
        }
    })();
    '''

    @classmethod
    def get_browser_metadata(cls, browser_name: str = "Google Chrome") -> Dict[str, str]:
        """Retrieves current URL and page title without modifying DOM."""
        clean_name = "Google Chrome" if "chrome" in browser_name.lower() else "Safari"
        if clean_name == "Google Chrome":
            script = '''
            tell application "Google Chrome"
                try
                    set currentTab to active tab of front window
                    return (URL of currentTab) & "|||" & (title of currentTab)
                on error
                    return "|||"
                end try
            end tell
            '''
        else:
            script = '''
            tell application "Safari"
                try
                    set currentDoc to front document
                    return (URL of currentDoc) & "|||" & (name of currentDoc)
                on error
                    return "|||"
                end try
            end tell
            '''
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
            if res.returncode == 0 and "|||" in res.stdout:
                parts = res.stdout.strip().split("|||", 1)
                return {"url": parts[0].strip(), "title": parts[1].strip()}
        except Exception as e:
            logger.warning(f"Failed to fetch browser metadata: {e}")
        return {"url": "", "title": ""}

    @classmethod
    def inspect_page(cls, browser_name: str = "Google Chrome") -> Dict[str, Any]:
        """Extracts page title, URL, and interactive elements from active tab."""
        clean_name = "Google Chrome" if "chrome" in browser_name.lower() else "Safari"
        meta = cls.get_browser_metadata(clean_name)
        url = meta.get("url", "")
        title = meta.get("title", "")

        js_code = cls.DOM_INSPECTION_JS.replace('\\', '\\\\').replace('"', '\\"').replace('\n', ' ')

        if clean_name == "Google Chrome":
            script = f'''
            tell application "Google Chrome"
                try
                    tell active tab of front window
                        set rawJson to execute javascript "{js_code}"
                        return rawJson
                    end tell
                on error err
                    return "{{\\"error\\": \\"" & err & "\\"}}"
                end try
            end tell
            '''
        else:
            script = f'''
            tell application "Safari"
                try
                    tell front document
                        set rawJson to do JavaScript "{js_code}"
                        return rawJson
                    end tell
                on error err
                    return "{{\\"error\\": \\"" & err & "\\"}}"
                end try
            end tell
            '''

        elements: List[UIElement] = []
        try:
            res = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=6)
            if res.returncode == 0 and res.stdout.strip().startswith("{"):
                data = json.loads(res.stdout.strip())
                if "error" not in data:
                    url = data.get("url") or url
                    title = data.get("title") or title
                    for item in data.get("elements", []):
                        bounds_dict = item.get("bounds", {})
                        bounds = ElementBounds(
                            x=float(bounds_dict.get("x", 0)),
                            y=float(bounds_dict.get("y", 0)),
                            width=float(bounds_dict.get("width", 0)),
                            height=float(bounds_dict.get("height", 0))
                        )
                        elements.append(UIElement(
                            id=item.get("id", ""),
                            role=item.get("role", "element"),
                            name=item.get("name", ""),
                            label=item.get("placeholder") or item.get("aria_label") or "",
                            value=item.get("value") or None,
                            bounds=bounds,
                            tag=item.get("tag"),
                            metadata={"href": item.get("href", "")}
                        ))
        except Exception as e:
            logger.warning(f"Error executing DOM observer script: {e}")

        return {
            "browser": clean_name,
            "url": url,
            "title": title,
            "elements": elements
        }
