package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.quant.AdaptiveQuantCalibrator
import com.example.quant.BasketballSlip
import com.example.quant.BetStatus
import com.example.quant.CrossSportSlip
import com.example.quant.GeneratedSlip
import com.example.quant.ProSportSlip
import com.example.quant.RoiSummary
import com.example.quant.SportMode
import com.example.quant.StakeMode
import com.example.quant.TennisSlip
import com.example.quant.TrackedLegRecord
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Entity(tableName = "bet_slips")
data class BetSlipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val cycleLabel: String,
    val slipCategory: String,
    val title: String,
    val selectionsSummary: String,
    val combinedOdd: Double,
    val stake: Double,
    val isFreebet: Boolean,
    val expectedValue: Double,
    val trueProbability: Double,
    val status: String = BetStatus.PENDING.dbValue,
    val netProfit: Double = 0.0,
    val legsJson: String = "",
    val settlementReport: String = "",
    val autoSettled: Boolean = false
)

@Entity(tableName = "cached_analysis")
data class CachedAnalysisEntity(
    @PrimaryKey val id: Int = 1,
    val updatedAtMillis: Long,
    val cycleCode: String,
    val startDateIso: String,
    val endDateIso: String,
    val exactDatesCsv: String,
    val payloadJson: String
)

@Dao
interface BetSlipDao {
    @Query("SELECT * FROM bet_slips ORDER BY createdAtMillis DESC, id DESC")
    fun observeAllSlips(): Flow<List<BetSlipEntity>>

    @Query("SELECT * FROM bet_slips WHERE status = 'PENDING' ORDER BY createdAtMillis DESC")
    suspend fun getPendingSlips(): List<BetSlipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSlip(slip: BetSlipEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSlips(slips: List<BetSlipEntity>)

    @Query("UPDATE bet_slips SET status = :status, netProfit = :netProfit WHERE id = :id")
    suspend fun updateSlipOutcome(id: Long, status: String, netProfit: Double)

    @Query("UPDATE bet_slips SET status = :status, netProfit = :netProfit, settlementReport = :settlementReport, autoSettled = :autoSettled WHERE id = :id")
    suspend fun updateSlipSettlement(
        id: Long,
        status: String,
        netProfit: Double,
        settlementReport: String,
        autoSettled: Boolean
    )

    @Query("DELETE FROM bet_slips WHERE id = :id")
    suspend fun deleteSlip(id: Long)

    @Query("DELETE FROM bet_slips")
    suspend fun clearAll()
}

@Dao
interface CachedAnalysisDao {
    @Query("SELECT * FROM cached_analysis WHERE id = :slotId LIMIT 1")
    suspend fun getBySlot(slotId: Int): CachedAnalysisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedAnalysisEntity)

    @Query("DELETE FROM cached_analysis")
    suspend fun clear()
}

@Database(
    entities = [BetSlipEntity::class, CachedAnalysisEntity::class],
    version = 3,
    exportSchema = false
)
abstract class BetDatabase : RoomDatabase() {
    abstract fun betSlipDao(): BetSlipDao
    abstract fun cachedAnalysisDao(): CachedAnalysisDao

    companion object {
        @Volatile
        private var INSTANCE: BetDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_analysis` (
                        `id` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `cycleCode` TEXT NOT NULL,
                        `startDateIso` TEXT NOT NULL,
                        `endDateIso` TEXT NOT NULL,
                        `exactDatesCsv` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `bet_slips` ADD COLUMN `legsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `bet_slips` ADD COLUMN `settlementReport` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `bet_slips` ADD COLUMN `autoSettled` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): BetDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BetDatabase::class.java,
                    "betquant_ai.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class BetHistoryRepository(private val dao: BetSlipDao) {

    val allSlips: Flow<List<BetSlipEntity>> = dao.observeAllSlips()

    suspend fun getPendingSlips(): List<BetSlipEntity> = dao.getPendingSlips()

    suspend fun saveGeneratedSlip(slip: GeneratedSlip, cycleLabel: String): Long {
        return dao.insertSlip(slip.toEntity(cycleLabel))
    }

