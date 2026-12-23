"""Minimal in-browser stand-in for FastAPI, used ONLY by the web demo (Pyodide).

The demo imports the real backend/main.py unchanged. Route decorators return the original
functions, so the demo calls the backend's own handlers directly instead of going over HTTP.
"""


class HTTPException(Exception):
    def __init__(self, status_code: int, detail: str = ""):
        super().__init__(detail)
        self.status_code = status_code
        self.detail = detail


class WebSocketDisconnect(Exception):
    pass


class WebSocket:  # only used as a type annotation by the backend
    pass


class FastAPI:
    def __init__(self, *args, **kwargs):
        pass

    def _route(self, *args, **kwargs):
        return lambda fn: fn

    get = post = put = delete = websocket = _route