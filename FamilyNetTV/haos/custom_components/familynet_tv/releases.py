"""Read-only mirror of signed releases from a single private repository."""
import asyncio
from hashlib import sha256
import re
from time import monotonic
from urllib.parse import urlsplit
import aiohttp

API = "https://api.github.com/repos/infernal2210/FamilyNet-TV"
TAG = re.compile(r"familynet-tv-build-([1-9][0-9]{0,8})")
NAME = re.compile(r"^FamilyNet-TV-Version:\s*([0-9]+\.[0-9]+\.[0-9]+-b[0-9]+)\s*$", re.M)
DIGEST = re.compile(r"sha256:([a-f0-9]{64})")
MAX_APK = 24 * 1024 * 1024


def pick(releases):
    best = None
    for release in releases:
        if release.get("draft") or not release.get("prerelease"):
            continue
        tag = TAG.fullmatch(release.get("tag_name", ""))
        name = NAME.search(release.get("body") or "")
        if not (tag and name and name[1].endswith("-b" + tag[1])):
            continue
        code = 100000 + int(tag[1])
        if best and code <= best["version_code"]:
            continue
        for asset in release.get("assets", []):
            if asset.get("name") != "FamilyNet-TV.apk" or asset.get("state") != "uploaded":
                continue
            digest = DIGEST.fullmatch(asset.get("digest") or "")
            size, identifier = asset.get("size"), asset.get("id")
            if digest and type(identifier) is int and identifier > 0 and type(size) is int and 0 < size <= MAX_APK:
                best = {"version_code": code, "version_name": name[1], "asset_id": identifier,
                        "size": size, "sha256": digest[1]}
                break
    return best


class Releases:
    def __init__(self, session, token):
        self.session = session
        self.token = token
        self.metadata = None
        self.until = 0
        self.apk_id = None
        self.apk = None
        self.lock = asyncio.Lock()

    def headers(self, accept):
        return {"Authorization": f"Bearer {self.token}", "Accept": accept,
                "X-GitHub-Api-Version": "2022-11-28"}

    async def latest(self):
        if not self.token:
            raise RuntimeError
        async with self.lock:
            if monotonic() < self.until:
                return self.metadata
            async with self.session.get(API + "/releases?per_page=30",
                    headers=self.headers("application/vnd.github+json"),
                    allow_redirects=False, timeout=aiohttp.ClientTimeout(total=15)) as response:
                if response.status != 200:
                    raise RuntimeError
                self.metadata = pick(await response.json())
            self.until = monotonic() + 300
            return self.metadata

    async def download(self, identifier):
        expected = await self.latest()
        if not expected or identifier != expected["asset_id"]:
            raise KeyError
        async with self.lock:
            if self.apk_id == identifier:
                return self.apk
            async with self.session.get(API + f"/releases/assets/{identifier}",
                    headers=self.headers("application/octet-stream"),
                    allow_redirects=False, timeout=aiohttp.ClientTimeout(total=50)) as response:
                if response.status == 200:
                    data = await self.read(response, expected["size"])
                elif response.status == 302:
                    redirect = response.headers.get("Location", "")
                    uri = urlsplit(redirect)
                    if uri.scheme != "https" or uri.hostname not in (
                        "release-assets.githubusercontent.com", "objects.githubusercontent.com"
                    ) or uri.username or uri.password or uri.port not in (443, None):
                        raise RuntimeError
                    # Do not forward the GitHub credential to the storage host.
                    async with self.session.get(redirect, allow_redirects=False,
                            timeout=aiohttp.ClientTimeout(total=50)) as blob:
                        data = await self.read(blob, expected["size"])
                else:
                    raise RuntimeError
            if sha256(data).hexdigest() != expected["sha256"]:
                raise RuntimeError
            self.apk = data
            self.apk_id = identifier
            return data

    @staticmethod
    async def read(response, size):
        if response.status != 200:
            raise RuntimeError
        data = bytearray()
        async for part in response.content.iter_chunked(65536):
            data.extend(part)
            if len(data) > size:
                raise RuntimeError
        if len(data) != size:
            raise RuntimeError
        return bytes(data)
