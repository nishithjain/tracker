import re

INVALID_FILENAME_CHARS = re.compile(r"[^a-z0-9_.-]+")
FORMULA_PREFIXES = {"=", "+", "-", "@"}


def sanitize_export_value(value):
    if value is None:
        return ""
    if isinstance(value, bool):
        return "Yes" if value else "No"
    if isinstance(value, (int, float)):
        return value
    text = str(value)
    if text and text[0] in FORMULA_PREFIXES:
        return "'" + text
    return text


def safe_filename(name: str, fallback: str = "user") -> str:
    if not name:
        name = fallback
    sanitized = name.strip().lower().replace(" ", "_")
    sanitized = INVALID_FILENAME_CHARS.sub("", sanitized)
    sanitized = sanitized.strip("._-")
    if not sanitized:
        sanitized = fallback
    return sanitized


def csv_target_text(target_text: str) -> str:
    return sanitize_export_value(target_text)
