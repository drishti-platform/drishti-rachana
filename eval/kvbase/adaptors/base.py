# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""A selector adaptor: how a hand-coded screen's browser test names a thing, and how a generated application names it.

The generated side is the painter's DOM (``<elements-view>``, open shadow root: Playwright's CSS pierces it, ``document.querySelector`` in a
test's ``wait_for_function`` does not and is rewritten to ``JS_ROOT``). It relies on the ids the task asks the model to use
(``data-panel``, ``data-overlay``, ``data-tab``). Every entry was written by reading; none is proven until the run.
A selector the adaptor does not know raises ``Unmapped``. A ``gap`` is what an application should have and cannot: it fails. ``outside`` is not this
screen's (the console shell, another screen): excluded and listed, never a failure and never a pass. ``differs`` is done the application's way by the runner."""
from __future__ import annotations

import re
from dataclasses import dataclass, field

JS_ROOT = "document.querySelector('elements-view').shadowRoot"


class Unmapped(KeyError):
    """A hand-coded selector with no entry."""


class Gap(Unmapped):
    """A hand-coded selector the generated application cannot have at this level."""


def panel(pid: str, rest: str = "") -> str:
    return f"[data-panel='{pid}']{' ' + rest if rest else ''}"


def overlay(oid: str, rest: str = "") -> str:
    return f"[data-overlay='{oid}']{' ' + rest if rest else ''}"


def button(words: str) -> str:
    return f'button:has-text("{words}")'


class Outside(Unmapped):
    """A hand-coded selector that belongs to another screen or the console shell."""


@dataclass(frozen=True)
class Adaptor:
    screen: str
    hand_route: str
    app_page: str                                  # the generated page that stands for the route
    tests: dict[str, tuple[str, ...]]              # console test file -> the functions that drive this screen
    selectors: dict[str, str] = field(default_factory=dict)          # exact hand selector -> generated selector
    patterns: tuple[tuple[str, str], ...] = ()                       # regex over a whole hand selector -> \\1 template
    gaps: dict[str, str] = field(default_factory=dict)               # hand selector (or behaviour) -> why it cannot be
    outside: dict[str, str] = field(default_factory=dict)            # hand selector (or behaviour) -> whose it is
    outside_tests: tuple[str, ...] = ()                              # listed tests that are wholly another's
    differs: dict[str, str] = field(default_factory=dict)            # behaviour -> what the runner does instead

    def translate(self, hand: str) -> str:
        if hand in self.outside:
            raise Outside(f"{self.screen}: {hand}: {self.outside[hand]}")
        if hand in self.gaps:
            raise Gap(f"{self.screen}: {hand}: {self.gaps[hand]}")
        if hand in self.selectors:
            return self.selectors[hand]
        for pattern, template in self.patterns:
            found = re.fullmatch(pattern, hand)
            if found:
                return found.expand(template)
        raise Unmapped(f"{self.screen}: {hand}")
