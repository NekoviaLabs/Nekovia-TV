"""FamilyNet TV pairing and private release bridge."""
import asyncio
import json
from urllib.parse import urlencode, urlsplit

from aiohttp import ClientError, web
from homeassistant.components.http import HomeAssistantView
from homeassistant.components.http.const import KEY_HASS_USER
from homeassistant.helpers.aiohttp_client import async_get_clientsession

from .pairing import KEY, Pairings
from .releases import Releases

DOMAIN = "familynet_tv"
BASE = "/api/familynet_tv"
PAIR = BASE + "/pair"
HEAD = {"Cache-Control": "no-store", "X-Content-Type-Options": "nosniff", "Referrer-Policy": "no-referrer",
        "Content-Security-Policy": "default-src 'none'; script-src 'unsafe-inline'; connect-src 'self'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'"}


def string(obj, key):
    value = obj.get(key)
    if not isinstance(value, str) or not KEY.fullmatch(value):
        raise ValueError
    return value


async def fields(request):
    if request.content_type != "application/json" or request.content_length is None or not 1 <= request.content_length <= 512:
        raise ValueError
    raw = await asyncio.wait_for(request.content.readexactly(request.content_length), timeout=3)
    value = json.loads(raw)
    if not isinstance(value, dict):
        raise ValueError
    return value


def page(body, status=200):
    start = ('<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
             '<title>FamilyNet TV</title><style>body{background:#121c29;color:#fff;font:1.15rem system-ui;'
             'max-width:32rem;margin:10vh auto;padding:1.5rem}button{padding:.8rem 1.15rem;font:inherit}</style><h1>FamilyNet TV</h1>')
    return web.Response(text=start + body, status=status, content_type="text/html", headers=HEAD)


class PairView(HomeAssistantView):
    url = PAIR + "/{step}"
    name = "api:familynet_tv:pair"
    requires_auth = False

    def __init__(self, origin, local_origin=""):
        self.origin = origin
        self.origins = {origin} | ({local_origin} if local_origin else set())
        self.sessions = Pairings()

    def select_origin(self, body):
        origin = body.get("origin", self.origin)
        if not isinstance(origin, str) or origin not in self.origins:
            raise PermissionError
        return origin

    async def post(self, request, step):
        try:
            if step == "approve":
                if request.headers.get("Sec-Fetch-Site") not in (None, "same-origin"):
                    return self.json({"error": "invalid origin"}, 403)
                body = await fields(request)
                origin = self.select_origin(body)
                state, challenge = self.sessions.approve(string(body, "id"), string(body, "key"), origin)
                query = urlencode({"client_id": origin + PAIR + "/phone", "redirect_uri": origin + PAIR + "/callback",
                                   "state": state, "code_challenge": challenge, "code_challenge_method": "S256"})
                return self.json({"authorize": "/auth/authorize?" + query})
            if step == "begin":
                body = await fields(request)
                identifier, phone = self.sessions.begin(string(body, "tv"), string(body, "challenge"), self.select_origin(body))
                return self.json({"id": identifier, "phone": phone})
            if step == "poll":
                body = await fields(request)
                return self.json(self.sessions.poll(string(body, "id"), string(body, "tv")))
        except OverflowError:
            return self.json({"error": "busy"}, 429)
        except PermissionError:
            return self.json({"error": "pairing denied"}, 403)
        except (ValueError, KeyError, asyncio.IncompleteReadError, asyncio.TimeoutError):
            return self.json({"error": "pairing expired or invalid"}, 400)
        return self.json({"error": "unknown operation"}, 404)

    async def get(self, request, step):
        if step == "phone":
            return page("""<p>Продолжайте, только если сами открыли QR-код на домашнем телевизоре.
                Войдите отдельным пользователем Home Assistant без прав администратора.</p>
                <button id="login" disabled>Войти в Home Assistant</button>
                <p id="status" role="status"></p><script>
                const p=new URLSearchParams(location.hash.slice(1)), b=document.querySelector('#login'),
                    status=document.querySelector('#status'), id=p.get('id'), key=p.get('key');
                const valid=v=>v&&/^[A-Za-z0-9_-]{43}$/.test(v);
                if(valid(id)&&valid(key)){
                    b.disabled=false;
                    b.addEventListener('click',async()=>{
                        b.disabled=true;status.textContent='Открываю вход…';
                        try{
                            const r=await fetch(location.pathname.replace(/phone$/,'approve'),{
                                method:'POST',mode:'same-origin',credentials:'omit',
                                headers:{'Content-Type':'application/json'},body:JSON.stringify({id,key,origin:location.origin})
                            });
                            if(r.status===400||r.status===403){status.textContent='Код истёк. Создайте новый на ТВ.';return;}
                            if(!r.ok)throw Error();
                            const u=new URL((await r.json()).authorize,location.origin);
                            if(u.origin!==location.origin||u.pathname!=='/auth/authorize')throw Error();
                            history.replaceState(null,'',location.pathname);
                            location.assign(u.pathname+u.search);
                        }catch(e){b.disabled=false;status.textContent='Не удалось открыть вход. Повторите попытку.';}
                    });
                }else{status.textContent='Отсканируйте новый QR-код на ТВ.';}
                </script>""")
        if step == "callback":
            try:
                self.sessions.callback(request.query.get("state", ""), request.query.get("code", ""))
                return web.HTTPSeeOther(location=PAIR + "/done", headers=HEAD)
            except (ValueError, KeyError):
                return page("<p>Код недействителен. Откройте новый QR-код на ТВ.</p>", 400)
        if step == "done":
            return page("<p>Вход подтверждён. Посмотрите результат подключения на телевизоре.</p>")
        return self.json({"error": "unknown operation"}, 404)

    @staticmethod
    def json(data, status=200):
        return web.json_response(data, status=status, headers=HEAD)


