package com.workflowai.gemora.core.model.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public final class ArgbColorTest {
    @Test
    public void acceptsOnlyWhitelistedHexForms() {
        assertEquals("#FFFF0099", ArgbColor.Companion.parseOrNull("#F09").toHexString());
        assertEquals("#FF12ABEF", ArgbColor.Companion.parseOrNull("#12ABEF").toHexString());
        assertEquals("#8012ABEF", ArgbColor.Companion.parseOrNull("#8012ABEF").toHexString());
        assertNull(ArgbColor.Companion.parseOrNull("red"));
        assertNull(ArgbColor.Companion.parseOrNull("#12"));
        assertNull(ArgbColor.Companion.parseOrNull("#GGGGGG"));
    }
}
