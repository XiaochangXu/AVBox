#coding=utf-8
import base64
import json
import os
import sys
import tempfile
import threading
import traceback

try:
    from urllib.parse import urljoin, urlparse, parse_qs
except ImportError:
    from urlparse import urljoin, urlparse, parse_qs

_PROTOCOL_OUT = sys.stdout.buffer
_PROTOCOL_IN = sys.stdin.buffer

_RUNNER_DIR = os.path.dirname(os.path.abspath(__file__))
if _RUNNER_DIR not in sys.path:
    sys.path.insert(0, _RUNNER_DIR)

import app as pyapp
from base import localProxy
from base import spider as baseSpider

_EMIT_LOCK = threading.Lock()
_HANDLES = {}
_KEYS = set()
_SITE_MAP = {}
_HANDLE_SEQ = [0]


class UnknownHandle(Exception):
    pass


def _state():
    return {
        "cache": os.path.join(tempfile.gettempdir(), "avbox-py-cache"),
        "plugin": os.path.join(_RUNNER_DIR, "plugin"),
        "proxy": "",
    }


_STATE = _state()


def _to_posix(path):
    return str(path).replace("\\", "/")


def _normalize_plugin_url(url):
    if not url:
        return ""
    if url.startswith("file:///"):
        rest = url[len("file:///"):]
        if len(rest) > 2 and rest[1] == ":":
            return "file://" + rest
    return url


def _query_extend(url):
    try:
        values = parse_qs(urlparse(url).query).get("extend")
    except Exception:
        return ""
    if not values:
        return ""
    return values[0]


def _url_by_api(api):
    site = _SITE_MAP.get(api)
    if not site:
        return ""
    key = site.get("key") or ""
    url = site.get("ext") or ""
    if not key or not url:
        return ""
    if key in _KEYS:
        return ""
    return url


def _dependence_url(base_url, api):
    if not api:
        return ""
    dep = api if api.endswith(".py") else api + ".py"
    return urljoin(_normalize_plugin_url(base_url), dep)


def _spider_name(spider):
    getter = getattr(spider, "getName", None)
    if not callable(getter):
        return ""
    try:
        name = getter()
    except Exception:
        return ""
    return "" if name is None else str(name)


def _handle_entry(req):
    handle = req.get("handle") or ""
    entry = _HANDLES.get(handle)
    if entry is None:
        raise UnknownHandle(handle)
    return handle, entry


def _spider_of(req):
    return _handle_entry(req)[1]["spider"]


def _sites_of(req):
    return req.get("sites") or []


def _encode(value):
    if isinstance(value, (bytes, bytearray)):
        return {"$b64": base64.b64encode(bytes(value)).decode("ascii")}
    if isinstance(value, dict):
        return {str(k): _encode(v) for k, v in value.items()}
    if isinstance(value, (list, tuple)):
        return [_encode(v) for v in value]
    return value


def _emit(payload):
    line = json.dumps(payload, ensure_ascii=False)
    _PROTOCOL_OUT.write(line.encode("utf-8"))
    _PROTOCOL_OUT.write(b"\n")
    _PROTOCOL_OUT.flush()


def _apply_config(req):
    _SITE_MAP.clear()
    for site in _sites_of(req):
        if not isinstance(site, dict):
            continue
        api = site.get("api") or ""
        if api:
            _SITE_MAP[api] = site
    plugin_root = req.get("plugin_root")
    if plugin_root:
        _STATE["plugin"] = plugin_root
    baseSpider.configurePluginRoot(_STATE["plugin"])


def _apply_runtime(req):
    cache = req.get("cache")
    if cache:
        _STATE["cache"] = cache
    proxy = req.get("proxy")
    if proxy:
        _STATE["proxy"] = proxy
        localProxy.configure(proxy)
    plugin_root = req.get("plugin_root")
    if plugin_root:
        _STATE["plugin"] = plugin_root
    baseSpider.configurePluginRoot(_STATE["plugin"])


def op_ping(req):
    return {"pong": True, "handles": len(_HANDLES), "keys": len(_KEYS)}


def op_config(req):
    _apply_config(req)
    return None


