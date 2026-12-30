# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The selector adaptors of the five console screens (KV-BASE)."""
from . import approvals, cluster, loads, pivot, users
from .base import JS_ROOT, Adaptor, Gap, Outside, Unmapped

ADAPTORS: dict[str, Adaptor] = {m.ADAPTOR.screen: m.ADAPTOR for m in (users, loads, approvals, cluster, pivot)}

__all__ = ["ADAPTORS", "Adaptor", "Gap", "JS_ROOT", "Outside", "Unmapped"]
