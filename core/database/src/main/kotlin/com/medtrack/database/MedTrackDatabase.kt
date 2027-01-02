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

@Entity
data class Appearance(@PrimaryKey val id:Int=1,val color:String="BLUE",val font:Int=100,
    val period:String="MONTH",val configured:Boolean=false)

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettingsEntity?>
    @Upsert suspend fun save(settings: AppSettingsEntity)
    @Query("SELECT * FROM dashboard_widgets ORDER BY sortOrder, id")
    fun observeWidgets(): Flow<List<DashboardWidgetEntity>>
    @Query("SELECT * FROM Appearance WHERE id=1") suspend fun appearance():Appearance?
    @Query("SELECT * FROM dashboard_widgets ORDER BY sortOrder,id") suspend fun layout():List<DashboardWidgetEntity>
    @Query("SELECT (SELECT COUNT(*) FROM Appearance)+(SELECT COUNT(*) FROM dashboard_widgets)") fun layoutChanges():Flow<Long>
    @Query("DELETE FROM dashboard_widgets") suspend fun clearLayout()
    @Upsert suspend fun saveAppearance(value:Appearance)
    @Upsert suspend fun saveWidget(widget: DashboardWidgetEntity)
}

@Database(entities = [AppSettingsEntity::class, DashboardWidgetEntity::class, DirectoryItem::class,
    Customer::class, Affiliation::class, FieldDefinition::class, FieldValue::class, Product::class,
    SalesOption::class,SalesConfig::class,Sale::class,SourceChoice::class,
    Voucher::class,Allocation::class,FinanceOption::class,Appearance::class,MonthlyGoal::class,ProductRate::class,BookEntry::class,
    Purchase::class, PerformanceRule::class, BusinessMode::class, ProductMode::class, Revision::class, StockProduct::class, StockLink::class, StockCount::class, PurchaseExclusion::class, TerminalPlan::class, FeeSwitch::class, FundingRule::class, CompanyCredit::class], version = 21,
    autoMigrations = [
        androidx.room.AutoMigration(from = 1, to = 2),
        androidx.room.AutoMigration(from = 2, to = 3),
        androidx.room.AutoMigration(from = 3, to = 4),
        androidx.room.AutoMigration(from = 4, to = 5),
        androidx.room.AutoMigration(from = 5, to = 6),
        androidx.room.AutoMigration(from = 6, to = 7),
        androidx.room.AutoMigration(from = 7, to = 8),
        androidx.room.AutoMigration(from = 8, to = 9),
        androidx.room.AutoMigration(from = 9, to = 10),
        androidx.room.AutoMigration(from = 10, to = 11, spec = TerminalMigration::class),
        androidx.room.AutoMigration(from = 11, to = 12, spec = PairedMigration::class),
        androidx.room.AutoMigration(from = 12, to = 13),
        androidx.room.AutoMigration(from = 13, to = 14),
        androidx.room.AutoMigration(from = 14, to = 15),
        androidx.room.AutoMigration(from = 15, to = 16),
        androidx.room.AutoMigration(from = 16, to = 17),
        androidx.room.AutoMigration(from = 17, to = 18),
        androidx.room.AutoMigration(from = 18, to = 19), androidx.room.AutoMigration(from = 19, to = 20),
        androidx.room.AutoMigration(from = 20, to = 21)], exportSchema = true)
abstract class MedTrackDatabase : RoomDatabase() {
    abstract fun accounts():AccountDao
    abstract fun stock():StockDao
    abstract fun finance():FinanceDao
    abstract fun sales():SalesDao
    abstract fun contacts(): ContactDao
    abstract fun settingsDao(): SettingsDao
    // Add explicit, tested migrations when subsequent stages introduce business tables.
    // Never enable fallbackToDestructiveMigration for a user database.
}
