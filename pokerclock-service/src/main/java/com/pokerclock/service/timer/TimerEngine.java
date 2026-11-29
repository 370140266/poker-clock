package com.pokerclock.service.timer;

import com.pokerclock.common.exception.BizException;

import java.time.Clock;
import java.util.List;

/**
 * 纯计时状态机：不依赖数据库，所有时间基于注入的 Clock，便于单元测试。
 *
 * 状态：IDLE -> RUNNING <-> PAUSED；最后一关结束后进入 OVERTIME；结束后 FINISHED。
 * 运行中只保存本级别已累计 elapsedMs 与 startedAt，重启后按 wall-clock 续跑。
 */
public class TimerEngine {

    public static final String IDLE = "IDLE";
    public static final String RUNNING = "RUNNING";
    public static final String PAUSED = "PAUSED";
    public static final String OVERTIME = "OVERTIME";
    public static final String FINISHED = "FINISHED";

    private final Clock clock;

    public TimerEngine() {
        this(Clock.systemDefaultZone());
    }

    public TimerEngine(Clock clock) {
        this.clock = clock;
    }

    public long now() {
        return clock.millis();
    }

    public static class Level {
        private final Long id;
        private final int durationSeconds;
        private final boolean breakLevel;

        public Level(Long id, int durationSeconds, boolean breakLevel) {
            this.id = id;
            this.durationSeconds = durationSeconds;
            this.breakLevel = breakLevel;
        }

        public Long getId() {
            return id;
        }

        public int getDurationSeconds() {
            return durationSeconds;
        }

        public boolean isBreakLevel() {
            return breakLevel;
        }

        public long durationMs() {
            return Math.max(0L, durationSeconds * 1000L);
        }
    }

    public static class State {
        private String status = IDLE;
        private int levelIndex;
        private long elapsedMs;
        private Long startedAt;
        private boolean autoAdvance = true;
        private int version;

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public int getLevelIndex() {
            return levelIndex;
        }

        public void setLevelIndex(int levelIndex) {
            this.levelIndex = levelIndex;
        }

        public long getElapsedMs() {
            return elapsedMs;
        }

        public void setElapsedMs(long elapsedMs) {
            this.elapsedMs = elapsedMs;
        }

        public Long getStartedAt() {
            return startedAt;
        }

        public void setStartedAt(Long startedAt) {
            this.startedAt = startedAt;
        }

        public boolean isAutoAdvance() {
            return autoAdvance;
        }

        public void setAutoAdvance(boolean autoAdvance) {
            this.autoAdvance = autoAdvance;
        }

        public int getVersion() {
            return version;
        }

        public void setVersion(int version) {
            this.version = version;
        }
    }

