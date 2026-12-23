package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlatformEntity::class,
        GameEntity::class,
        PromotionEntity::class,
        EligibilityRuleEntity::class,
        GeographicRestrictionEntity::class,
        RedemptionMethodEntity::class,
        PayoutEvidenceEntity::class,
        ConsumerReportEntity::class,
        SourceDocumentEntity::class,
        VerificationRecordEntity::class,
        ScoreSnapshotEntity::class,
        DiscoveryEventEntity::class,
        UserSavedSearchEntity::class,
        UserAlertEntity::class,
        RedemptionRecordEntity::class,
        DiscoveryQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformDao
    abstract fun gameDao(): GameDao
    abstract fun promotionDao(): PromotionDao
    abstract fun eligibilityRuleDao(): EligibilityRuleDao
    abstract fun geographicRestrictionDao(): GeographicRestrictionDao
    abstract fun redemptionMethodDao(): RedemptionMethodDao
    abstract fun payoutEvidenceDao(): PayoutEvidenceDao
    abstract fun consumerReportDao(): ConsumerReportDao
    abstract fun sourceDocumentDao(): SourceDocumentDao
    abstract fun verificationRecordDao(): VerificationRecordDao
    abstract fun scoreSnapshotDao(): ScoreSnapshotDao
    abstract fun discoveryEventDao(): DiscoveryEventDao
    abstract fun savedSearchDao(): SavedSearchDao
    abstract fun userAlertDao(): UserAlertDao
    abstract fun redemptionRecordDao(): RedemptionRecordDao
    abstract fun discoveryQueueDao(): DiscoveryQueueDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cashquest_radar.db"
                )
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
