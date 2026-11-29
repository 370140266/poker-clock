package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.BlindLevelItem;
import com.pokerclock.model.dto.FinalizeRequest;
import com.pokerclock.model.dto.TournamentSaveRequest;
import com.pokerclock.model.entity.BlindLevel;
import com.pokerclock.model.entity.BlindStructure;
import com.pokerclock.model.entity.PayoutTemplate;
import com.pokerclock.model.entity.TimerState;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.entity.TournamentLevel;
import com.pokerclock.model.vo.LevelVO;
import com.pokerclock.model.vo.PayoutProjectionVO;
import com.pokerclock.model.vo.PayoutRowVO;
import com.pokerclock.model.vo.TournamentDetailVO;
import com.pokerclock.model.vo.TournamentSummaryVO;
import com.pokerclock.service.mapper.BlindLevelMapper;
import com.pokerclock.service.mapper.BlindStructureMapper;
import com.pokerclock.service.mapper.PayoutTemplateMapper;
import com.pokerclock.service.mapper.TimerStateMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentLevelMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class TournamentService {

    private final TournamentMapper tournamentMapper;
    private final TournamentLevelMapper levelMapper;
    private final BlindStructureMapper structureMapper;
    private final BlindLevelMapper blindLevelMapper;
    private final PayoutTemplateMapper payoutTemplateMapper;
    private final TournamentEntryMapper entryMapper;
    private final TimerStateMapper timerStateMapper;
    private final TimerService timerService;
    private final PayoutService payoutService;
    private final LedgerService ledgerService;
    private final EventLogService eventLogService;
    private final SettingsService settingsService;

    public TournamentService(TournamentMapper tournamentMapper, TournamentLevelMapper levelMapper,
                             BlindStructureMapper structureMapper, BlindLevelMapper blindLevelMapper,
                             PayoutTemplateMapper payoutTemplateMapper, TournamentEntryMapper entryMapper,
                             TimerStateMapper timerStateMapper, TimerService timerService,
                             PayoutService payoutService, LedgerService ledgerService,
                             EventLogService eventLogService, SettingsService settingsService) {
        this.tournamentMapper = tournamentMapper;
        this.levelMapper = levelMapper;
        this.structureMapper = structureMapper;
        this.blindLevelMapper = blindLevelMapper;
        this.payoutTemplateMapper = payoutTemplateMapper;
        this.entryMapper = entryMapper;
        this.timerStateMapper = timerStateMapper;
        this.timerService = timerService;
        this.payoutService = payoutService;
        this.ledgerService = ledgerService;
        this.eventLogService = eventLogService;
        this.settingsService = settingsService;
    }

    public List<TournamentSummaryVO> list(String keyword, String status) {
        QueryWrapper<Tournament> wrapper = new QueryWrapper<Tournament>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.like("name", keyword.trim());
        }
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq("status", status.trim());
        }
        wrapper.orderByDesc("created_at").orderByDesc("id");
        List<Tournament> tournaments = tournamentMapper.selectList(wrapper);
        List<TournamentSummaryVO> result = new ArrayList<TournamentSummaryVO>();
        for (Tournament tournament : tournaments) {
            result.add(toSummary(tournament));
        }
        return result;
    }

    private TournamentSummaryVO toSummary(Tournament tournament) {
        TournamentSummaryVO vo = new TournamentSummaryVO();
        vo.setId(tournament.getId());
        vo.setName(tournament.getName());
        vo.setStatus(tournament.getStatus());
        vo.setBuyInCents(tournament.getBuyInCents());
        vo.setFeeCents(tournament.getFeeCents());
        vo.setBountyCents(tournament.getBountyCents());
        vo.setCurrencySymbol(tournament.getCurrencySymbol());
        Long entries = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournament.getId()));
        Long active = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournament.getId()).eq("status", "ACTIVE"));
        vo.setEntriesTotal(entries == null ? 0 : entries.intValue());
        vo.setPlayersActive(active == null ? 0 : active.intValue());
        LedgerService.Pools pools = ledgerService.pools(tournament.getId());
        vo.setPrizePoolCents(pools.getPrizePoolCents());
        vo.setBountyPoolCents(pools.getBountyPoolCents());
        TimerState timerState = timerStateMapper.selectOne(new QueryWrapper<TimerState>()
                .eq("tournament_id", tournament.getId()));
        vo.setTimerStatus(timerState == null || timerState.getStatus() == null
                ? "IDLE" : timerState.getStatus());
        List<TournamentLevel> levels = levelsOf(tournament.getId());
        int index = indexOfLevel(timerState == null ? null : timerState.getCurrentLevelId(), levels);
        if (!levels.isEmpty()) {
            TournamentLevel level = levels.get(index);
            vo.setCurrentLevelOrder(blindOrdinal(levels, index));
            vo.setCurrentLevelLabel(levelDisplayName(levels, index));
        }
        vo.setStartTime(tournament.getStartTime());
        vo.setEndTime(tournament.getEndTime());
        vo.setCreatedAt(tournament.getCreatedAt());
        return vo;
    }

    public TournamentDetailVO detail(Long id) {
        Tournament tournament = require(id);
        TournamentDetailVO vo = new TournamentDetailVO();
        vo.setTournament(tournament);
        if (tournament.getStructureId() != null) {
            BlindStructure structure = structureMapper.selectById(tournament.getStructureId());
            vo.setStructureName(structure == null ? null : structure.getName());
        }
        if (tournament.getPayoutTemplateId() != null) {
            PayoutTemplate template = payoutTemplateMapper.selectById(tournament.getPayoutTemplateId());
            vo.setPayoutTemplateName(template == null ? null : template.getName());
        }
        List<TournamentLevel> levels = levelsOf(id);
        for (int i = 0; i < levels.size(); i++) {
            vo.getLevels().add(toLevelVO(levels, i));
        }
        vo.setClock(timerService.snapshot(id));
        return vo;
    }

    @Transactional
    public TournamentDetailVO create(TournamentSaveRequest request) {
        BlindStructure structure = structureMapper.selectById(request.getStructureId());
        if (structure == null) {
            throw BizException.badRequest("盲注模板不存在");
        }
        if (request.getPayoutTemplateId() != null
                && payoutTemplateMapper.selectById(request.getPayoutTemplateId()) == null) {
            throw BizException.badRequest("奖励模板不存在");
        }
        Tournament tournament = new Tournament();
        tournament.setName(request.getName().trim());
        tournament.setStatus("DRAFT");
        tournament.setStructureId(request.getStructureId());
        tournament.setPayoutTemplateId(request.getPayoutTemplateId());
        tournament.setBuyInCents(nvl(request.getBuyInCents()));
        tournament.setFeeCents(nvl(request.getFeeCents()));
        tournament.setBountyCents(nvl(request.getBountyCents()));
        tournament.setAddOnCents(nvl(request.getAddOnCents()));
        tournament.setAddOnChips(request.getAddOnChips() == null ? 0 : request.getAddOnChips());
        tournament.setStartingStack(request.getStartingStack() == null ? 10000 : request.getStartingStack());
        tournament.setCurrencySymbol(request.getCurrencySymbol() == null || request.getCurrencySymbol().trim().isEmpty()
                ? settingsService.get(SettingsService.CURRENCY_SYMBOL, "¥") : request.getCurrencySymbol().trim());
        tournament.setTableCount(request.getTableCount() == null ? 1 : request.getTableCount());
        tournament.setSeatsPerTable(request.getSeatsPerTable() == null ? 9 : request.getSeatsPerTable());
        tournament.setLateEntryUntilLevel(request.getLateEntryUntilLevel() == null ? 6 : request.getLateEntryUntilLevel());
        tournament.setMaxReentries(request.getMaxReentries() == null ? 0 : request.getMaxReentries());
        tournament.setRebuyUntilLevel(request.getRebuyUntilLevel() == null ? 8 : request.getRebuyUntilLevel());
        tournament.setAddonUntilLevel(request.getAddonUntilLevel() == null ? 6 : request.getAddonUntilLevel());
        tournament.setRegistrationClosed(Boolean.FALSE);
        tournament.setNote(request.getNote());
        tournamentMapper.insert(tournament);
        cloneLevels(tournament.getId(), request.getStructureId());
        timerService.ensureTimer(tournament.getId());
        eventLogService.log(tournament.getId(), "TOURNAMENT", "赛事创建：" + tournament.getName());
        return detail(tournament.getId());
    }

    @Transactional
    public TournamentDetailVO update(Long id, TournamentSaveRequest request) {
        Tournament tournament = require(id);
        if (!"DRAFT".equals(tournament.getStatus())) {
            throw BizException.badRequest("只有草稿状态的赛事可以修改");
        }
        BlindStructure structure = structureMapper.selectById(request.getStructureId());
        if (structure == null) {
            throw BizException.badRequest("盲注模板不存在");
        }
        if (request.getPayoutTemplateId() != null
                && payoutTemplateMapper.selectById(request.getPayoutTemplateId()) == null) {
            throw BizException.badRequest("奖励模板不存在");
        }
        boolean structureChanged = !request.getStructureId().equals(tournament.getStructureId());
        if (structureChanged) {
            Long entries = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                    .eq("tournament_id", id));
            if (entries != null && entries > 0) {
                throw BizException.badRequest("已有报名记录，不能更换盲注模板");
            }
        }
        tournament.setName(request.getName().trim());
        tournament.setStructureId(request.getStructureId());
        tournament.setPayoutTemplateId(request.getPayoutTemplateId());
        tournament.setBuyInCents(nvl(request.getBuyInCents()));
        tournament.setFeeCents(nvl(request.getFeeCents()));
        tournament.setBountyCents(nvl(request.getBountyCents()));
        tournament.setAddOnCents(nvl(request.getAddOnCents()));
        tournament.setAddOnChips(request.getAddOnChips() == null ? 0 : request.getAddOnChips());
        tournament.setStartingStack(request.getStartingStack() == null ? 10000 : request.getStartingStack());
        if (request.getCurrencySymbol() != null && !request.getCurrencySymbol().trim().isEmpty()) {
            tournament.setCurrencySymbol(request.getCurrencySymbol().trim());
        }
        tournament.setTableCount(request.getTableCount() == null ? tournament.getTableCount() : request.getTableCount());
        tournament.setSeatsPerTable(request.getSeatsPerTable() == null
                ? tournament.getSeatsPerTable() : request.getSeatsPerTable());
        tournament.setLateEntryUntilLevel(request.getLateEntryUntilLevel() == null
                ? tournament.getLateEntryUntilLevel() : request.getLateEntryUntilLevel());
        tournament.setMaxReentries(request.getMaxReentries() == null
                ? tournament.getMaxReentries() : request.getMaxReentries());
        tournament.setRebuyUntilLevel(request.getRebuyUntilLevel() == null
                ? tournament.getRebuyUntilLevel() : request.getRebuyUntilLevel());
        tournament.setAddonUntilLevel(request.getAddonUntilLevel() == null
                ? tournament.getAddonUntilLevel() : request.getAddonUntilLevel());
        tournament.setNote(request.getNote());
        tournamentMapper.updateById(tournament);
        if (structureChanged) {
            levelMapper.delete(new QueryWrapper<TournamentLevel>().eq("tournament_id", id));
            cloneLevels(id, request.getStructureId());
            timerService.rebindLevels(id);
        }
        eventLogService.log(id, "TOURNAMENT", "赛事信息已更新");
        timerService.publishSnapshot(id);
        return detail(id);
    }

    @Transactional
    public TournamentDetailVO updateLevels(Long id, List<BlindLevelItem> items) {
        Tournament tournament = require(id);
        if (!"DRAFT".equals(tournament.getStatus())) {
            throw BizException.badRequest("只有草稿状态的赛事可以修改盲注结构");
        }
        if (items == null || items.isEmpty()) {
            throw BizException.badRequest("至少需要一个盲注级别");
        }
        levelMapper.delete(new QueryWrapper<TournamentLevel>().eq("tournament_id", id));
        int order = 1;
        for (BlindLevelItem item : items) {
            if (item.getDurationSeconds() == null || item.getDurationSeconds() < 1) {
                throw BizException.badRequest("第 " + order + " 个级别时长至少 1 秒");
            }
            boolean isBreak = Boolean.TRUE.equals(item.getIsBreak());
            TournamentLevel level = new TournamentLevel();
            level.setTournamentId(id);
            level.setLevelOrder(order++);
            level.setIsBreak(isBreak);
            level.setSmallBlind(isBreak ? 0 : safe(item.getSmallBlind()));
            level.setBigBlind(isBreak ? 0 : safe(item.getBigBlind()));
            level.setAnte(isBreak ? 0 : safe(item.getAnte()));
            level.setDurationSeconds(item.getDurationSeconds());
            level.setLabel(item.getLabel());
            levelMapper.insert(level);
        }
        timerService.rebindLevels(id);
        eventLogService.log(id, "TOURNAMENT", "赛事盲注结构已更新");
        return detail(id);
    }

    @Transactional
    public void delete(Long id) {
        Tournament tournament = require(id);
        if (!"DRAFT".equals(tournament.getStatus())) {
            throw BizException.badRequest("只有草稿状态的赛事可以删除");
        }
        Long entries = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", id));
        if (entries != null && entries > 0) {
            throw BizException.badRequest("已有报名记录，不能删除赛事");
        }
        tournamentMapper.deleteById(id);
    }

    @Transactional
    public TournamentDetailVO closeRegistration(Long id) {
        Tournament tournament = require(id);
        if ("FINISHED".equals(tournament.getStatus()) || "CANCELLED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已结束");
        }
        tournament.setRegistrationClosed(Boolean.TRUE);
        tournamentMapper.updateById(tournament);
        eventLogService.log(id, "TOURNAMENT", "报名已截止");
        timerService.publishSnapshot(id);
        return detail(id);
    }

    @Transactional
    public TournamentDetailVO finalize(Long id, FinalizeRequest request) {
        Tournament tournament = require(id);
        if ("FINISHED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已经结束");
        }
        if ("CANCELLED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已取消");
        }
        List<TournamentEntry> allEntries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", id).orderByAsc("id"));
        List<TournamentEntry> active = new ArrayList<TournamentEntry>();
        List<TournamentEntry> eliminated = new ArrayList<TournamentEntry>();
        for (TournamentEntry entry : allEntries) {
            if ("ACTIVE".equals(entry.getStatus())) {
                active.add(entry);
            } else if ("ELIMINATED".equals(entry.getStatus())) {
                eliminated.add(entry);
            }
        }
        if (allEntries.isEmpty()) {
            throw BizException.badRequest("赛事没有报名记录，不能结算");
        }
        List<TournamentEntry> ranked = new ArrayList<TournamentEntry>();
        List<TournamentEntry> orderedActive = orderActive(active, request == null ? null : request.getFinishOrder());
        ranked.addAll(orderedActive);
        eliminated.sort(new Comparator<TournamentEntry>() {
            @Override
            public int compare(TournamentEntry a, TournamentEntry b) {
                long ta = a.getEliminatedAt() == null ? 0L : a.getEliminatedAt();
                long tb = b.getEliminatedAt() == null ? 0L : b.getEliminatedAt();
                if (ta != tb) {
                    return Long.compare(tb, ta);
                }
                return Long.compare(b.getId(), a.getId());
            }
        });
        ranked.addAll(eliminated);

        LedgerService.Pools pools = ledgerService.pools(id);
        long prizePool = pools.getPrizePoolCents();
        List<PayoutRowVO> payoutRows;
        if (request != null && request.getPayouts() != null && !request.getPayouts().isEmpty()) {
            payoutRows = customPayouts(request, ranked.size(), prizePool);
        } else {
            payoutRows = defaultPayouts(tournament, ranked.size(), prizePool);
        }
        Map<Integer, TournamentEntry> byRank = new HashMap<Integer, TournamentEntry>();
        for (int i = 0; i < ranked.size(); i++) {
            byRank.put(i + 1, ranked.get(i));
        }
        long awardedPrize = 0L;
        for (PayoutRowVO row : payoutRows) {
            TournamentEntry entry = byRank.get(row.getRank());
            if (entry == null) {
                throw BizException.badRequest("奖励名次 " + row.getRank() + " 超过实际名次数量");
            }
            if (row.getAmountCents() != null && row.getAmountCents() > 0) {
                ledgerService.recordAward(id, entry.getId(), entry.getPlayerId(), LedgerService.CAT_PRIZE,
                        row.getAmountCents(), true, "第 " + row.getRank() + " 名奖励", null);
                awardedPrize += row.getAmountCents();
            }
        }
        if (awardedPrize != prizePool) {
            throw BizException.badRequest("奖金合计与奖池不一致：奖金 " + awardedPrize + " 分，奖池 " + prizePool + " 分");
        }

        long now = System.currentTimeMillis();
        for (int i = 0; i < orderedActive.size(); i++) {
            TournamentEntry entry = orderedActive.get(i);
            long bounty = entry.getBountyCents() == null ? 0L : entry.getBountyCents();
            if (bounty > 0) {
                ledgerService.recordAward(id, entry.getId(), entry.getPlayerId(), LedgerService.CAT_BOUNTY_WIN,
                        bounty, true, "剩余赏金", null);
            }
        }
        for (int i = 0; i < ranked.size(); i++) {
            TournamentEntry entry = ranked.get(i);
            entry.setFinishRank(i + 1);
            if ("ACTIVE".equals(entry.getStatus())) {
                entry.setStatus("ELIMINATED");
                entry.setEliminatedAt(now);
            }
            entryMapper.updateById(entry);
        }

        tournament.setStatus("FINISHED");
        tournament.setEndTime(now);
        tournament.setRegistrationClosed(Boolean.TRUE);
        tournamentMapper.updateById(tournament);

        LedgerService.Pools finalPools = ledgerService.pools(id);
        if (finalPools.getGameChargesCents() != finalPools.getTotalAwardsCents()) {
            throw BizException.badRequest("结算未平衡：玩家投入 " + finalPools.getGameChargesCents()
                    + " 分，奖励 " + finalPools.getTotalAwardsCents() + " 分，请检查赏金记录");
        }
        eventLogService.log(id, "TOURNAMENT", "赛事结束，冠军：" + ranked.get(0).getNameSnapshot());
        timerService.finishTimer(id);
        return detail(id);
    }

    private List<TournamentEntry> orderActive(List<TournamentEntry> active, List<Long> finishOrder) {
        List<TournamentEntry> result = new ArrayList<TournamentEntry>(active);
        if (finishOrder == null || finishOrder.isEmpty()) {
            result.sort(new Comparator<TournamentEntry>() {
                @Override
                public int compare(TournamentEntry a, TournamentEntry b) {
                    int ca = a.getChips() == null ? 0 : a.getChips();
                    int cb = b.getChips() == null ? 0 : b.getChips();
                    if (ca != cb) {
                        return Integer.compare(cb, ca);
                    }
                    return Long.compare(a.getId(), b.getId());
                }
            });
            return result;
        }
        Map<Long, TournamentEntry> map = new HashMap<Long, TournamentEntry>();
        for (TournamentEntry entry : active) {
            map.put(entry.getId(), entry);
        }
        if (finishOrder.size() != active.size()) {
            throw BizException.badRequest("完成名次必须包含所有在场选手");
        }
        Set<Long> seen = new HashSet<Long>();
        List<TournamentEntry> ordered = new ArrayList<TournamentEntry>();
        for (Long entryId : finishOrder) {
            if (entryId == null || !seen.add(entryId) || !map.containsKey(entryId)) {
                throw BizException.badRequest("完成名次中包含无效或重复的选手");
            }
            ordered.add(map.get(entryId));
        }
        if (ordered.size() != active.size()) {
            throw BizException.badRequest("完成名次必须包含所有在场选手");
        }
        return ordered;
    }

    private List<PayoutRowVO> customPayouts(FinalizeRequest request, int rankedCount, long prizePool) {
        Set<Integer> ranks = new HashSet<Integer>();
        long sum = 0L;
        List<PayoutRowVO> rows = new ArrayList<PayoutRowVO>();
        for (FinalizeRequest.PayoutOverride override : request.getPayouts()) {
            if (override.getRank() == null || override.getRank() < 1 || override.getRank() > rankedCount) {
                throw BizException.badRequest("自定义奖金名次不合法");
            }
            if (!ranks.add(override.getRank())) {
                throw BizException.badRequest("自定义奖金名次重复");
            }
            if (override.getAmountCents() == null || override.getAmountCents() < 0) {
                throw BizException.badRequest("自定义奖金金额不合法");
            }
            sum += override.getAmountCents();
            PayoutRowVO row = new PayoutRowVO();
            row.setRank(override.getRank());
            row.setAmountCents(override.getAmountCents());
            rows.add(row);
        }
        if (sum != prizePool) {
            throw BizException.badRequest("自定义奖金合计必须等于奖池 " + prizePool + " 分，当前为 " + sum + " 分");
        }
        rows.sort(new Comparator<PayoutRowVO>() {
            @Override
            public int compare(PayoutRowVO a, PayoutRowVO b) {
                return a.getRank().compareTo(b.getRank());
            }
        });
        return rows;
    }

    private List<PayoutRowVO> defaultPayouts(Tournament tournament, int rankedCount, long prizePool) {
        if (prizePool <= 0) {
            return new ArrayList<PayoutRowVO>();
        }
        PayoutProjectionVO projection = payoutService.projection(tournament);
        if (projection.getRows().isEmpty()) {
            if (rankedCount == 1) {
                PayoutRowVO row = new PayoutRowVO();
                row.setRank(1);
                row.setAmountCents(prizePool);
                List<PayoutRowVO> rows = new ArrayList<PayoutRowVO>();
                rows.add(row);
                return rows;
            }
            throw BizException.badRequest("奖励模板没有覆盖当前参赛人数，请调整模板或自定义奖金");
        }
        long sum = 0L;
        for (PayoutRowVO row : projection.getRows()) {
            sum += row.getAmountCents() == null ? 0L : row.getAmountCents();
        }
        if (sum != prizePool) {
            throw BizException.badRequest("奖励模板分配金额与奖池不一致，请检查模板比例");
        }
        return new ArrayList<PayoutRowVO>(projection.getRows());
    }

    private void cloneLevels(Long tournamentId, Long structureId) {
        List<BlindLevel> levels = blindLevelMapper.selectList(new QueryWrapper<BlindLevel>()
                .eq("structure_id", structureId).orderByAsc("level_order").orderByAsc("id"));
        if (levels.isEmpty()) {
            throw BizException.badRequest("盲注模板没有级别，无法创建赛事");
        }
        int order = 1;
        for (BlindLevel blind : levels) {
            TournamentLevel level = new TournamentLevel();
            level.setTournamentId(tournamentId);
            level.setLevelOrder(order++);
            level.setIsBreak(blind.getIsBreak());
            level.setSmallBlind(blind.getSmallBlind());
            level.setBigBlind(blind.getBigBlind());
            level.setAnte(blind.getAnte());
            level.setDurationSeconds(blind.getDurationSeconds());
            level.setLabel(blind.getLabel());
            levelMapper.insert(level);
        }
    }

    private List<TournamentLevel> levelsOf(Long tournamentId) {
        return levelMapper.selectList(new QueryWrapper<TournamentLevel>()
                .eq("tournament_id", tournamentId)
                .orderByAsc("level_order").orderByAsc("id"));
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

    private String levelDisplayName(List<TournamentLevel> levels, int index) {
        TournamentLevel level = levels.get(index);
        if (Boolean.TRUE.equals(level.getIsBreak())) {
            return level.getLabel() == null || level.getLabel().trim().isEmpty() ? "休息" : level.getLabel();
        }
        if (level.getLabel() != null && !level.getLabel().trim().isEmpty()) {
            return level.getLabel();
        }
        return "第 " + blindOrdinal(levels, index) + " 级";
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

    private Tournament require(Long id) {
        Tournament tournament = tournamentMapper.selectById(id);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        return tournament;
    }

    private long nvl(Long value) {
        return value == null ? 0L : value;
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }
}