class VerifyView(HomeAssistantView):
    url = PAIR + "/verify"
    name = "api:familynet_tv:pair:verify"
    requires_auth = True

    async def get(self, request):
        user = request[KEY_HASS_USER]
        if user.is_admin:
            return PairView.json({"error": "use a non-admin account"}, 403)
        return PairView.json({"ok": True})


class ReleaseView(HomeAssistantView):
    url = BASE + "/releases/latest"
    extra_urls = [BASE + "/releases/apk/{asset_id}"]
    name = "api:familynet_tv:releases"
    requires_auth = True

    def __init__(self, releases):
        self.releases = releases

    async def get(self, request, asset_id=None):
        try:
            if asset_id is None:
                result = await self.releases.latest()
                return PairView.json(result) if result else PairView.json({"error": "no release"}, 404)
            if not asset_id.isascii() or not asset_id.isdecimal() or len(asset_id) > 16:
                raise KeyError
            data = await self.releases.download(int(asset_id))
            return web.Response(body=data, content_type="application/vnd.android.package-archive", headers=HEAD)
        except KeyError:
            return PairView.json({"error": "no release"}, 404)
        except (RuntimeError, ValueError, ClientError, asyncio.TimeoutError):
            return PairView.json({"error": "release source unavailable"}, 503)


def https_origin(raw):
    if not isinstance(raw, str) or len(raw)>250 or any(ord(c)<33 or ord(c)>126 for c in raw):
        raise ValueError("Invalid origin")
    value = raw.rstrip("/")
    url = urlsplit(value)
    port = url.port
    if url.scheme != "https" or not url.hostname or url.username is not None or url.password is not None or url.path or url.query or url.fragment:
        raise ValueError("HTTPS origin required")
    host = "[" + url.hostname + "]" if ":" in url.hostname else url.hostname
    return "https://" + host + (f":{port}" if port and port != 443 else "")


async def async_setup(hass, config):
    settings = config.get(DOMAIN) or {}
    try:
        origin = https_origin(settings.get("public_origin", ""))
        local_origin = https_origin(settings["local_origin"]) if settings.get("local_origin") else ""
    except ValueError:
        return False
    hass.http.register_view(VerifyView)
    hass.http.register_view(PairView(origin, local_origin))
    hass.http.register_view(ReleaseView(Releases(async_get_clientsession(hass), settings.get("github_token", ""))))
    return True
