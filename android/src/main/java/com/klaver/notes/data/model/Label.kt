package com.klaver.notes.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity class Label(@PrimaryKey val value: String, val order: Int)
