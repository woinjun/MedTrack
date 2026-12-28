package com.medtrack.data

import android.content.Context
import androidx.room.Room
import com.medtrack.database.AppSettingsEntity
import com.medtrack.database.MedTrackDatabase
import com.medtrack.database.SettingsDao
import com.medtrack.model.AppPreferences
import com.medtrack.model.ThemeMode
import com.medtrack.model.validated
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SettingsRepository {
    val preferences: Flow<AppPreferences>
    suspend fun save(preferences: AppPreferences)
}

@Singleton
class LocalSettingsRepository @Inject constructor(private val dao: SettingsDao) : SettingsRepository {
    override val preferences = dao.observe().map { entity ->
        AppPreferences(
            spaceName = entity?.spaceName ?: "我的业务空间",
            theme = ThemeMode.entries.firstOrNull { it.name == entity?.theme } ?: ThemeMode.SYSTEM,
        )
    }
    override suspend fun save(preferences: AppPreferences) {
        val value = preferences.validated()
        dao.save(AppSettingsEntity(spaceName = value.spaceName, theme = value.theme.name))
    }
}

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides @Singleton fun database(@ApplicationContext context: Context): MedTrackDatabase =
        Room.databaseBuilder(context, MedTrackDatabase::class.java, "medtrack.db").build()
    @Provides fun dao(db: MedTrackDatabase): SettingsDao = db.settingsDao()
    @Provides fun repository(impl: LocalSettingsRepository): SettingsRepository = impl
}
