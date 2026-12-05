package com.github.avbox.osc.bean

data class DetailTmdbImages(val key: List<Any?>, val paths: List<String>?)

data class DetailTmdbPersonState(
    val id: Int,
    val epoch: Int,
    val person: TmdbPerson?,
    val loading: Boolean,
)

data class DetailTmdbPosterPathState(val key: List<Any?>, val path: String?)
