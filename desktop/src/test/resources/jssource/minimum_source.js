var spider = {
    home: function (filter) {
        return JSON.stringify({
            class: [
                { type_id: "1", type_name: "test-a" },
                { type_id: "2", type_name: "test-b" }
            ]
        });
    },
    homeVod: function () {
        return JSON.stringify({ list: [{ vod_id: "1", vod_name: "A" }] });
    },
    category: function (tid, pg, filter, extend) {
        return JSON.stringify({ list: [{ vod_id: "1", vod_name: "A" }], page: pg, pagecount: "1", total: "1" });
    },
    detail: function (id) {
        return JSON.stringify({ list: [{ vod_id: id, vod_name: "A" }] });
    },
    search: function (key, quick) {
        return JSON.stringify({ list: [] });
    },
    play: function (flag, id, flags) {
        return JSON.stringify({ parse: 0, url: "https://example.com/a.m3u8" });
    }
};

__JS_SPIDER__ = spider;
