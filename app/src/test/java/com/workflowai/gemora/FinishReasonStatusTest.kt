package com.workflowai.gemora

import com.workflowai.gemora.core.model.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FinishReasonStatusTest {
    @Test
    fun lengthLimitsBecomeTruncatedInsteadOfCompleteOrError() {
        assertEquals(MessageStatus.TRUNCATED, messageStatusForFinishReason("length"))
        assertEquals(MessageStatus.TRUNCATED, messageStatusForFinishReason("MAX_TOKENS"))
        assertEquals(MessageStatus.TRUNCATED, messageStatusForFinishReason("max_output_tokens"))
    }

    @Test
    fun ordinaryAndMissingFinishReasonsRemainComplete() {
        assertEquals(MessageStatus.COMPLETE, messageStatusForFinishReason("stop"))
        assertEquals(MessageStatus.COMPLETE, messageStatusForFinishReason(null))
    }
}
