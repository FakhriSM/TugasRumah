package com.fsm.mynotes

import com.google.firebase.firestore.PropertyName

data class Task(
    var id: String = "",
    var title: String = "",
    var course: String = "",
    var deadline: String = "",
    @field:JvmField
    @get:PropertyName("isDone")
    @set:PropertyName("isDone")
    var isDone: Boolean = false,
    var userId: String = "",
    var createdAt: Long = System.currentTimeMillis()
)
