package com.phoneagent.app.di

import android.content.Context
import androidx.room.Room
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.PhoneAgentDatabase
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
        Room.databaseBuilder(context, PhoneAgentDatabase::class.java, "phone_agent.db").build()

    @Provides
    fun provideActionLogDao(db: PhoneAgentDatabase): ActionLogDao = db.actionLogDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
}
