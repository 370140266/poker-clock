package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.TimerActionRequest;
import com.pokerclock.model.entity.Knockout;
import com.pokerclock.model.entity.TimerState;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.entity.TournamentLevel;
import com.pokerclock.model.vo.ClockSnapshot;
import com.pokerclock.model.vo.EventItemVO;
import com.pokerclock.model.vo.LevelVO;
import com.pokerclock.model.vo.PayoutProjectionVO;
import com.pokerclock.model.vo.PayoutRowVO;
import com.pokerclock.service.mapper.KnockoutMapper;
import com.pokerclock.service.mapper.TimerStateMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentLevelMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import com.pokerclock.service.timer.TimerEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TimerService {

    private static final Logger log = LoggerFactory.getLogger(TimerService.class);

    private final TournamentMapper tournamentMapper;
    private final TournamentLevelMapper levelMapper;
    private final TimerStateMapper timerStateMapper;
    private final TournamentEntryMapper entryMapper;
    private final KnockoutMapper knockoutMapper;
    private final LedgerService ledgerService;
    private final PayoutService payoutService;
    private final EventLogService eventLogService;
    private final ApplicationEventPublisher eventPublisher;

    private final TimerEngine engine = new TimerEngine();
    private final Map<Long, Object> locks = new ConcurrentHashMap<Long, Object>();
    private final Map<Long, Long> lastBroadcast = new ConcurrentHashMap<Long, Long>();

    public TimerService(TournamentMapper tournamentMapper, TournamentLevelMapper levelMapper,
                        TimerStateMapper timerStateMapper, TournamentEntryMapper entryMapper,
                        KnockoutMapper knockoutMapper, LedgerService ledgerService,
                        PayoutService payoutService, EventLogService eventLogService,
                        ApplicationEventPublisher eventPublisher) {
        this.tournamentMapper = tournamentMapper;
        this.levelMapper = levelMapper;
        this.timerStateMapper = timerStateMapper;
        this.entryMapper = entryMapper;
        this.knockoutMapper = knockoutMapper;
        this.ledgerService = ledgerService;
        this.payoutService = payoutService;
        this.eventLogService = eventLogService;
        this.eventPublisher = eventPublisher;
    }

    private Object lockFor(Long tournamentId) {
        Object lock = locks.get(tournamentId);
        if (lock == null) {
            locks.putIfAbsent(tournamentId, new Object());
            lock = locks.get(tournamentId);
        }
        return lock;
    }

    public void ensureTimer(Long tournamentId) {
        synchronized (lockFor(tournamentId)) {
            getOrCreate(tournamentId);
        }
    }

    public ClockSnapshot snapshot(Long tournamentId) {
        synchronized (lockFor(tournamentId)) {
            return buildSnapshot(tournamentId);
        }
    }

    public void publishSnapshot(Long tournamentId) {
        synchronized (lockFor(tournamentId)) {
            try {
                ClockSnapshot snapshot = buildSnapshot(tournamentId);
                eventPublisher.publishEvent(snapshot);
                lastBroadcast.put(tournamentId, System.currentTimeMillis());
            } catch (RuntimeException e) {
                log.warn("广播计时快照失败: {}", e.getMessage());
            }
        }
    }

    public ClockSnapshot start(Long tournamentId, TimerActionRequest request) {
        return startOrResume(tournamentId, request);
    }

    public ClockSnapshot resume(Long tournamentId, TimerActionRequest request) {
        return startOrResume(tournamentId, request);
    }

    private ClockSnapshot startOrResume(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            List<TournamentLevel> levels = levelsOf(tournamentId);
            if (levels.isEmpty()) {
                throw BizException.badRequest("赛事没有盲注级别");
            }
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            boolean fromIdle = TimerEngine.IDLE.equals(state.getStatus());
            if (fromIdle) {
                Long active = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                        .eq("tournament_id", tournamentId).eq("status", "ACTIVE"));
                if (active == null || active < 2) {
                    throw BizException.badRequest("至少需要 2 名在场比赛选手才能开始计时");
                }
            }
            boolean changed = engine.start(state, toEngineLevels(levels));
            if (!changed) {
                return buildSnapshot(tournamentId);
            }
            if (fromIdle) {
                tournament.setStatus("RUNNING");
                if (tournament.getStartTime() == null) {
                    tournament.setStartTime(System.currentTimeMillis());
                }
                tournamentMapper.updateById(tournament);
                eventLogService.log(tournamentId, "TIMER", "比赛开始，计时启动");
            } else {
                eventLogService.log(tournamentId, "TIMER", "计时继续");
            }
            persist(timerState, state, levels);
            return publishAndBuild(tournamentId);
        }
    }

    public ClockSnapshot pause(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            boolean changed = engine.pause(state, toEngineLevels(levels));
            if (!changed) {
                return buildSnapshot(tournamentId);
            }
            persist(timerState, state, levels);
            eventLogService.log(tournamentId, "TIMER", "计时暂停");
            return publishAndBuild(tournamentId);
        }
    }

    public ClockSnapshot next(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            engine.next(state, toEngineLevels(levels));
            persist(timerState, state, levels);
            eventLogService.log(tournamentId, "LEVEL", "手动切换到 " + levelDisplayName(levels, state.getLevelIndex()));
            return publishAndBuild(tournamentId);
        }
    }

    public ClockSnapshot previous(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            engine.previous(state, toEngineLevels(levels));
            persist(timerState, state, levels);
            eventLogService.log(tournamentId, "LEVEL", "返回上一级别");
            return publishAndBuild(tournamentId);
        }
    }

    public ClockSnapshot reset(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            Long knockouts = knockoutMapper.selectCount(
                    new QueryWrapper<Knockout>().eq("tournament_id", tournamentId));
            if (knockouts != null && knockouts > 0) {
                throw BizException.badRequest("已有淘汰记录，不能重置计时");
            }
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            engine.reset(state, toEngineLevels(levels));
            persist(timerState, state, levels);
            eventLogService.log(tournamentId, "TIMER", "计时已重置");
            return publishAndBuild(tournamentId);
        }
    }

    public ClockSnapshot addTime(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            int seconds = request == null || request.getSeconds() == null ? 60 : request.getSeconds();
            if (seconds == 0) {
                return buildSnapshot(tournamentId);
            }
            if (Math.abs(seconds) > 86400) {
                throw BizException.badRequest("调整时间不能超过 24 小时");
            }
            boolean changed = engine.addTime(state, toEngineLevels(levels), seconds * 1000L);
            if (!changed) {
                throw BizException.badRequest("计时尚未开始");
            }
            engine.advanceIfDue(state, toEngineLevels(levels));
            persist(timerState, state, levels);
            eventLogService.log(tournamentId, "TIMER", (seconds > 0 ? "加时 " : "减时 ")
                    + Math.abs(seconds) + " 秒");
            return publishAndBuild(tournamentId);
        }
    }

    public ClockSnapshot setAutoAdvance(Long tournamentId, TimerActionRequest request) {
        synchronized (lockFor(tournamentId)) {
            Tournament tournament = requireTournament(tournamentId);
            requireNotFinished(tournament);
            if (request == null || request.getEnabled() == null) {
                throw BizException.badRequest("缺少自动前进开关值");
            }
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            checkVersion(timerState, request);
            TimerEngine.State state = toEngine(timerState, levels);
            if (state.isAutoAdvance() != request.getEnabled()) {
                engine.toggleAutoAdvance(state);
                persist(timerState, state, levels);
                eventLogService.log(tournamentId, "TIMER",
                        request.getEnabled() ? "已开启自动进入下一关" : "已关闭自动进入下一关");
            }
            return publishAndBuild(tournamentId);
        }
    }

    /**
     * 赛事结算时结束计时，不改变赛事状态（由 TournamentService 负责）。
     */
    public void finishTimer(Long tournamentId) {
        synchronized (lockFor(tournamentId)) {
            List<TournamentLevel> levels = levelsOf(tournamentId);
            TimerState timerState = getOrCreate(tournamentId);
            TimerEngine.State state = toEngine(timerState, levels);
            if (TimerEngine.FINISHED.equals(state.getStatus())) {
                return;
            }
            engine.finish(state);
            persist(timerState, state, levels);
            eventLogService.log(tournamentId, "TIMER", "计时结束");
            ClockSnapshot snapshot = buildSnapshot(tournamentId);
            eventPublisher.publishEvent(snapshot);
            lastBroadcast.put(tournamentId, System.currentTimeMillis());
        }
    }

    /**
     * 级别被修改后重新绑定当前级别（仅用于未开始的计时）。
     */
    public void rebindLevels(Long tournamentId) {
        synchronized (lockFor(tournamentId)) {
            TimerState timerState = getOrCreate(tournamentId);
            List<TournamentLevel> levels = levelsOf(tournamentId);
            Long firstId = levels.isEmpty() ? null : levels.get(0).getId();
            timerState.setCurrentLevelId(firstId);
            timerState.setElapsedMs(0L);
            timerState.setStartedAt(null);
            timerState.setStatus(TimerEngine.IDLE);
            timerState.setVersion((timerState.getVersion() == null ? 0 : timerState.getVersion()) + 1);
            timerStateMapper.updateById(timerState);
        }
    }

    public String timerStatus(Long tournamentId) {
        TimerState timerState = timerStateMapper.selectOne(
                new QueryWrapper<TimerState>().eq("tournament_id", tournamentId));
        return timerState == null || timerState.getStatus() == null ? TimerEngine.IDLE : timerState.getStatus();
    }

    /**
     * 当前进行到第几个盲注级别（休息不计），未开始返回 0。
     */
    public int currentBlindOrdinal(Long tournamentId) {
        TimerState timerState = timerStateMapper.selectOne(
                new QueryWrapper<TimerState>().eq("tournament_id", tournamentId));
        if (timerState == null || TimerEngine.IDLE.equals(timerState.getStatus())
                || TimerEngine.FINISHED.equals(timerState.getStatus())) {
            return 0;
        }
        List<TournamentLevel> levels = levelsOf(tournamentId);
        int index = 0;
        for (int i = 0; i < levels.size(); i++) {
            if (Objects.equals(levels.get(i).getId(), timerState.getCurrentLevelId())) {
                index = i;
                break;
            }
        }
        return blindOrdinal(levels, index);
    }

    @Scheduled(fixedDelay = 1000)
    public void tick() {
        List<TimerState> states = timerStateMapper.selectList(null);
        long now = System.currentTimeMillis();
        for (TimerState timerState : states) {
            Long tournamentId = timerState.getTournamentId();
            if (tournamentId == null) {
                continue;
            }
            synchronized (lockFor(tournamentId)) {
                try {
                    TimerState current = timerStateMapper.selectById(timerState.getId());
                    if (current == null) {
                        continue;
                    }
                    String status = current.getStatus();
                    if (TimerEngine.RUNNING.equals(status) || TimerEngine.OVERTIME.equals(status)) {
                        Tournament tournament = tournamentMapper.selectById(tournamentId);
                        if (tournament == null || "FINISHED".equals(tournament.getStatus())
                                || "CANCELLED".equals(tournament.getStatus())) {
                            continue;
                        }
                        List<TournamentLevel> levels = levelsOf(tournamentId);
                        if (levels.isEmpty()) {
                            continue;
                        }
                        TimerEngine.State state = toEngine(current, levels);
                        Long oldLevelId = engine.currentLevelId(state, toEngineLevels(levels));
                        boolean changed = engine.advanceIfDue(state, toEngineLevels(levels));
                        if (changed) {
                            persist(current, state, levels);
                            Long newLevelId = engine.currentLevelId(state, toEngineLevels(levels));
                            if (!Objects.equals(oldLevelId, newLevelId)) {
                                eventLogService.log(tournamentId, "LEVEL",
                                        "自动进入 " + levelDisplayName(levels, state.getLevelIndex()));
                            } else if (TimerEngine.PAUSED.equals(state.getStatus())) {
                                eventLogService.log(tournamentId, "LEVEL", "级别结束，计时暂停（自动前进已关闭）");
                            } else if (TimerEngine.OVERTIME.equals(state.getStatus())) {
                                eventLogService.log(tournamentId, "LEVEL", "最后一个级别结束，进入加时");
                            }
                        }
                        ClockSnapshot snapshot = buildSnapshot(tournamentId);
                        eventPublisher.publishEvent(snapshot);
                        lastBroadcast.put(tournamentId, now);
                    } else if (TimerEngine.PAUSED.equals(status)) {
                        Long last = lastBroadcast.get(tournamentId);
                        if (last == null || now - last >= 10000L) {
                            ClockSnapshot snapshot = buildSnapshot(tournamentId);
                            eventPublisher.publishEvent(snapshot);
                            lastBroadcast.put(tournamentId, now);
                        }
                    }
                } catch (RuntimeException e) {
                    log.warn("计时器状态推进失败 tournamentId={}: {}", tournamentId, e.getMessage());
                }
            }
        }
    }

    private ClockSnapshot publishAndBuild(Long tournamentId) {
        ClockSnapshot snapshot = buildSnapshot(tournamentId);
        eventPublisher.publishEvent(snapshot);
        lastBroadcast.put(tournamentId, System.currentTimeMillis());
        return snapshot;
    }

    private ClockSnapshot buildSnapshot(Long tournamentId) {
        Tournament tournament = requireTournament(tournamentId);
        List<TournamentLevel> levels = levelsOf(tournamentId);
        TimerState timerState = getOrCreate(tournamentId);
        TimerEngine.State state = toEngine(timerState, levels);
        if (TimerEngine.RUNNING.equals(state.getStatus()) || TimerEngine.OVERTIME.equals(state.getStatus())) {
            if (engine.advanceIfDue(state, toEngineLevels(levels))) {
                persist(timerState, state, levels);
            }
        }
        long now = System.currentTimeMillis();
        ClockSnapshot snapshot = new ClockSnapshot();
        snapshot.setTournamentId(tournamentId);
        snapshot.setTournamentName(tournament.getName());
        snapshot.setTournamentStatus(tournament.getStatus());
        snapshot.setCurrencySymbol(tournament.getCurrencySymbol());
        snapshot.setTimerStatus(state.getStatus());
        snapshot.setVersion(state.getVersion());
        snapshot.setServerNow(now);
        snapshot.setAutoAdvance(state.isAutoAdvance());
        snapshot.setRegistrationClosed(Boolean.TRUE.equals(tournament.getRegistrationClosed()));
        snapshot.setBuyInCents(tournament.getBuyInCents());
        snapshot.setBountyCents(tournament.getBountyCents());
        snapshot.setElapsedMs(engine.effectiveElapsed(state, now));

        int index = clampIndex(state.getLevelIndex(), levels.size());
        List<TimerEngine.Level> engineLevels = toEngineLevels(levels);
        if (!levels.isEmpty()) {
            TournamentLevel current = levels.get(index);
            snapshot.setLevelId(current.getId());
            snapshot.setLevelOrder(blindOrdinal(levels, index));
            snapshot.setLevelCount(blindLevelCount(levels));
            snapshot.setIsBreak(Boolean.TRUE.equals(current.getIsBreak()));
            snapshot.setLevelLabel(levelDisplayName(levels, index));
            snapshot.setSmallBlind(current.getSmallBlind());
            snapshot.setBigBlind(current.getBigBlind());
            snapshot.setAnte(current.getAnte());
            snapshot.setDurationSeconds(current.getDurationSeconds());
            snapshot.setRemainingMs(engine.remainingMs(state, engineLevels));
            snapshot.setOvertimeMs(engine.overtimeMs(state, engineLevels));
            long endsAt = engine.levelEndsAt(state, engineLevels);
            snapshot.setLevelEndsAt(endsAt > 0 && !TimerEngine.OVERTIME.equals(state.getStatus()) ? endsAt : null);
            if (index + 1 < levels.size()) {
                snapshot.setNextLevel(toLevelVO(levels, index + 1));
            }
        } else {
            snapshot.setLevelCount(0);
            snapshot.setRemainingMs(0L);
            snapshot.setOvertimeMs(0L);
        }

        List<TournamentEntry> activeEntries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId).eq("status", "ACTIVE"));
        long totalChips = 0L;
        for (TournamentEntry entry : activeEntries) {
            if (entry.getChips() != null) {
                totalChips += entry.getChips();
            }
        }
        snapshot.setPlayersActive(activeEntries.size());
        snapshot.setTotalChips(totalChips);
        snapshot.setAvgStack(activeEntries.isEmpty() ? 0L : totalChips / activeEntries.size());
        snapshot.setEntriesTotal(payoutService.totalEntryCount(tournamentId));

        LedgerService.Pools pools = ledgerService.pools(tournamentId);
        snapshot.setPrizePoolCents(pools.getPrizePoolCents());
        snapshot.setBountyPoolCents(pools.getBountyPoolCents());
        try {
            PayoutProjectionVO projection = payoutService.projection(tournament);
            snapshot.setPayouts(projection.getRows());
            snapshot.setPaidPlaces(projection.getPaidPlaces());
        } catch (RuntimeException e) {
            log.warn("计算奖励投影失败 tournamentId={}: {}", tournamentId, e.getMessage());
            snapshot.setPayouts(new ArrayList<PayoutRowVO>());
            snapshot.setPaidPlaces(0);
        }

        List<EventItemVO> events = eventLogService.recent(tournamentId, 8);
        snapshot.setRecentEvents(events);
        return snapshot;
    }

    private TimerState getOrCreate(Long tournamentId) {
        TimerState timerState = timerStateMapper.selectOne(
                new QueryWrapper<TimerState>().eq("tournament_id", tournamentId));
        if (timerState != null) {
            return timerState;
        }
        List<TournamentLevel> levels = levelsOf(tournamentId);
        timerState = new TimerState();
        timerState.setTournamentId(tournamentId);
        timerState.setStatus(TimerEngine.IDLE);
        timerState.setCurrentLevelId(levels.isEmpty() ? null : levels.get(0).getId());
        timerState.setElapsedMs(0L);
        timerState.setStartedAt(null);
        timerState.setAutoAdvance(Boolean.TRUE);
        timerState.setVersion(0);
        timerStateMapper.insert(timerState);
        return timerState;
    }

    private TimerEngine.State toEngine(TimerState timerState, List<TournamentLevel> levels) {
        TimerEngine.State state = new TimerEngine.State();
        String status = timerState.getStatus() == null ? TimerEngine.IDLE : timerState.getStatus();
        if ((TimerEngine.RUNNING.equals(status) || TimerEngine.OVERTIME.equals(status))
                && timerState.getStartedAt() == null) {
            status = TimerEngine.PAUSED;
        }
        if (levels.isEmpty() && !TimerEngine.FINISHED.equals(status)) {
            status = TimerEngine.IDLE;
        }
        state.setStatus(status);
        state.setLevelIndex(indexOfLevel(timerState.getCurrentLevelId(), levels));
        state.setElapsedMs(timerState.getElapsedMs() == null ? 0L : timerState.getElapsedMs());
        state.setStartedAt(timerState.getStartedAt());
        state.setAutoAdvance(!Boolean.FALSE.equals(timerState.getAutoAdvance()));
        state.setVersion(timerState.getVersion() == null ? 0 : timerState.getVersion());
        return state;
    }

    private void persist(TimerState timerState, TimerEngine.State state, List<TournamentLevel> levels) {
        timerState.setStatus(state.getStatus());
        timerState.setCurrentLevelId(engine.currentLevelId(state, toEngineLevels(levels)));
        timerState.setElapsedMs(state.getElapsedMs());
        timerState.setStartedAt(state.getStartedAt());
        timerState.setAutoAdvance(state.isAutoAdvance());
        timerState.setVersion(state.getVersion());
        timerStateMapper.updateById(timerState);
    }

    private void checkVersion(TimerState timerState, TimerActionRequest request) {
        if (request == null || request.getExpectedVersion() == null) {
            return;
        }
        int current = timerState.getVersion() == null ? 0 : timerState.getVersion();
        if (current != request.getExpectedVersion()) {
            throw BizException.conflict("计时状态已被其他操作更新，请刷新后重试");
        }
    }

    private List<TournamentLevel> levelsOf(Long tournamentId) {
        return levelMapper.selectList(new QueryWrapper<TournamentLevel>()
                .eq("tournament_id", tournamentId)
                .orderByAsc("level_order").orderByAsc("id"));
    }

    private List<TimerEngine.Level> toEngineLevels(List<TournamentLevel> levels) {
        List<TimerEngine.Level> result = new ArrayList<TimerEngine.Level>();
        for (TournamentLevel level : levels) {
            result.add(new TimerEngine.Level(level.getId(),
                    level.getDurationSeconds() == null ? 0 : level.getDurationSeconds(),
                    Boolean.TRUE.equals(level.getIsBreak())));
        }
        return result;
    }

    private Tournament requireTournament(Long tournamentId) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        return tournament;
    }

    private void requireNotFinished(Tournament tournament) {
        if ("FINISHED".equals(tournament.getStatus()) || "CANCELLED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已结束，不能操作计时");
        }
    }

    private int indexOfLevel(Long levelId, List<TournamentLevel> levels) {
        if (levelId == null) {
            return 0;
        }
        for (int i = 0; i < levels.size(); i++) {
            if (levelId.equals(levels.get(i).getId())) {
                return i;
            }
        }
        return 0;
    }

    private int clampIndex(int index, int size) {
        if (size <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(size - 1, index));
    }

    private int blindOrdinal(List<TournamentLevel> levels, int index) {
        int count = 0;
        for (int i = 0; i <= index && i < levels.size(); i++) {
            if (!Boolean.TRUE.equals(levels.get(i).getIsBreak())) {
                count++;
            }
        }
        return count;
    }

    private int blindLevelCount(List<TournamentLevel> levels) {
        int count = 0;
        for (TournamentLevel level : levels) {
            if (!Boolean.TRUE.equals(level.getIsBreak())) {
                count++;
            }
        }
        return count;
    }

    private String levelDisplayName(List<TournamentLevel> levels, int index) {
        if (levels.isEmpty()) {
            return "-";
        }
        int safeIndex = clampIndex(index, levels.size());
        TournamentLevel level = levels.get(safeIndex);
        if (Boolean.TRUE.equals(level.getIsBreak())) {
            return level.getLabel() == null || level.getLabel().trim().isEmpty() ? "休息" : level.getLabel();
        }
        if (level.getLabel() != null && !level.getLabel().trim().isEmpty()) {
            return level.getLabel();
        }
        return "第 " + blindOrdinal(levels, safeIndex) + " 级";
    }

    private LevelVO toLevelVO(List<TournamentLevel> levels, int index) {
        TournamentLevel level = levels.get(index);
        LevelVO vo = new LevelVO();
        vo.setId(level.getId());
        vo.setLevelOrder(level.getLevelOrder());
        vo.setIsBreak(level.getIsBreak());
        vo.setSmallBlind(level.getSmallBlind());
        vo.setBigBlind(level.getBigBlind());
        vo.setAnte(level.getAnte());
        vo.setDurationSeconds(level.getDurationSeconds());
        vo.setLabel(levelDisplayName(levels, index));
        return vo;
    }
}
