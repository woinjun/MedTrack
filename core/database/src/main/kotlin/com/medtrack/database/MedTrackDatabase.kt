package com.medtrack.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val spaceName: String = "我的业务空间",
    val theme: String = "SYSTEM",
)

@Entity(tableName = "dashboard_widgets")
data class DashboardWidgetEntity(
    @PrimaryKey val id: String,
    val type: String,
    val sortOrder: Int,
    val visible: Boolean = true,
    val sizePreset: String = "MEDIUM",
    val periodRule: String = "MONTH",
)

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettingsEntity?>
    @Upsert suspend fun save(settings: AppSettingsEntity)
    @Query("SELECT * FROM dashboard_widgets ORDER BY sortOrder, id")
    fun observeWidgets(): Flow<List<DashboardWidgetEntity>>
    @Upsert suspend fun saveWidget(widget: DashboardWidgetEntity)
}

@Database(entities = [AppSettingsEntity::class, DashboardWidgetEntity::class, DirectoryItem::class,
    Customer::class, Affiliation::class, FieldDefinition::class, FieldValue::class, Product::class,
    SalesOption::class,SalesConfig::class,Sale::class,SourceChoice::class,
    Voucher::class,Allocation::class,FinanceOption::class], version = 4,
    autoMigrations = [androidx.room.AutoMigration(from = 1, to = 2),androidx.room.AutoMigration(from = 2, to = 3),androidx.room.AutoMigration(from = 3, to = 4)], exportSchema = true)
abstract class MedTrackDatabase : RoomDatabase() {
    abstract fun finance():FinanceDao
    abstract fun sales():SalesDao
    abstract fun contacts(): ContactDao
    abstract fun settingsDao(): SettingsDao
    // Add explicit, tested migrations when subsequent stages introduce business tables.
    // Never enable fallbackToDestructiveMigration for a user database.
}
