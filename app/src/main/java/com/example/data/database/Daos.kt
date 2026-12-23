package com.example.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlatformDao {
    @Query("SELECT * FROM platforms ORDER BY overallScore DESC, lastUpdatedAt DESC")
    fun observeAll(): Flow<List<PlatformEntity>>

    @Query("SELECT * FROM platforms WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<PlatformEntity?>

    @Query("SELECT * FROM platforms WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlatformEntity?

    @Query("SELECT * FROM platforms WHERE canonicalDomain = :domain LIMIT 1")
    suspend fun getByDomain(domain: String): PlatformEntity?

    @Query("SELECT * FROM platforms")
    suspend fun getAllOnce(): List<PlatformEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(platform: PlatformEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(platforms: List<PlatformEntity>)

    @Query("DELETE FROM platforms WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM platforms")
    suspend fun clearAll()
}

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY collectedAt DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE platformId = :platformId ORDER BY title ASC")
    fun observeForPlatform(platformId: String): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE platformId = :platformId")
    suspend fun getForPlatformOnce(platformId: String): List<GameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(games: List<GameEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(game: GameEntity)
}

@Dao
interface PromotionDao {
    @Query("SELECT * FROM promotions ORDER BY isExpired ASC, lastConfirmedActiveAt DESC")
    fun observeAll(): Flow<List<PromotionEntity>>

    @Query("SELECT * FROM promotions WHERE platformId = :platformId ORDER BY isExpired ASC, lastConfirmedActiveAt DESC")
    fun observeForPlatform(platformId: String): Flow<List<PromotionEntity>>

    @Query("SELECT * FROM promotions")
    suspend fun getAllOnce(): List<PromotionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(promo: PromotionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(promos: List<PromotionEntity>)

    @Query("UPDATE promotions SET isExpired = 1, isExpiringSoon = 0 WHERE expirationDate IS NOT NULL AND expirationDate < :now")
    suspend fun flagExpired(now: Long)

    @Query("UPDATE promotions SET isExpiringSoon = 1 WHERE expirationDate IS NOT NULL AND expirationDate >= :now AND expirationDate <= :threshold")
    suspend fun flagExpiringSoon(now: Long, threshold: Long)
}

@Dao
interface EligibilityRuleDao {
    @Query("SELECT * FROM eligibility_rules WHERE platformId = :platformId ORDER BY questionNumber ASC")
    fun observeForPlatform(platformId: String): Flow<List<EligibilityRuleEntity>>

    @Query("SELECT * FROM eligibility_rules WHERE platformId = :platformId ORDER BY questionNumber ASC")
    suspend fun getForPlatformOnce(platformId: String): List<EligibilityRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rules: List<EligibilityRuleEntity>)
}

@Dao
interface GeographicRestrictionDao {
    @Query("SELECT * FROM geographic_restrictions")
    fun observeAll(): Flow<List<GeographicRestrictionEntity>>

    @Query("SELECT * FROM geographic_restrictions WHERE platformId = :platformId ORDER BY stateName ASC")
    fun observeForPlatform(platformId: String): Flow<List<GeographicRestrictionEntity>>

    @Query("SELECT * FROM geographic_restrictions WHERE platformId = :platformId")
    suspend fun getForPlatformOnce(platformId: String): List<GeographicRestrictionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<GeographicRestrictionEntity>)
}

@Dao
interface RedemptionMethodDao {
    @Query("SELECT * FROM redemption_methods")
    fun observeAll(): Flow<List<RedemptionMethodEntity>>

    @Query("SELECT * FROM redemption_methods WHERE platformId = :platformId ORDER BY minCashoutUsd ASC")
    fun observeForPlatform(platformId: String): Flow<List<RedemptionMethodEntity>>

    @Query("SELECT * FROM redemption_methods WHERE platformId = :platformId")
    suspend fun getForPlatformOnce(platformId: String): List<RedemptionMethodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(methods: List<RedemptionMethodEntity>)
}

@Dao
interface PayoutEvidenceDao {
    @Query("SELECT * FROM payout_evidence ORDER BY collectedAt DESC")
    fun observeAll(): Flow<List<PayoutEvidenceEntity>>

    @Query("SELECT * FROM payout_evidence WHERE platformId = :platformId ORDER BY collectedAt DESC")
    fun observeForPlatform(platformId: String): Flow<List<PayoutEvidenceEntity>>

    @Query("SELECT * FROM payout_evidence WHERE platformId = :platformId")
    suspend fun getForPlatformOnce(platformId: String): List<PayoutEvidenceEntity>

    @Query("SELECT * FROM payout_evidence WHERE fingerprintHash = :hash LIMIT 1")
    suspend fun getByFingerprint(hash: String): PayoutEvidenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(evidence: PayoutEvidenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<PayoutEvidenceEntity>)
}

@Dao
interface ConsumerReportDao {
    @Query("SELECT * FROM consumer_reports ORDER BY collectedAt DESC")
    fun observeAll(): Flow<List<ConsumerReportEntity>>

    @Query("SELECT * FROM consumer_reports WHERE platformId = :platformId ORDER BY collectedAt DESC")
    fun observeForPlatform(platformId: String): Flow<List<ConsumerReportEntity>>

    @Query("SELECT * FROM consumer_reports WHERE platformId = :platformId")
    suspend fun getForPlatformOnce(platformId: String): List<ConsumerReportEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: ConsumerReportEntity)
}

@Dao
interface SourceDocumentDao {
    @Query("SELECT * FROM source_documents ORDER BY collectedAt DESC")
    fun observeAll(): Flow<List<SourceDocumentEntity>>

    @Query("SELECT * FROM source_documents WHERE platformId = :platformId ORDER BY collectedAt DESC")
    fun observeForPlatform(platformId: String): Flow<List<SourceDocumentEntity>>

    @Query("SELECT * FROM source_documents WHERE normalizedUrl = :normalizedUrl LIMIT 1")
    suspend fun getByNormalizedUrl(normalizedUrl: String): SourceDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(doc: SourceDocumentEntity)
}

@Dao
interface VerificationRecordDao {
    @Query("SELECT * FROM verification_records WHERE platformId = :platformId ORDER BY verifiedAt DESC")
    fun observeForPlatform(platformId: String): Flow<List<VerificationRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: VerificationRecordEntity)
}

