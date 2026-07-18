package com.workflowai.gemora.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibilitySanitizerTest {

    @Test
    fun `Test 1 - HTML comments are stripped from visible content`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val result = sanitizer.append("Hello <!-- this is hidden -->World")
        assertEquals("Hello World", result + sanitizer.finish())
    }

    @Test
    fun `Test 2 - think tags are stripped from visible content`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val result = sanitizer.append("Before <think>internal reasoning</think> After")
        assertEquals("Before  After", result + sanitizer.finish())
    }

    @Test
    fun `Test 3 - analysis tags are stripped`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val result = sanitizer.append("Text <analysis>step by step</analysis> end")
        assertEquals("Text  end", result + sanitizer.finish())
    }

    @Test
    fun `Test 4 - hidden blocks do not flash when split across chunks`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val r1 = sanitizer.append("Hello <!--hid")
        assertEquals("Hello ", r1)

        val r2 = sanitizer.append("den-->World")
        assertEquals("World", r2 + sanitizer.finish())
    }

    @Test
    fun `Test 5 - think tag split across chunks does not flash`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val r1 = sanitizer.append("Before <thi")
        assertEquals("Before ", r1)

        val r2 = sanitizer.append("nk>hidden</think> After")
        assertEquals(" After", r2 + sanitizer.finish())
    }

    @Test
    fun `Test 6 - unclosed think block does not leak`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val result = sanitizer.append("Start <think>never closed")
        assertEquals("Start ", result + sanitizer.finish())
    }

    @Test
    fun `Test 7 - legitimate markup passes through`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val result = sanitizer.append("<details><summary>Title</summary>Content</details>")
        assertEquals("<details><summary>Title</summary>Content</details>", result + sanitizer.finish())
    }

    @Test
    fun `Test 8 - font tag passes through`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val result = sanitizer.append("<font color=\"#FF1493\">colored text</font>")
        assertEquals("<font color=\"#FF1493\">colored text</font>", result + sanitizer.finish())
    }

    @Test
    fun `Test 9 - copy visible does not contain think content`() {
        val sanitizer = StreamingVisibilitySanitizer()
        val visible = sanitizer.append("Story text <think>analysis</think> more story")
        val result = visible + sanitizer.finish()
        assertFalse("Visible text must not contain think content", result.contains("analysis"))
        assertTrue("Visible text must contain story", result.contains("Story text"))
        assertTrue("Visible text must contain more story", result.contains("more story"))
    }
}
