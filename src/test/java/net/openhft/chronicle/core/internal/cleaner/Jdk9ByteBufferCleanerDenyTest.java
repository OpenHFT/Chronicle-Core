/*
 * Copyright 2013-2025 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.core.internal.cleaner;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.cleaner.CleanerServiceLocator;
import net.openhft.chronicle.core.cleaner.spi.ByteBufferCleanerService;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class Jdk9ByteBufferCleanerDenyTest {

    @Test
    void cleanerServiceLocatorAndJdk9CleanerHandleDirectAndRejectHeapBuffers() {
        ByteBufferCleanerService service = CleanerServiceLocator.cleanerService();
        assertNotNull(service);
        service.clean(ByteBuffer.allocateDirect(64));

        if (Jvm.isJava9Plus()) {
            Jdk9ByteBufferCleanerService jdk9 = new Jdk9ByteBufferCleanerService();
            jdk9.clean(ByteBuffer.allocateDirect(64));
            assertThrows(IllegalArgumentException.class, () -> jdk9.clean(ByteBuffer.allocate(16)));
        }

        ByteBufferCleanerService gcManaged = Jdk9ByteBufferCleanerService.gcManagedCleaner();
        assertEquals(ByteBufferCleanerService.Impact.SOME_IMPACT, gcManaged.impact());
        gcManaged.clean(ByteBuffer.allocateDirect(32));
        assertThrows(NullPointerException.class, () -> gcManaged.clean(null));
        assertThrows(IllegalArgumentException.class, () -> gcManaged.clean(ByteBuffer.allocate(8)));
    }
}