    suspend fun saveGeneratedSlips(slips: List<GeneratedSlip>, cycleLabel: String) {
        dao.insertSlips(slips.map { it.toEntity(cycleLabel) })
    }

    suspend fun saveBasketballSlip(slip: BasketballSlip, cycleLabel: String): Long {
        return dao.insertSlip(slip.toEntity(cycleLabel))
    }

    suspend fun saveBasketballSlips(slips: List<BasketballSlip>, cycleLabel: String) {
        dao.insertSlips(slips.map { it.toEntity(cycleLabel) })
    }

    suspend fun saveTennisSlip(slip: TennisSlip, cycleLabel: String): Long {
        return dao.insertSlip(slip.toEntity(cycleLabel))
    }

    suspend fun saveTennisSlips(slips: List<TennisSlip>, cycleLabel: String) {
        dao.insertSlips(slips.map { it.toEntity(cycleLabel) })
    }

    suspend fun saveProSportSlip(slip: ProSportSlip, cycleLabel: String): Long {
        return dao.insertSlip(slip.toEntity(cycleLabel))
    }

    suspend fun saveProSportSlips(slips: List<ProSportSlip>, cycleLabel: String) {
        dao.insertSlips(slips.map { it.toEntity(cycleLabel) })
    }

    suspend fun saveWhatsAppTip(
        sport: SportMode,
        matchTitle: String,
        selectionSummary: String,
        odd: Double,
        stake: Double,
        trueProbability: Double,
        isLive: Boolean,
        trackedLegs: List<TrackedLegRecord> = emptyList()
    ): Long {
        val sportIcon = when (sport) {
            SportMode.FOOTBALL -> "⚽"
            SportMode.BASKETBALL -> "🏀"
            SportMode.TENNIS -> "🎾"
            SportMode.HOCKEY -> "🏒"
            SportMode.AMERICAN_FOOTBALL -> "🏈"
            SportMode.BASEBALL -> "⚾"
            SportMode.MMA -> "🥊"
        }
        val modeTag = if (isLive) "LIVE" else "PRÉ"
        val safeOdd = odd.coerceAtLeast(1.01)
        val safeProb = trueProbability.coerceIn(0.0, 1.0)
        val ev = if (safeProb > 0.0) (safeProb * safeOdd) - 1.0 else 0.0
        val entity = BetSlipEntity(
            cycleLabel = "$sportIcon $modeTag • WhatsApp",
            slipCategory = "WHATSAPP_TIP",
            title = matchTitle,
            selectionsSummary = selectionSummary,
            combinedOdd = safeOdd,
            stake = stake.coerceAtLeast(0.5),
            isFreebet = false,
            expectedValue = ev,
            trueProbability = safeProb,
            legsJson = if (trackedLegs.isNotEmpty()) {
                AdaptiveQuantCalibrator.encodeLegsJson(trackedLegs)
            } else {
                ""
            }
        )
        return dao.insertSlip(entity)
    }

    suspend fun saveCrossSportSlip(slip: CrossSportSlip, cycleLabel: String): Long {
        return dao.insertSlip(slip.toEntity(cycleLabel))
    }

    suspend fun saveCrossSportSlips(slips: List<CrossSportSlip>, cycleLabel: String) {
        slips.forEach { dao.insertSlip(it.toEntity(cycleLabel)) }
    }

    suspend fun updateOutcome(slip: BetSlipEntity, newStatus: BetStatus) {
        val computedNetProfit = when (newStatus) {
            BetStatus.PENDING -> 0.0
            BetStatus.WON -> slip.stake * (slip.combinedOdd - 1.0)
            BetStatus.LOST -> if (slip.isFreebet) 0.0 else -slip.stake
        }
        dao.updateSlipOutcome(
            id = slip.id,
            status = newStatus.dbValue,
            netProfit = computedNetProfit
        )
    }

