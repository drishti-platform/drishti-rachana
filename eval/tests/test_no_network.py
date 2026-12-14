# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
# Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
"""No network in the evaluation: the sockets are refused during the tests."""
import socket

import pytest


def test_a_socket_is_refused():
    with pytest.raises(RuntimeError, match="no network in tests"):
        socket.create_connection(("127.0.0.1", 9))
    with pytest.raises(RuntimeError, match="no network in tests"):
        socket.socket().connect(("127.0.0.1", 9))