def op_start(req):
    key = req.get("key") or ""
    url = req.get("plugin") or ""
    if not key or not url:
        raise ValueError("start requires key and plugin")
    _apply_runtime(req)
    cache = _STATE["cache"]
    path = _to_posix(pyapp.downloadPlugin(cache, _normalize_plugin_url(url)))
    if not os.path.exists(path):
        raise RuntimeError("plugin download failed: " + path)
    spider = pyapp.loadFromDisk(path)
    try:
        spider.siteKey = key
    except Exception:
        pass
    dependences = []
    for api in pyapp.getDependence(spider) or []:
        dependency_url = _url_by_api(api) or _dependence_url(url, api)
        if not dependency_url:
            continue
        tmp_path = _to_posix(pyapp.downloadPlugin(cache, _normalize_plugin_url(dependency_url)))
        if not os.path.exists(tmp_path):
            raise RuntimeError("plugin dependence download failed: " + str(api))
        pyapp.registerPluginAlias(api, tmp_path)
        dependences.append(api)
    extend = req.get("extend")
    if extend is None or len(extend) == 0:
        extend = _query_extend(url)
    pyapp.init(spider, extend)
    _HANDLE_SEQ[0] += 1
    handle = "h%d" % _HANDLE_SEQ[0]
    _HANDLES[handle] = {"spider": spider, "key": key}
    _KEYS.add(key)
    return {"handle": handle, "name": _spider_name(spider), "dependences": dependences}


def op_home(req):
    spider = _spider_of(req)
    filter_flag = bool(req.get("filter", True))
    return _encode(pyapp.homeContent(spider, filter_flag))


def op_home_video(req):
    spider = _spider_of(req)
    return _encode(pyapp.homeVideoContent(spider))


def op_category(req):
    spider = _spider_of(req)
    tid = req.get("tid")
    page = req.get("page")
    page = "1" if page is None else str(page)
    filter_flag = bool(req.get("filter", True))
    extend = req.get("extend")
    if not isinstance(extend, str) or len(extend) == 0:
        extend = "{}"
    return _encode(pyapp.categoryContent(spider, tid, page, filter_flag, extend))


def op_detail(req):
    spider = _spider_of(req)
    ids = req.get("ids")
    if ids is None:
        ids = [req.get("id")] if req.get("id") is not None else []
    return _encode(pyapp.detailContent(spider, json.dumps(ids, ensure_ascii=False)))


def op_search(req):
    spider = _spider_of(req)
    word = req.get("wd")
    if word is None:
        word = req.get("key")
    quick = bool(req.get("quick", False))
    return _encode(pyapp.searchContent(spider, word, quick))


def op_play(req):
    spider = _spider_of(req)
    flags = req.get("vipFlags")
    if flags is None:
        flags = []
    play_id = req.get("id")
    text = pyapp.playerContent(spider, req.get("flag"), play_id, json.dumps(flags, ensure_ascii=False))
    if _play_url_empty(text):
        try:
            sys.stderr.write("py play empty: id=%r\n" % (play_id,))
            sys.stderr.flush()
        except Exception:
            pass
    return _encode(text)


def _play_url_empty(text):
    if not isinstance(text, str):
        return False
    try:
        data = json.loads(text)
    except Exception:
        return False
    if not isinstance(data, dict):
        return False
    return not str(data.get("url") or "").strip()


def op_live(req):
    spider = _spider_of(req)
    return _encode(pyapp.liveContent(spider, req.get("url")))


def op_proxy(req):
    spider = _spider_of(req)
    params = req.get("params")
    if params is None:
        params = "{}"
    if not isinstance(params, str):
        params = json.dumps(params, ensure_ascii=False)
    return _encode(pyapp.localProxy(spider, params))


def op_destroy(req):
    handle, entry = _handle_entry(req)
    pyapp.destroy(entry["spider"])
    _HANDLES.pop(handle, None)
    _KEYS.discard(entry["key"])
    return None


_OPS = {
    "ping": op_ping,
    "config": op_config,
    "start": op_start,
    "home": op_home,
    "homeVideo": op_home_video,
    "category": op_category,
    "detail": op_detail,
    "search": op_search,
    "play": op_play,
    "live": op_live,
    "proxy": op_proxy,
    "destroy": op_destroy,
}


def _handle_line(raw):
    text = raw.decode("utf-8", "replace").strip()
    if not text:
        return
    try:
        req = json.loads(text)
    except Exception:
        _emit({"rid": None, "ok": False, "error": "invalid json"})
        return
    if not isinstance(req, dict):
        _emit({"rid": None, "ok": False, "error": "request must be an object"})
        return
    rid = req.get("rid")
    try:
        handler = _OPS.get(req.get("op"))
        if handler is None:
            raise ValueError("unknown op: " + str(req.get("op")))
        result = handler(req)
        response = {"rid": rid, "ok": True}
        if result is not None:
            response["result"] = result
        _emit(response)
    except UnknownHandle as ex:
        _emit({"rid": rid, "ok": False, "error": "unknown handle: " + str(ex)})
    except Exception as ex:
        traceback.print_exc()
        _emit({"rid": rid, "ok": False, "error": "%s: %s" % (type(ex).__name__, ex)})


def serve():
    sys.stdout = sys.stderr
    while True:
        raw = _PROTOCOL_IN.readline()
        if not raw:
            break
        threading.Thread(target=_handle_line, args=(raw,), daemon=True).start()


if __name__ == "__main__":
    serve()
