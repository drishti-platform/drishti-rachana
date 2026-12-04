# Copyright (c) 2026 Ashutosh Sinha. Proprietary. All rights reserved.
"""The FastAPI application: the page, the mock MCP endpoint, the mock agent's /api/ask, the boards (SSE) and the Data Protocol host."""
from __future__ import annotations

import asyncio
import contextlib
import json
import queue
from pathlib import Path
from typing import Any

from fastapi import FastAPI, Request
from fastapi.responses import HTMLResponse, JSONResponse, Response, StreamingResponse
from fastapi.staticfiles import StaticFiles

from . import compiler, mcp
from .config import CONFIG, ELEMENTS_VERSION, ROOT, VENDOR

mcp.setup()

from drishti_rachana.adapters.fastapi import RachanaRouter  # noqa: E402
from rachana_genui import boards as kit_boards, catalogue as kit_catalogue  # noqa: E402
from rachana_genui.settings import settings as kit_settings  # noqa: E402

from . import planner, views  # noqa: E402

STATIC = ROOT / "static"
HOST = views.BankHost()

CSP = ("default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; "
       "connect-src 'self'; worker-src 'self' blob:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'; object-src 'none'")


@contextlib.asynccontextmanager
async def lifespan(app: FastAPI):
    async def ticker() -> None:
        while True:
            await asyncio.sleep(2.0)
            HOST.tick()
    task = asyncio.create_task(ticker())
    yield
    task.cancel()


app = FastAPI(title=CONFIG["product"], lifespan=lifespan, docs_url=None, redoc_url=None)

rdp = RachanaRouter()
rdp.host = HOST                       # the Data Protocol routes (/data, /data/tables/<t>/query, /data/changes) over the bank's views
app.include_router(rdp, prefix="/rdp")


@app.middleware("http")
async def headers(request: Request, call_next):
    resp = await call_next(request)
    resp.headers.setdefault("X-Content-Type-Options", "nosniff")
    resp.headers.setdefault("Referrer-Policy", "no-referrer")
    ctype = resp.headers.get("content-type", "")
    if ctype.startswith("text/html"):
        resp.headers["Content-Security-Policy"] = CSP
        resp.headers["Cache-Control"] = "no-store"
    return resp


def page(name: str) -> HTMLResponse:
    text = (STATIC / name).read_text(encoding="utf-8")
    return HTMLResponse(text.replace("{{product}}", CONFIG["product"]).replace("{{tagline}}", CONFIG["tagline"])
                        .replace("{{elements}}", ELEMENTS_VERSION).replace("{{copyright}}", CONFIG["copyright"]))


@app.get("/")
async def index() -> HTMLResponse:
    return page("index.html")


@app.get("/healthz")
async def healthz() -> dict:
    return {"ok": True, "compiler": compiler.status()}


@app.get("/api/config")
async def api_config() -> dict:
    return {"product": CONFIG["product"], "tagline": CONFIG["tagline"], "bank": CONFIG["bank"], "as_of": CONFIG["as_of"],
            "elements": ELEMENTS_VERSION, "compiler": compiler.status()}


@app.get("/api/compiler")
async def api_compiler() -> dict:
    return compiler.status()


@app.post("/api/compiler")
async def api_compiler_set(request: Request) -> JSONResponse:
    """The settings panel: switch where check_sutra compiles (v8, browser or auto) at run time."""
    body = await request.json()
    try:
        return JSONResponse(await asyncio.to_thread(compiler.configure, str(body.get("server", ""))))
    except ValueError as e:
        return JSONResponse({"error": str(e)}, status_code=400)


@app.get("/api/compiler/requests")
async def api_compiler_requests(request: Request) -> Response:
    """Server-Sent Events: compile requests for the page (compiler.server = browser); the page answers at POST /api/compiler/result."""
    q = compiler.BROKER.subscribe()

    async def frames():
        loop = asyncio.get_running_loop()
        try:
            yield ": ready\n\n"
            while not await request.is_disconnected():
                try:
                    msg = await loop.run_in_executor(None, lambda: q.get(timeout=5))
                    yield f"event: compile\ndata: {json.dumps(msg)}\n\n"
                except queue.Empty:
                    yield ": keep-alive\n\n"
        finally:
            compiler.BROKER.unsubscribe(q)
    return StreamingResponse(frames(), media_type="text/event-stream", headers={"Cache-Control": "no-store"})


