# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The evaluation tests open no socket: a test that reaches for the network fails (no network in tests; the Node engine speaks over pipes)."""
import socket

import pytest

REFUSAL = "eval tests open no socket (no network in tests)"


def _refuse(*args, **kwargs):
    raise RuntimeError(REFUSAL)


@pytest.fixture(autouse=True, scope="session")
def no_network():
    saved = (socket.socket.connect, socket.socket.connect_ex, socket.create_connection)
    socket.socket.connect, socket.socket.connect_ex, socket.create_connection = _refuse, _refuse, _refuse
    try:
        yield
    finally:
        socket.socket.connect, socket.socket.connect_ex, socket.create_connection = saved