    suspend fun applyAutoSettlement(
        slip: BetSlipEntity,
        newStatus: BetStatus,
        report: String,
        autoSettled: Boolean
    ) {
        val computedNetProfit = when (newStatus) {
            BetStatus.PENDING -> 0.0
            BetStatus.WON -> slip.stake * (slip.combinedOdd - 1.0)
            BetStatus.LOST -> if (slip.isFreebet) 0.0 else -slip.stake
        }
        dao.updateSlipSettlement(
            id = slip.id,
            status = newStatus.dbValue,
            netProfit = computedNetProfit,
            settlementReport = report,
            autoSettled = autoSettled
        )
    }

    suspend fun deleteSlip(id: Long) = dao.deleteSlip(id)

    suspend fun clearHistory() = dao.clearAll()

    companion object {
        fun computeRoiSummary(slips: List<BetSlipEntity>): RoiSummary {
            val settled = slips.filter { BetStatus.fromDb(it.status) != BetStatus.PENDING }
            val won = settled.count { BetStatus.fromDb(it.status) == BetStatus.WON }
            val lost = settled.count { BetStatus.fromDb(it.status) == BetStatus.LOST }
            val pending = slips.size - settled.size

            val winRate = if (settled.isNotEmpty()) (won.toDouble() / settled.size) * 100.0 else 0.0
            val totalStakedReal = settled.filter { !it.isFreebet }.sumOf { it.stake }
            val totalStakedAll = settled.sumOf { it.stake }
            val totalNetProfit = settled.sumOf { it.netProfit }
            val freebetProfit = settled.filter { it.isFreebet }.sumOf { it.netProfit }

            val denominator = if (totalStakedReal > 0.0) totalStakedReal else totalStakedAll
            val roi = if (denominator > 0.0) (totalNetProfit / denominator) * 100.0 else 0.0

            val chronologicalSettled = settled.sortedBy { it.createdAtMillis }
            val curve = mutableListOf(0.0)
            var running = 0.0
            for (item in chronologicalSettled) {
                running += item.netProfit
                curve.add(running)
            }

            return RoiSummary(
                totalSlips = slips.size,
                settledCount = settled.size,
                wonCount = won,
                lostCount = lost,
                pendingCount = pending,
                winRatePercent = winRate,
                totalStakedReal = totalStakedReal,
                totalNetProfit = totalNetProfit,
                roiPercent = roi,
                freebetNetProfit = freebetProfit,
                equityCurvePoints = curve
            )
        }
    }
}

private fun parseMatchTeams(matchLabel: String): Pair<String, String> {
    val parts = matchLabel.split(Regex("\\s+vs\\s+", RegexOption.IGNORE_CASE))
    return if (parts.size >= 2) parts[0].trim() to parts[1].trim() else matchLabel.trim() to ""
}

private fun inferIsoDateFromKickoffWet(kickoffWet: String): String {
    val m = Regex("(\\d{2})/(\\d{2})").find(kickoffWet)
    val tz = TimeZone.getTimeZone("Europe/Lisbon")
    val now = Date()
    val year = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = tz }.format(now)
    return if (m != null) {
        "$year-${m.groupValues[2]}-${m.groupValues[1]}"
    } else {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(now)
    }
}

private fun extractNumericLine(text: String): Double {
    val m = Regex("([+-]?\\d+(?:[.,]\\d+)?)").find(text) ?: return Double.NaN
    return m.groupValues[1].replace(",", ".").toDoubleOrNull() ?: Double.NaN
}

private fun GeneratedSlip.toEntity(cycleLabel: String): BetSlipEntity {
    val summary = selections.joinToString("\n") { leg ->
        val edgeSign = if (leg.edge >= 0) "+" else ""
        String.format(
            Locale.US,
            "%s • %s @ %.2f (Edge %s%.1f%%)",
            leg.matchLabel,
            leg.effectiveDisplayName,
            leg.odd,
            edgeSign,
            leg.edge * 100.0
        )
    }
    val trackedLegs = selections.map { leg ->
        val (h, a) = parseMatchTeams(leg.matchLabel)
        val code = leg.market.name
        TrackedLegRecord(
            sport = SportMode.FOOTBALL.name,
            matchId = leg.matchId,
            competition = leg.competition,
            homeTeam = h,
            awayTeam = a,
            marketCode = code,
            marketLabel = leg.effectiveDisplayName,
            numericLine = extractNumericLine(leg.effectiveDisplayName),
            odd = leg.odd,
            predictedProb = leg.trueProbability,
            kickoffIsoDate = inferIsoDateFromKickoffWet(leg.kickoffWet),
            marketFamily = AdaptiveQuantCalibrator.classifyFootballMarketFamily(code)
        )
    }
    return BetSlipEntity(
        cycleLabel = cycleLabel,
        slipCategory = type.code,
        title = title,
        selectionsSummary = summary,
        combinedOdd = combinedOdd,
        stake = stake,
        isFreebet = stakeMode == StakeMode.FREEBET,
        expectedValue = expectedValue,
        trueProbability = combinedTrueProb,
        legsJson = AdaptiveQuantCalibrator.encodeLegsJson(trackedLegs)
    )
}