    public boolean start(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty() || FINISHED.equals(state.getStatus())) {
            return false;
        }
        if (RUNNING.equals(state.getStatus()) || OVERTIME.equals(state.getStatus())) {
            return false;
        }
        long now = clock.millis();
        if (IDLE.equals(state.getStatus())) {
            state.setLevelIndex(0);
            state.setElapsedMs(0L);
        }
        state.setStartedAt(now);
        state.setStatus(isAtLastLevelEnd(state, levels) ? OVERTIME : RUNNING);
        touch(state);
        return true;
    }

    public boolean pause(State state, List<Level> levels) {
        if (!RUNNING.equals(state.getStatus()) && !OVERTIME.equals(state.getStatus())) {
            return false;
        }
        long now = clock.millis();
        state.setElapsedMs(effectiveElapsed(state, now));
        state.setStartedAt(null);
        state.setStatus(PAUSED);
        touch(state);
        return true;
    }

    public boolean toggleAutoAdvance(State state) {
        state.setAutoAdvance(!state.isAutoAdvance());
        touch(state);
        return true;
    }

    public boolean next(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty()) {
            return false;
        }
        if (state.getLevelIndex() >= levels.size() - 1) {
            throw BizException.badRequest("已经是最后一个级别");
        }
        boolean running = RUNNING.equals(state.getStatus()) || OVERTIME.equals(state.getStatus());
        long now = clock.millis();
        state.setLevelIndex(state.getLevelIndex() + 1);
        state.setElapsedMs(0L);
        state.setStartedAt(running ? now : null);
        state.setStatus(running ? RUNNING : state.getStatus());
        touch(state);
        return true;
    }

    public boolean previous(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty()) {
            return false;
        }
        boolean running = RUNNING.equals(state.getStatus()) || OVERTIME.equals(state.getStatus());
        long now = clock.millis();
        if (state.getLevelIndex() > 0) {
            state.setLevelIndex(state.getLevelIndex() - 1);
        }
        state.setElapsedMs(0L);
        state.setStartedAt(running ? now : null);
        if (OVERTIME.equals(state.getStatus())) {
            state.setStatus(RUNNING);
        }
        touch(state);
        return true;
    }

    public boolean reset(State state, List<Level> levels) {
        boolean already = IDLE.equals(state.getStatus()) && state.getLevelIndex() == 0 && state.getElapsedMs() == 0L;
        state.setStatus(IDLE);
        state.setLevelIndex(0);
        state.setElapsedMs(0L);
        state.setStartedAt(null);
        if (!already) {
            touch(state);
        }
        return !already;
    }

    /**
     * 正数加时，负数减时；加时仅在处于暂停、运行或加时状态有效。
     * elapsedMs 允许为负，表示当前级别被延长（剩余时间可超过原级别时长）。
     */
    public boolean addTime(State state, List<Level> levels, long deltaMs) {
        if (levels == null || levels.isEmpty() || deltaMs == 0L) {
            return false;
        }
        if (!RUNNING.equals(state.getStatus()) && !OVERTIME.equals(state.getStatus())
                && !PAUSED.equals(state.getStatus())) {
            return false;
        }
        long now = clock.millis();
        state.setElapsedMs(effectiveElapsed(state, now) - deltaMs);
        if (RUNNING.equals(state.getStatus()) || OVERTIME.equals(state.getStatus())) {
            state.setStartedAt(now);
            state.setStatus(isAtLastLevelEnd(state, levels) ? OVERTIME : RUNNING);
        }
        touch(state);
        return true;
    }

    public boolean finish(State state) {
        if (FINISHED.equals(state.getStatus())) {
            return false;
        }
        long now = clock.millis();
        state.setElapsedMs(effectiveElapsed(state, now));
        state.setStartedAt(null);
        state.setStatus(FINISHED);
        touch(state);
        return true;
    }

    /**
     * 根据 wall-clock 补进已经到期的级别，返回是否发生了状态迁移。
     */
    public boolean advanceIfDue(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty()) {
            return false;
        }
        if (!RUNNING.equals(state.getStatus()) && !OVERTIME.equals(state.getStatus())) {
            return false;
        }
        long now = clock.millis();
        boolean changed = false;
        int guard = 0;
        while (guard++ <= levels.size() + 2) {
            if (state.getLevelIndex() < 0 || state.getLevelIndex() >= levels.size()) {
                state.setLevelIndex(0);
                state.setElapsedMs(0L);
                changed = true;
            }
            long elapsed = effectiveElapsed(state, now);
            Level current = levels.get(state.getLevelIndex());
            long duration = current.durationMs();
            if (state.getLevelIndex() < levels.size() - 1) {
                if (elapsed < duration) {
                    break;
                }
                if (!state.isAutoAdvance()) {
                    state.setElapsedMs(duration);
                    state.setStartedAt(null);
                    state.setStatus(PAUSED);
                    changed = true;
                    break;
                }
                state.setLevelIndex(state.getLevelIndex() + 1);
                state.setElapsedMs(elapsed - duration);
                state.setStartedAt(now);
                state.setStatus(RUNNING);
                changed = true;
                continue;
            }
            if (elapsed >= duration) {
                if (!OVERTIME.equals(state.getStatus())) {
                    state.setElapsedMs(elapsed);
                    state.setStartedAt(now);
                    state.setStatus(OVERTIME);
                    changed = true;
                }
            }
            break;
        }
        if (changed) {
            touch(state);
        }
        return changed;
    }

    public long remainingMs(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty() || FINISHED.equals(state.getStatus())) {
            return 0L;
        }
        long elapsed = effectiveElapsed(state, clock.millis());
        long duration = levels.get(clampIndex(state, levels)).durationMs();
        return Math.max(0L, duration - elapsed);
    }

    public long overtimeMs(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty()) {
            return 0L;
        }
        if (!OVERTIME.equals(state.getStatus())) {
            return 0L;
        }
        long elapsed = effectiveElapsed(state, clock.millis());
        long duration = levels.get(clampIndex(state, levels)).durationMs();
        return Math.max(0L, elapsed - duration);
    }

    /**
     * 当前级别预计结束时间（epoch ms），仅运行/加时状态有意义。
     */
    public long levelEndsAt(State state, List<Level> levels) {
        if (!RUNNING.equals(state.getStatus()) && !OVERTIME.equals(state.getStatus())) {
            return -1L;
        }
        return clock.millis() + remainingMs(state, levels);
    }

    public Long currentLevelId(State state, List<Level> levels) {
        if (levels == null || levels.isEmpty()) {
            return null;
        }
        return levels.get(clampIndex(state, levels)).getId();
    }

    public long effectiveElapsed(State state, long now) {
        long base = state.getElapsedMs();
        if ((RUNNING.equals(state.getStatus()) || OVERTIME.equals(state.getStatus()))
                && state.getStartedAt() != null) {
            base += Math.max(0L, now - state.getStartedAt());
        }
        return base;
    }

    private boolean isAtLastLevelEnd(State state, List<Level> levels) {
        if (state.getLevelIndex() != levels.size() - 1) {
            return false;
        }
        return effectiveElapsed(state, clock.millis()) >= levels.get(state.getLevelIndex()).durationMs();
    }

    private int clampIndex(State state, List<Level> levels) {
        if (state.getLevelIndex() < 0) {
            return 0;
        }
        if (state.getLevelIndex() >= levels.size()) {
            return levels.size() - 1;
        }
        return state.getLevelIndex();
    }

    private void touch(State state) {
        state.setVersion(state.getVersion() + 1);
    }
}
