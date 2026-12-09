package com.rf.mynotes

data class Note(
    var id: String = "",
    var userId: String = "",
    var title: String = "",
    var description: String = "",
    var timestamp: Long = System.currentTimeMillis()
)
