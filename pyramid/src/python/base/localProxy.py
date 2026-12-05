_PROXY_BASE_URL = ""


def configure(base_url):
    global _PROXY_BASE_URL
    _PROXY_BASE_URL = (base_url or "").rstrip("/")


def _port_of(base_url):
    from urllib.parse import urlparse
    parsed = urlparse(base_url)
    if parsed.port:
        return parsed.port
    return 443 if parsed.scheme == "https" else 80


def _bridge():
    try:
        from com.github.catvod import Proxy as CatVodProxy
    except ImportError:
        return None
    return CatVodProxy


def _require_bridge():
    bridge = _bridge()
    if bridge is None:
        raise RuntimeError("localProxy base url is not configured and Chaquopy bridge is unavailable")
    return bridge


class Proxy:
    def getUrl(self, local):
        if _PROXY_BASE_URL:
            return _PROXY_BASE_URL
        return _require_bridge().getUrl(local).replace('/proxy', '')

    def getPort(self):
        if _PROXY_BASE_URL:
            return _port_of(_PROXY_BASE_URL)
        return _require_bridge().getPort()
