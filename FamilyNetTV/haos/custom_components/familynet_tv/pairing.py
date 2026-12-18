"""Ephemeral device authorization rendezvous. No access or refresh tokens."""
from dataclasses import dataclass
from hmac import compare_digest
import re
import secrets
from time import monotonic

KEY = re.compile(r"[A-Za-z0-9_-]{43}")
CODE = re.compile(r"[A-Za-z0-9_-]{16,512}")


@dataclass
class Session:
    tv: str
    phone: str
    challenge: str
    expires: float
    origin: str = ""
    state: str = ""
    code: str = ""


class Pairings:
    def __init__(self, now=monotonic):
        self.items = {}
        self.now = now

    def begin(self, tv, challenge, origin=""):
        if not (KEY.fullmatch(tv) and KEY.fullmatch(challenge)):
            raise ValueError
        for key, session in list(self.items.items()):
            if session.expires <= self.now():
                del self.items[key]
        if len(self.items) >= 32:
            raise OverflowError
        identifier = secrets.token_urlsafe(32)
        session = Session(tv, secrets.token_urlsafe(32), challenge, self.now() + 300, origin)
        self.items[identifier] = session
        return identifier, session.phone

    def get(self, identifier):
        session = self.items.get(identifier)
        if session is None or session.expires <= self.now():
            raise KeyError
        return session

    def approve(self, identifier, phone, origin=""):
        session = self.get(identifier)
        if session.origin != origin or not compare_digest(session.phone, phone) or session.state:
            raise PermissionError
        session.state = secrets.token_urlsafe(32)
        return session.state, session.challenge

    def callback(self, state, code):
        if not KEY.fullmatch(state) or not CODE.fullmatch(code):
            raise ValueError
        for session in self.items.values():
            if session.state and compare_digest(session.state, state):
                if session.expires <= self.now() or session.code:
                    raise KeyError
                session.code = code
                return
        raise KeyError

    def poll(self, identifier, tv):
        session = self.get(identifier)
        if not compare_digest(session.tv, tv):
            raise PermissionError
        if session.code:
            del self.items[identifier]
            return {"code": session.code}
        return {"pending": True}
