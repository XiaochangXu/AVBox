#coding=utf-8
from base.spider import Spider as BaseSpider


class Spider(BaseSpider):

    def init(self, extend=""):
        self.extend = extend

    def homeContent(self, filter):
        self.setCache("probe", {"hit": 1})
        cached = self.getCache("probe")
        self.delCache("probe")
        return {
            "class": [
                {"type_id": "1", "type_name": "电影"},
                {"type_id": "2", "type_name": "剧集"},
            ],
            "cacheHit": cached,
        }

    def homeVideoContent(self):
        return {"list": [{"vod_id": "1", "vod_name": "推荐一", "vod_pic": ""}]}

    def categoryContent(self, tid, pg, filter, extend):
        return {
            "list": [{"vod_id": str(tid) + "-" + str(pg), "vod_name": "分类片", "vod_pic": ""}],
            "page": pg,
            "pagecount": 1,
            "total": 1,
        }

    def detailContent(self, ids):
        return {"list": [{"vod_id": ids[0] if ids else "", "vod_name": "详情片", "vod_pic": ""}]}

    def searchContent(self, key, quick, pg="1"):
        return {"list": [{"vod_id": "s-" + str(key), "vod_name": "搜索片", "vod_pic": ""}]}

    def playerContent(self, flag, id, vipFlags):
        return {"parse": 0, "url": str(id), "header": ""}

    def localProxy(self, param):
        return [200, "application/octet-stream", b"\xff\x00\xfe", {"x-probe": "1"}]

    def getName(self):
        return "最小源"
