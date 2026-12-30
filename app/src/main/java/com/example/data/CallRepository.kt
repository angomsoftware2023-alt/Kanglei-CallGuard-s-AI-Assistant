package com.example.data

import kotlinx.coroutines.flow.Flow

class CallRepository(
    private val blockedDao: BlockedNumberDao,
    private val callLogDao: CallLogDao
) {
    val blockedNumbers: Flow<List<BlockedNumberEntity>> = blockedDao.observeAll()
    val blockedCount: Flow<Int> = blockedDao.observeCount()
    val recentCalls: Flow<List<CallLogEntity>> = callLogDao.observeRecent()

    fun observeBlockedById(id: Long): Flow<BlockedNumberEntity?> = blockedDao.observeById(id)

    suspend fun findBlocked(phoneNumber: String): BlockedNumberEntity? {
        return blockedDao.findByNormalizedNumber(normalizePhoneNumber(phoneNumber))
    }

    suspend fun recordBlockedAttempt(phoneNumber: String): BlockedNumberEntity? {
        val existing = findBlocked(phoneNumber) ?: return null
        val now = System.currentTimeMillis()
        blockedDao.incrementAttempt(existing.id, now)
        return existing.copy(attemptCount = existing.attemptCount + 1, lastAttemptAt = now)
    }

    suspend fun blockNumber(
        phoneNumber: String,
        callerName: String,
        organization: String = "",
        reason: String,
        urgency: CallUrgency = CallUrgency.LOW,
        aiSummary: String = "",
        transcript: List<TranscriptMessage> = emptyList(),
        source: String = "AI_SCREENED"
    ): Long {
        val normalized = normalizePhoneNumber(phoneNumber)
        val existing = blockedDao.findByNormalizedNumber(normalized)
        val now = System.currentTimeMillis()
        val entry = if (existing != null) {
            existing.copy(
                phoneNumber = phoneNumber.ifBlank { existing.phoneNumber },
                callerName = callerName.ifBlank { existing.callerName },
                organization = organization.ifBlank { existing.organization },
                reason = reason.ifBlank { existing.reason },
                urgency = urgency.name,
                aiSummary = aiSummary.ifBlank { existing.aiSummary },
                transcriptJson = if (transcript.isNotEmpty()) encodeTranscript(transcript) else existing.transcriptJson,
                lastAttemptAt = now,
                attemptCount = existing.attemptCount + 1
            )
        } else {
            BlockedNumberEntity(
                phoneNumber = phoneNumber,
                normalizedNumber = normalized,
                callerName = callerName.ifBlank { "Unknown Caller" },
                organization = organization,
                reason = reason.ifBlank { "Declined during call screening" },
                urgency = urgency.name,
                aiSummary = aiSummary.ifBlank { "Automatically blocked after screening declined." },
                transcriptJson = encodeTranscript(transcript),
                blockedAt = now,
                lastAttemptAt = now,
                attemptCount = 1,
                source = source
            )
        }
        return blockedDao.upsert(entry)
    }

    suspend fun unblockNumber(id: Long) {
        blockedDao.deleteById(id)
    }

    suspend fun unblockByPhone(phoneNumber: String) {
        blockedDao.deleteByNormalizedNumber(normalizePhoneNumber(phoneNumber))
    }

    suspend fun logCall(
        phoneNumber: String,
        callerName: String,
        organization: String = "",
        reason: String,
        urgency: CallUrgency = CallUrgency.NORMAL,
        outcome: CallOutcome,
        aiSummary: String = "",
        transcript: List<TranscriptMessage> = emptyList(),
        durationSeconds: Int = 0
    ): Long {
        val entity = CallLogEntity(
            phoneNumber = phoneNumber,
            normalizedNumber = normalizePhoneNumber(phoneNumber),
            callerName = callerName.ifBlank { "Unknown Caller" },
            organization = organization,
            reason = reason.ifBlank { "No reason provided" },
            urgency = urgency.name,
            outcome = outcome.name,
            aiSummary = aiSummary,
            transcriptJson = encodeTranscript(transcript),
            timestamp = System.currentTimeMillis(),
            durationSeconds = durationSeconds
        )
        return callLogDao.insert(entity)
    }

    suspend fun updateCallOutcome(id: Long, outcome: CallOutcome, durationSeconds: Int = 0) {
        callLogDao.updateOutcome(id, outcome.name, durationSeconds)
    }

    suspend fun deleteCallLog(id: Long) {
        callLogDao.deleteById(id)
    }

    suspend fun clearCallLogs() {
        callLogDao.clearAll()
    }
}