private fun CrossSportSlip.toEntity(cycleLabel: String): BetSlipEntity {
    val summary = selections.joinToString("\n") { leg ->
        val sportEmoji = if (leg.sport == SportMode.BASKETBALL) "🏀" else "🎾"
        val edgeSign = if (leg.edge >= 0) "+" else ""
        String.format(
            Locale.US,
            "%s %s (%s) • %s @ %.2f (Edge %s%.1f%%)",
            sportEmoji,
            leg.matchLabel,
            leg.competition,
            leg.lineLabel,
            leg.odd,
            edgeSign,
            leg.edge * 100.0
        )
    }
    val trackedLegs = selections.map { leg ->
        val (h, a) = parseMatchTeams(leg.matchLabel)
        val family = if (leg.sport == SportMode.BASKETBALL) {
            AdaptiveQuantCalibrator.FAMILY_BASKETBALL
        } else {
            AdaptiveQuantCalibrator.FAMILY_TENNIS
        }
        TrackedLegRecord(
            sport = leg.sport.name,
            matchId = leg.matchId,
            competition = leg.competition,
            homeTeam = h,
            awayTeam = a,
            marketCode = leg.marketCode,
            marketLabel = leg.lineLabel,
            numericLine = leg.numericLine,
            odd = leg.odd,
            predictedProb = leg.trueProbability,
            kickoffIsoDate = inferIsoDateFromKickoffWet(leg.kickoffWet),
            marketFamily = family
        )
    }
    return BetSlipEntity(
        cycleLabel = "🏀🎾 $cycleLabel",
        slipCategory = type.code,
        title = title,
        selectionsSummary = summary,
        combinedOdd = combinedOdd,
        stake = stake,
        isFreebet = stakeMode == StakeMode.FREEBET,
        expectedValue = expectedValue,
        trueProbability = combinedTrueProb,
        legsJson = AdaptiveQuantCalibrator.encodeLegsJson(trackedLegs)
    )
}

private fun BasketballSlip.toEntity(cycleLabel: String): BetSlipEntity {
    val summary = selections.joinToString("\n") { leg ->
        val edgeSign = if (leg.edge >= 0) "+" else ""
        String.format(
            Locale.US,
            "%s • %s @ %.2f (Edge %s%.1f%%)",
            leg.matchLabel,
            leg.lineLabel,
            leg.odd,
            edgeSign,
            leg.edge * 100.0
        )
    }
    val trackedLegs = selections.map { leg ->
        val (h, a) = parseMatchTeams(leg.matchLabel)
        TrackedLegRecord(
            sport = SportMode.BASKETBALL.name,
            matchId = leg.matchId,
            competition = leg.competition,
            homeTeam = h,
            awayTeam = a,
            marketCode = leg.market.name,
            marketLabel = leg.lineLabel,
            numericLine = extractNumericLine(leg.lineLabel),
            odd = leg.odd,
            predictedProb = leg.trueProbability,
            kickoffIsoDate = inferIsoDateFromKickoffWet(leg.kickoffWet),
            marketFamily = AdaptiveQuantCalibrator.FAMILY_BASKETBALL
        )
    }
    return BetSlipEntity(
        cycleLabel = "🏀 $cycleLabel",
        slipCategory = "BASKET_${type.code}",
        title = title,
        selectionsSummary = summary,
        combinedOdd = combinedOdd,
        stake = stake,
        isFreebet = stakeMode == StakeMode.FREEBET,
        expectedValue = expectedValue,
        trueProbability = combinedTrueProb,
        legsJson = AdaptiveQuantCalibrator.encodeLegsJson(trackedLegs)
    )
}

