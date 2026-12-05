package com.github.avbox.osc.ui.page

data class FollowRowModel(
    val id: Int,
    val cid: String?,
    val sourceKey: String?,
    val vodId: String?,
    val name: String?,
    val pic: String?,
    val updateDays: String,
    val updateHour: Int,
    val addedTime: Long,
)
