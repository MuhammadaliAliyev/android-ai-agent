package com.phoneagent.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [ActionLogEntity::class], version = 1, exportSchema = false)
abstract class PhoneAgentDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
}
