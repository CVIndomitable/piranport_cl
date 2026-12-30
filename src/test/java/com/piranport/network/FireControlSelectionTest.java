package com.piranport.network;

import org.junit.jupiter.api.Test;

import static com.piranport.network.FireControlPayload.FireAction.*;
import static org.junit.jupiter.api.Assertions.*;

class FireControlSelectionTest {
    @Test
    void onlySneakingSingleSelectionOutsideReconAllowsFriendlyTargets() {
        assertTrue(LOCK.allowsFriendlyTarget(true, false));
        assertFalse(LOCK.allowsFriendlyTarget(false, false));
        assertFalse(LOCK.allowsFriendlyTarget(true, true));
        assertFalse(LOCK.allowsFriendlyTarget(false, true));
        assertFalse(ADD.allowsFriendlyTarget(false, false));
        assertFalse(ADD.allowsFriendlyTarget(true, false));
        assertFalse(ADD.allowsFriendlyTarget(false, true));
        assertFalse(ADD.allowsFriendlyTarget(true, true));
    }
}
