package com.github.avbox.osc.api

import com.github.avbox.osc.R
import com.github.avbox.osc.bean.LiveSettingGroup
import com.github.avbox.osc.bean.LiveSettingItem
import com.github.avbox.osc.util.HistoryHelper

import java.util.ArrayList

internal object LiveSettingGroups {

    fun build(items5: List<LiveSettingItem>, historyEntries: List<String>): List<LiveSettingGroup> {
        val groupNames = listOf(
            str(R.string.live_group_line), str(R.string.live_group_scale), str(R.string.live_group_decoder),
            str(R.string.live_group_timeout), str(R.string.settings_preference_title),
            str(R.string.live_group_multi_source), str(R.string.live_group_config_switch)
        )
        val itemNames = listOf(
            emptyList<String>(),
            listOf(
                str(R.string.common_default), "16:9", "4:3",
                str(R.string.player_scale_fill), str(R.string.player_scale_origin), str(R.string.player_scale_crop)
            ),
            listOf(str(R.string.player_decode_hard), str(R.string.player_decode_soft)),
            listOf("5s", "10s", "15s", "20s", "25s", "30s"),
            listOf(
                str(R.string.live_setting_show_time), str(R.string.live_setting_show_speed),
                str(R.string.live_setting_reverse), str(R.string.live_setting_cross_group)
            ),
            items5.map { it.itemName },
            buildHistoryItems(historyEntries).map { it.itemName },
        )

        val groups = ArrayList<LiveSettingGroup>(groupNames.size)
        for (i in groupNames.indices) {
            val group = LiveSettingGroup()
            group.groupIndex = i
            group.groupName = groupNames[i]
            if (i == 5 && items5.isNotEmpty()) {
                group.liveSettingItems = ArrayList(items5.map { copyLiveSettingItem(it) })
            } else {
                val items = ArrayList<LiveSettingItem>()
                val names = itemNames[i]
                for (j in names.indices) {
                    items.add(newLiveSettingItem(j, names[j]))
                }
                group.liveSettingItems = items
            }
            groups.add(group)
        }
        return groups
    }

    fun buildHistoryItems(historyEntries: List<String>): ArrayList<LiveSettingItem> {
        val items = ArrayList<LiveSettingItem>()
        items.add(newLiveSettingItem(0, str(R.string.live_follow_vod_source)))
        for (i in historyEntries.indices) {
            items.add(newLiveSettingItem(i + 1, HistoryHelper.apiLineName(historyEntries[i])))
        }
        return items
    }

    fun replaceItems(groups: List<LiveSettingGroup>, index: Int, items: List<LiveSettingItem>): List<LiveSettingGroup> {
        val next = ArrayList<LiveSettingGroup>(groups.size)
        for (i in groups.indices) {
            val group = groups[i]
            val copy = LiveSettingGroup()
            copy.groupIndex = group.groupIndex
            copy.groupName = group.groupName
            val sourceItems = if (i == index) items else (group.liveSettingItems ?: emptyList())
            copy.liveSettingItems = ArrayList(sourceItems.map { copyLiveSettingItem(it) })
            next.add(copy)
        }
        return next
    }

    private fun str(resId: Int, vararg args: Any?): String = ApiConfig.str(resId, *args)

    private fun newLiveSettingItem(index: Int, name: String?): LiveSettingItem {
        val item = LiveSettingItem()
        item.itemIndex = index
        item.itemName = name
        return item
    }

    private fun copyLiveSettingItem(source: LiveSettingItem): LiveSettingItem {
        return newLiveSettingItem(source.itemIndex, source.itemName)
    }
}
