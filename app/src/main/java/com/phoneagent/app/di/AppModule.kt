package com.phoneagent.app.di

import android.content.Context
import androidx.room.Room
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.AppDataDao
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.PhoneAgentDatabase
import com.phoneagent.app.data.SavedWorkflowDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PhoneAgentDatabase =
        Room.databaseBuilder(context, PhoneAgentDatabase::class.java, "phone_agent.db")
            .addMigrations(
                PhoneAgentDatabase.MIGRATION_1_2,
                PhoneAgentDatabase.MIGRATION_2_3,
                PhoneAgentDatabase.MIGRATION_3_4,
                PhoneAgentDatabase.MIGRATION_4_5,
                PhoneAgentDatabase.MIGRATION_5_6,
                PhoneAgentDatabase.MIGRATION_6_7
            )
            .build()

    @Provides
    fun provideActionLogDao(db: PhoneAgentDatabase): ActionLogDao = db.actionLogDao()

    @Provides
    fun provideChatMessageDao(db: PhoneAgentDatabase): ChatMessageDao = db.chatMessageDao()

    @Provides
    fun provideSavedWorkflowDao(db: PhoneAgentDatabase): SavedWorkflowDao = db.savedWorkflowDao()

    @Provides
    fun provideAppDataDao(db: PhoneAgentDatabase): AppDataDao = db.appDataDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
}
