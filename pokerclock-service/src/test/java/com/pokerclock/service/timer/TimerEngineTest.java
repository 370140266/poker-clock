package com.pokerclock.service.timer;

import com.pokerclock.common.exception.BizException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimerEngineTest {

    private MutableClock clock;
    private TimerEngine engine;
    private List<TimerEngine.Level> levels;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(0L);
        engine = new TimerEngine(clock);
        levels = Arrays.asList(
                new TimerEngine.Level(11L, 60, false),
                new TimerEngine.Level(12L, 120, false),
                new TimerEngine.Level(13L, 30, true));
    }

    @Test
    void startsFromIdleAtFirstLevel() {
        TimerEngine.State state = new TimerEngine.State();
        assertTrue(engine.start(state, levels));
        assertEquals(TimerEngine.RUNNING, state.getStatus());
        assertEquals(0, state.getLevelIndex());
        assertEquals(0L, state.getElapsedMs());
        assertEquals(0L, state.getStartedAt());
        assertEquals(1, state.getVersion());
        assertEquals(60_000L, engine.remainingMs(state, levels));
        assertEquals(Long.valueOf(11L), engine.currentLevelId(state, levels));
    }

    @Test
    void repeatedStartIsNoOp() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        int version = state.getVersion();
        assertFalse(engine.start(state, levels));
        assertEquals(version, state.getVersion());
    }

    @Test
    void advancesToNextLevelCarryingOverrun() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        clock.advance(65_000L);
        assertTrue(engine.advanceIfDue(state, levels));
        assertEquals(1, state.getLevelIndex());
        assertEquals(5_000L, state.getElapsedMs());
        assertEquals(clock.millis(), state.getStartedAt().longValue());
        assertEquals(115_000L, engine.remainingMs(state, levels));
    }

    @Test
    void catchesUpAcrossMultipleLevelsAndEntersOvertime() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        clock.advance(185_000L); // 60s + 120s + 5s
        assertTrue(engine.advanceIfDue(state, levels));
        assertEquals(2, state.getLevelIndex());
        assertEquals(5_000L, state.getElapsedMs());
        assertEquals(TimerEngine.RUNNING, state.getStatus());

        clock.advance(25_000L);
        assertTrue(engine.advanceIfDue(state, levels));
        assertEquals(TimerEngine.OVERTIME, state.getStatus());
        assertEquals(30_000L, state.getElapsedMs());
        assertEquals(0L, engine.overtimeMs(state, levels));

        clock.advance(5_000L);
        engine.advanceIfDue(state, levels);
        assertEquals(5_000L, engine.overtimeMs(state, levels));
    }

    @Test
    void disabledAutoAdvancePausesAtBoundary() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        engine.toggleAutoAdvance(state);
        assertFalse(state.isAutoAdvance());
        clock.advance(60_000L);
        assertTrue(engine.advanceIfDue(state, levels));
        assertEquals(TimerEngine.PAUSED, state.getStatus());
        assertEquals(0, state.getLevelIndex());
        assertEquals(60_000L, state.getElapsedMs());
        assertNull(state.getStartedAt());
        assertEquals(0L, engine.remainingMs(state, levels));
    }

    @Test
    void pauseAndResumePreserveElapsedTime() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        clock.advance(20_000L);
        assertTrue(engine.pause(state, levels));
        assertEquals(TimerEngine.PAUSED, state.getStatus());
        assertEquals(20_000L, state.getElapsedMs());
        assertNull(state.getStartedAt());

        clock.advance(3_600_000L);
        assertEquals(40_000L, engine.remainingMs(state, levels));

        assertTrue(engine.start(state, levels));
        assertEquals(TimerEngine.RUNNING, state.getStatus());
        clock.advance(10_000L);
        assertEquals(30_000L, engine.remainingMs(state, levels));
    }

    @Test
    void addTimeCanExceedOriginalLevelDuration() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        assertTrue(engine.addTime(state, levels, 60_000L));
        assertEquals(-60_000L, state.getElapsedMs());
        assertEquals(120_000L, engine.remainingMs(state, levels));

        assertTrue(engine.addTime(state, levels, -30_000L));
        assertEquals(-30_000L, state.getElapsedMs());
        assertEquals(90_000L, engine.remainingMs(state, levels));
    }

    @Test
    void nextAtLastLevelIsRejected() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        engine.next(state, levels);
        engine.next(state, levels);
        assertEquals(2, state.getLevelIndex());
        BizException error = assertThrows(BizException.class, () -> engine.next(state, levels));
        assertEquals(400, error.getCode());
    }

    @Test
    void previousLeavesOvertimeAndStaysRunning() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        engine.next(state, levels);
        engine.next(state, levels);
        clock.advance(31_000L);
        engine.advanceIfDue(state, levels);
        assertEquals(TimerEngine.OVERTIME, state.getStatus());

        assertTrue(engine.previous(state, levels));
        assertEquals(1, state.getLevelIndex());
        assertEquals(TimerEngine.RUNNING, state.getStatus());
        assertEquals(0L, state.getElapsedMs());
    }

    @Test
    void finishStopsTimerAndPersistsElapsed() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        clock.advance(12_000L);
        assertTrue(engine.finish(state));
        assertEquals(TimerEngine.FINISHED, state.getStatus());
        assertEquals(12_000L, state.getElapsedMs());
        assertNull(state.getStartedAt());
        assertFalse(engine.finish(state));
        assertFalse(engine.start(state, levels));
    }

    @Test
    void resetReturnsToIdle() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        clock.advance(5_000L);
        assertTrue(engine.reset(state, levels));
        assertEquals(TimerEngine.IDLE, state.getStatus());
        assertEquals(0, state.getLevelIndex());
        assertEquals(0L, state.getElapsedMs());
        assertFalse(engine.reset(state, levels));
    }

    @Test
    void restartedTimerContinuesFromPersistedWallClock() {
        TimerEngine.State state = new TimerEngine.State();
        engine.start(state, levels);
        clock.advance(30_000L);
        engine.pause(state, levels);

        // 模拟服务重启：新的引擎实例使用同一个 Clock，读取持久化的状态
        clock.advance(60_000L);
        TimerEngine restarted = new TimerEngine(clock);
        assertEquals(30_000L, restarted.effectiveElapsed(state, clock.millis()));
        assertEquals(30_000L, restarted.remainingMs(state, levels));

        restarted.start(state, levels);
        clock.advance(15_000L);
        assertEquals(45_000L, restarted.effectiveElapsed(state, clock.millis()));
        assertEquals(15_000L, restarted.remainingMs(state, levels));
    }

    private static final class MutableClock extends Clock {
        private long millis;

        private MutableClock(long millis) {
            this.millis = millis;
        }

        void advance(long deltaMs) {
            millis += deltaMs;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }
}