@Dao
interface ScoreSnapshotDao {
    @Query("SELECT * FROM score_snapshots WHERE platformId = :platformId ORDER BY capturedAt DESC")
    fun observeForPlatform(platformId: String): Flow<List<ScoreSnapshotEntity>>

    @Query("SELECT * FROM score_snapshots ORDER BY capturedAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<ScoreSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: ScoreSnapshotEntity)
}

@Dao
interface DiscoveryEventDao {
    @Query("SELECT * FROM discovery_events ORDER BY occurredAt DESC LIMIT 250")
    fun observeRecent(): Flow<List<DiscoveryEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: DiscoveryEventEntity)

    @Query("DELETE FROM discovery_events WHERE occurredAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)
}

@Dao
interface SavedSearchDao {
    @Query("SELECT * FROM user_saved_searches ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<UserSavedSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(search: UserSavedSearchEntity)

    @Query("DELETE FROM user_saved_searches WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface UserAlertDao {
    @Query("SELECT * FROM user_alerts ORDER BY createdAt DESC LIMIT 200")
    fun observeAll(): Flow<List<UserAlertEntity>>

    @Query("SELECT COUNT(*) FROM user_alerts WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alert: UserAlertEntity)

    @Query("UPDATE user_alerts SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE user_alerts SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM user_alerts WHERE createdAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)
}

@Dao
interface RedemptionRecordDao {
    @Query("SELECT * FROM redemption_records ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<RedemptionRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: RedemptionRecordEntity)

    @Update
    suspend fun update(record: RedemptionRecordEntity)

    @Query("DELETE FROM redemption_records WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DiscoveryQueueDao {
    @Query("SELECT * FROM discovery_queue ORDER BY priority DESC, scheduledAt ASC LIMIT 200")
    fun observeAll(): Flow<List<DiscoveryQueueEntity>>

    @Query("SELECT * FROM discovery_queue WHERE status = 'PENDING' ORDER BY priority DESC, scheduledAt ASC LIMIT :limit")
    suspend fun getPending(limit: Int): List<DiscoveryQueueEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(item: DiscoveryQueueEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueAll(items: List<DiscoveryQueueEntity>)

    @Query("UPDATE discovery_queue SET status = :status, lastError = :error, retryCount = :retries, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, error: String?, retries: Int, updatedAt: Long)

    @Query("UPDATE discovery_queue SET status = 'PENDING' WHERE status = 'RUNNING'")
    suspend fun recoverInterrupted()

    @Query("UPDATE discovery_queue SET status = 'PENDING', retryCount = 0, lastError = NULL WHERE status = 'FAILED'")
    suspend fun requeueFailed()

    @Query("DELETE FROM discovery_queue WHERE status = 'COMPLETED' AND updatedAt < :cutoff")
    suspend fun cleanupCompleted(cutoff: Long)

    @Query("DELETE FROM discovery_queue WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()
}