private fun TennisSlip.toEntity(cycleLabel: String): BetSlipEntity {
    val summary = selections.joinToString("\n") { leg ->
        val edgeSign = if (leg.edge >= 0) "+" else ""
        String.format(
            Locale.US,
            "%s • %s @ %.2f (Edge %s%.1f%%)",
            leg.matchLabel,
            leg.lineLabel,
            leg.odd,
            edgeSign,
            leg.edge * 100.0
        )
    }
    val trackedLegs = selections.map { leg ->
        val (h, a) = parseMatchTeams(leg.matchLabel)
        TrackedLegRecord(
            sport = SportMode.TENNIS.name,
            matchId = leg.matchId,
            competition = leg.competition,
            homeTeam = h,
            awayTeam = a,
            marketCode = leg.market.name,
            marketLabel = leg.lineLabel,
            numericLine = extractNumericLine(leg.lineLabel),
            odd = leg.odd,
            predictedProb = leg.trueProbability,
            kickoffIsoDate = inferIsoDateFromKickoffWet(leg.kickoffWet),
            marketFamily = AdaptiveQuantCalibrator.FAMILY_TENNIS
        )
    }
    return BetSlipEntity(
        cycleLabel = "🎾 $cycleLabel",
        slipCategory = "TENNIS_${type.code}",
        title = title,
        selectionsSummary = summary,
        combinedOdd = combinedOdd,
        stake = stake,
        isFreebet = stakeMode == StakeMode.FREEBET,
        expectedValue = expectedValue,
        trueProbability = combinedTrueProb,
        legsJson = AdaptiveQuantCalibrator.encodeLegsJson(trackedLegs)
    )
}

private fun ProSportSlip.toEntity(cycleLabel: String): BetSlipEntity {
    val summary = selections.joinToString("\n") { leg ->
        val edgeSign = if (leg.edge >= 0) "+" else ""
        String.format(
            Locale.US,
            "%s • %s @ %.2f (Edge %s%.1f%%)",
            leg.matchLabel,
            leg.lineLabel,
            leg.odd,
            edgeSign,
            leg.edge * 100.0
        )
    }
    val icon = when (sport) {
        SportMode.HOCKEY -> "🏒"
        SportMode.AMERICAN_FOOTBALL -> "🏈"
        SportMode.BASEBALL -> "⚾"
        SportMode.MMA -> "🥊"
        else -> "🏆"
    }
    val prefix = when (sport) {
        SportMode.HOCKEY -> "HOCKEY"
        SportMode.AMERICAN_FOOTBALL -> "NFL"
        SportMode.BASEBALL -> "MLB"
        SportMode.MMA -> "UFC"
        else -> "PRO"
    }
    val trackedLegs = selections.map { leg ->
        val (h, a) = parseMatchTeams(leg.matchLabel)
        TrackedLegRecord(
            sport = sport.name,
            matchId = leg.matchId,
            competition = leg.competition,
            homeTeam = h,
            awayTeam = a,
            marketCode = leg.market.name,
            marketLabel = leg.lineLabel,
            numericLine = extractNumericLine(leg.lineLabel),
            odd = leg.odd,
            predictedProb = leg.trueProbability,
            kickoffIsoDate = inferIsoDateFromKickoffWet(leg.kickoffWet),
            marketFamily = AdaptiveQuantCalibrator.FAMILY_PRO_SPORTS
        )
    }
    return BetSlipEntity(
        cycleLabel = "$icon $cycleLabel",
        slipCategory = "${prefix}_${type.code}",
        title = title,
        selectionsSummary = summary,
        combinedOdd = combinedOdd,
        stake = stake,
        isFreebet = stakeMode == StakeMode.FREEBET,
        expectedValue = expectedValue,
        trueProbability = combinedTrueProb,
        legsJson = AdaptiveQuantCalibrator.encodeLegsJson(trackedLegs)
    )
}
