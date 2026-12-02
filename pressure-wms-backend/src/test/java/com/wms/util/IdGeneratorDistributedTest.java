package com.wms.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdGeneratorDistributedTest {

    @AfterEach
    void tearDown() {
        IdGenerator.setDistributedSequenceProvider(null);
    }

    @Test
    void usesDistributedSequenceWhenAvailable() {
        AtomicLong seq = new AtomicLong(41);
        IdGenerator.setDistributedSequenceProvider((key, day) -> seq.incrementAndGet());

        String no1 = IdGenerator.generateInboundNo();
        String no2 = IdGenerator.generateInboundNo();

        assertTrue(no1.endsWith("00042"), "Expected seq 00042, got " + no1);
        assertTrue(no2.endsWith("00043"), "Expected seq 00043, got " + no2);
    }

    @Test
    void fallsBackToLocalCounterWhenProviderFails() {
        IdGenerator.setDistributedSequenceProvider((key, day) -> {
            throw new RuntimeException("redis unavailable");
        });

        String no1 = IdGenerator.generateOutboundNo();
        String no2 = IdGenerator.generateOutboundNo();

        assertTrue(no1.startsWith("OUT"));
        assertTrue(no2.startsWith("OUT"));
        assertNotEquals(no1, no2);
    }
}
