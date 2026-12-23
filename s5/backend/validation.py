"""Input validation for what phones send (change 2).

user_id  -> must be a UUID (the Android app creates one per install)
profile  -> only "standard" or "wheelchair"
Anything else is answered by FastAPI with HTTP 422 before our code runs.
"""
import re
from typing import Annotated, Literal, Optional

from pydantic import BeforeValidator

# fullmatch, not match()+"$": in Python "$" also matches before a trailing "\n".
# uuid.UUID() is NOT used: it also accepts "{...}", "urn:uuid:..." and un-hyphenated text.
_UUID = re.compile(r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

Profile = Literal["standard", "wheelchair"]


def normalize_user_id(value: object) -> Optional[str]:
    """Lower-case canonical UUID, or None. Lower-casing makes the WebSocket key and the
    user_id inside ROUTE_UPDATE identical to what the app compares against (exact string match)."""
    if isinstance(value, str) and _UUID.fullmatch(value):
        return value.lower()
    return None


def _check(value: object) -> str:
    uid = normalize_user_id(value)
    if uid is None:
        raise ValueError("user_id must be a UUID")
    return uid


UserId = Annotated[str, BeforeValidator(_check)]