@app.post("/api/compiler/result")
async def api_compiler_result(request: Request) -> dict:
    body = await request.json()
    return {"accepted": compiler.BROKER.post(str(body.get("id", "")), body.get("result"))}


@app.get("/api/examples")
async def api_examples() -> dict:
    return {"examples": planner.ladder()}


@app.post("/mcp")
async def mcp_endpoint(request: Request) -> Response:
    try:
        msg = await request.json()
    except ValueError:
        return JSONResponse({"jsonrpc": "2.0", "id": None, "error": {"code": -32700, "message": "Parse error"}})
    if isinstance(msg, list):
        results = [await asyncio.to_thread(mcp.handle_rpc, m) for m in msg]
        out = [r for r in results if r is not None]
        return JSONResponse(out) if out else Response(status_code=202)
    res = await asyncio.to_thread(mcp.handle_rpc, msg)
    return JSONResponse(res) if res is not None else Response(status_code=202)


@app.post("/api/ask")
async def api_ask(request: Request) -> JSONResponse:
    body = await request.json()
    q = str(body.get("question", "")).strip()[:500]
    if not q:
        return JSONResponse({"error": "ask a question"}, status_code=400)
    out = await asyncio.to_thread(planner.answer, q, str(body.get("session", "default"))[:64], body.get("example"))
    return JSONResponse(out)


@app.post("/api/actions/{name}")
async def api_action(name: str, request: Request) -> dict:
    """Host actions a board hands over (Acknowledge, Raise to risk manager ...): mocked, they only answer and are remembered."""
    try:
        body = await request.json()
    except ValueError:
        body = {}
    return planner.record_action(name, body if isinstance(body, dict) else {})


@app.get("/api/actions")
async def api_actions() -> dict:
    return {"actions": planner.ACTIONS[-50:]}


# ---- boards ---------------------------------------------------------------------------------------------------
@app.get("/b/{board_id}")
async def board_page(board_id: str) -> Response:
    if kit_boards.STORE.get(board_id) is None:
        return JSONResponse({"error": "no such board (it may have expired)"}, status_code=404)
    return page("board.html")


@app.get("/b/{board_id}/board.json")
async def board_json(board_id: str) -> Response:
    b = kit_boards.STORE.get(board_id)
    return JSONResponse(b.message()) if b else JSONResponse({"error": "no such board"}, status_code=404)


@app.get("/b/{board_id}/events")
async def board_events(board_id: str, request: Request) -> Response:
    b = kit_boards.STORE.get(board_id)
    if b is None:
        return JSONResponse({"error": "no such board"}, status_code=404)
    q: queue.Queue = queue.Queue()
    with kit_boards.STORE.lock:
        b.subscribers.append(q)
        q.put(b.message())

    async def frames():
        loop = asyncio.get_running_loop()
        try:
            while not await request.is_disconnected():
                try:
                    msg = await loop.run_in_executor(None, lambda: q.get(timeout=5))
                    yield f"event: board\nid: {msg['version']}\ndata: {json.dumps(msg)}\n\n"
                except queue.Empty:
                    yield ": keep-alive\n\n"
        finally:
            with kit_boards.STORE.lock:
                if q in b.subscribers:
                    b.subscribers.remove(q)
    return StreamingResponse(frames(), media_type="text/event-stream", headers={"Cache-Control": "no-store"})


@app.get("/libraries/{name}.json")
async def library(name: str) -> Response:
    cat = kit_catalogue.load(kit_settings().libraries)
    if name not in cat.libraries:
        return JSONResponse({"error": "no such library"}, status_code=404)
    return JSONResponse(cat.library_files([name]))


app.mount("/static", StaticFiles(directory=STATIC), name="static")
app.mount("/vendor", StaticFiles(directory=VENDOR), name="vendor")
