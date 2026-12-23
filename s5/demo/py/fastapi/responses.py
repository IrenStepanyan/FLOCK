"""Stand-ins for FastAPI responses (web demo only; never served)."""


class FileResponse:
    def __init__(self, path):
        self.path = path


class RedirectResponse:
    def __init__(self, url):
        self.url = url