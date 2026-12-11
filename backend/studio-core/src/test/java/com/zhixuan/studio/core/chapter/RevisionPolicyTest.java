package com.zhixuan.studio.core.chapter;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RevisionPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void explicitSavesAlwaysCreateSnapshots() {
        assertThat(RevisionPolicy.shouldSnapshot("manual", NOW, NOW)).isTrue();
        assertThat(RevisionPolicy.shouldSnapshot("switch", NOW, NOW)).isTrue();
        assertThat(RevisionPolicy.shouldSnapshot("restore", NOW, NOW)).isTrue();
    }

    @Test
    void firstAutosaveCreatesSnapshot() {
        assertThat(RevisionPolicy.shouldSnapshot("autosave", null, NOW)).isTrue();
    }

    @Test
    void autosaveWithinFiveMinutesDoesNotCreateRepeatedSnapshots() {
        assertThat(RevisionPolicy.shouldSnapshot("autosave", NOW.minus(Duration.ofMinutes(4)), NOW)).isFalse();
        assertThat(RevisionPolicy.shouldSnapshot("autosave", NOW.minus(Duration.ofMinutes(5)), NOW)).isFalse();
    }

    @Test
    void autosaveAfterFiveMinutesCreatesSnapshot() {
        assertThat(RevisionPolicy.shouldSnapshot(
                "autosave", NOW.minus(Duration.ofMinutes(5)).minusSeconds(1), NOW)).isTrue();
    }
}
