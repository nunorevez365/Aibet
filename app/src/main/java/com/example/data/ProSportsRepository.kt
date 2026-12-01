package com.example.data

import android.util.Log
import com.example.quant.ProSportFetchResult
import com.example.quant.RawProSportMatchData
import com.example.quant.SportMode
import com.example.quant.TemporalCycleInfo
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ProSportsRepository"
private const val MODEL_NAME = "gemini-3.5-flash-lite"

class ProSportsRepository(
    private val espnSource: EspnProSportsDataSource = EspnProSportsDataSource()
) {
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
            }
        )
    }

    suspend fun fetchSportMatches(
        sport: SportMode,
        cycleInfo: TemporalCycleInfo,
        onStageUpdate: (String) -> Unit
    ): ProSportFetchResult {
        onStageUpdate("Passo 2/4 • A consultar calendário oficial ${sport.label}, classificações e linhas reais…")
        val payload = espnSource.fetchMatches(
            sport = sport,
            cycleInfo = cycleInfo,
            uncappedToday = false,
            fastLivePulse = false
        )
        if (payload.matches.isEmpty()) {
            throw IllegalStateException(
                payload.diagnosticError ?: "Sem jogos oficiais de ${sport.label} disponíveis no calendário ESPN atual."
            )
        }
        val windowHint = if (payload.expandedUpcomingWindow) {
            " (próxima jornada oficial ESPN carregada automaticamente)"
        } else {
            ""
        }
        return ProSportFetchResult(
            sport = sport,
            cycleInfo = payload.effectiveCycleInfo,
            matches = payload.matches,
            sources = payload.sources,
            searchQueries = listOf("ESPN • ${sport.label}"),
            modelSummaryNote = "${payload.matches.size} eventos oficiais de ${sport.label} analisados com dados reais ESPN$windowHint."
        )
    }

    suspend fun fetchAllTodayFast(
        sport: SportMode,
        todayCycleInfo: TemporalCycleInfo,
        fastLivePulse: Boolean = false
    ): EspnProSportsDataSource.ProSportFetchPayload {
        return espnSource.fetchMatches(
            sport = sport,
            cycleInfo = todayCycleInfo,
            uncappedToday = true,
            fastLivePulse = fastLivePulse
        )
    }

    suspend fun calibrateSingleMatchSentiment(match: RawProSportMatchData): RawProSportMatchData {
        val prompt = """
            Analista quantitativo de ${match.sport.label} (${match.competicao}):
            Evento: ${match.equipaCasa} vs ${match.equipaFora} (${match.dataHoraWet}).
            Projeção base: ${match.expectedHome} - ${match.expectedAway} | Linha Total: ${match.totalLine} | Handicap Casa: ${match.homeSpreadLine}.
            Estado atual: ${if (match.isLive) "AO VIVO ${match.liveScoreText}" else "Pré-Jogo"}.
            Devolve APENAS JSON: {"sentiment_score": 35..95, "sentiment_note": "frase curta em PT-PT sobre lesões, ritmo, guarda-redes/pitcher/quarterback ou estilo de combate"}.
        """.trimIndent()
        return runCatching {
            val resp = withTimeout(12_000L) { model.generateContent(prompt) }
            val text = resp.text?.trim().orEmpty()
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return match
            val obj = JSONObject(text.substring(start, end + 1))
            val score = obj.optInt("sentiment_score", match.marketSentimentScore).coerceIn(30, 96)
            val note = obj.optString("sentiment_note", "").trim()
            match.copy(
                marketSentimentScore = score,
                marketSentimentNote = note.ifBlank { match.marketSentimentNote }
            )
        }.onFailure {
            Log.w(TAG, "Single pro-sport AI calibration skipped: ${it.message}")
        }.getOrDefault(match)
    }
}
