# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""The evaluation tests open no socket: a test that reaches for the network fails (no network in tests; the Node engine speaks over pipes)."""
import socket

import pytest

REFUSAL = "eval tests open no socket (no network in tests)"


def _refuse(*args, **kwargs):
    raise RuntimeError(REFUSAL)


def pytest_configure(config):
    config.addinivalue_line("markers", "loopback: the test may connect to 127.0.0.1 (its own stub server) and to nothing else")


def _loopback_only(real):
    def connect(self, address, *args, **kwargs):
        if isinstance(address, tuple) and address[0] == "127.0.0.1":
            return real(self, address, *args, **kwargs)
        raise RuntimeError(REFUSAL)
    return connect


@pytest.fixture(autouse=True)
def loopback_allowed(request):
    """A test marked ``loopback`` may connect to 127.0.0.1 only; every other address and every unmarked test stays refused."""
    if request.node.get_closest_marker("loopback") is None:
        yield
        return
    real, real_ex = _REAL
    socket.socket.connect, socket.socket.connect_ex = _loopback_only(real), _loopback_only(real_ex)
    socket.create_connection = _loopback_create(_REAL_CREATE)
    try:
        yield
    finally:
        socket.socket.connect, socket.socket.connect_ex, socket.create_connection = _refuse, _refuse, _refuse


def _loopback_create(real):
    def create(address, *args, **kwargs):
        if address[0] != "127.0.0.1":
            raise RuntimeError(REFUSAL)
        return real(address, *args, **kwargs)
    return create


_REAL = (socket.socket.connect, socket.socket.connect_ex)
_REAL_CREATE = socket.create_connection


@pytest.fixture(autouse=True, scope="session")
def no_network():
    saved = (socket.socket.connect, socket.socket.connect_ex, socket.create_connection)
    socket.socket.connect, socket.socket.connect_ex, socket.create_connection = _refuse, _refuse, _refuse
    try:
        yield
    finally:
        socket.socket.connect, socket.socket.connect_ex, socket.create_connection = saved
