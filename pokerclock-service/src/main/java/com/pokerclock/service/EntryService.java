package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.ChargeActionRequest;
import com.pokerclock.model.dto.EliminateRequest;
import com.pokerclock.model.dto.EntryCreateRequest;
import com.pokerclock.model.entity.Knockout;
import com.pokerclock.model.entity.Player;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.EntryVO;
import com.pokerclock.model.vo.KnockoutVO;
import com.pokerclock.service.mapper.KnockoutMapper;
import com.pokerclock.service.mapper.PlayerMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import com.pokerclock.service.timer.TimerEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class EntryService {

    private final TournamentMapper tournamentMapper;
    private final TournamentEntryMapper entryMapper;
    private final PlayerMapper playerMapper;
    private final KnockoutMapper knockoutMapper;
    private final LedgerService ledgerService;
    private final EventLogService eventLogService;
    private final TimerService timerService;

    public EntryService(TournamentMapper tournamentMapper, TournamentEntryMapper entryMapper,
                        PlayerMapper playerMapper, KnockoutMapper knockoutMapper,
                        LedgerService ledgerService, EventLogService eventLogService,
                        TimerService timerService) {
        this.tournamentMapper = tournamentMapper;
        this.entryMapper = entryMapper;
        this.playerMapper = playerMapper;
        this.knockoutMapper = knockoutMapper;
        this.ledgerService = ledgerService;
        this.eventLogService = eventLogService;
        this.timerService = timerService;
    }

    public List<EntryVO> list(Long tournamentId) {
        requireTournament(tournamentId);
        List<TournamentEntry> entries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId).orderByAsc("id"));
        Map<Long, LedgerService.EntryTotals> totals = ledgerService.entryTotals(tournamentId);
        List<EntryVO> result = new ArrayList<EntryVO>();
        for (TournamentEntry entry : entries) {
            result.add(toVO(entry, totals.get(entry.getId())));
        }
        return result;
    }

    @Transactional
    public EntryVO register(Long tournamentId, EntryCreateRequest request) {
        Tournament tournament = requireTournament(tournamentId);
        requireRegistrationOpen(tournament);
        if (request == null) {
            throw BizException.badRequest("报名信息不能为空");
        }
        Player player = resolvePlayer(request);
        List<TournamentEntry> existing = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId)
                .eq("player_id", player.getId())
                .orderByAsc("id"));
        for (TournamentEntry entry : existing) {
            if ("ACTIVE".equals(entry.getStatus())) {
                throw BizException.badRequest("该玩家仍在比赛中，不能重复报名");
            }
        }
        boolean reentry = !existing.isEmpty();
        if (reentry) {
            int maxReentries = tournament.getMaxReentries() == null ? 0 : tournament.getMaxReentries();
            int used = existing.size() - 1;
            if (used >= maxReentries) {
                throw BizException.badRequest("该玩家已达到最大再报名次数（" + maxReentries + " 次）");
            }
            TournamentEntry latest = existing.get(existing.size() - 1);
            if ("ELIMINATED".equals(latest.getStatus())) {
                latest.setStatus("REENTERED");
                entryMapper.updateById(latest);
            }
        }

        long now = System.currentTimeMillis();
        int entryNo = nextEntryNo(tournamentId);
        TournamentEntry entry = new TournamentEntry();
        entry.setTournamentId(tournamentId);
        entry.setPlayerId(player.getId());
        entry.setNameSnapshot(player.getName());
        entry.setStatus("ACTIVE");
        entry.setChips(tournament.getStartingStack() == null ? 0 : tournament.getStartingStack());
        entry.setBountyCents(tournament.getBountyCents() == null ? 0L : tournament.getBountyCents());
        entry.setRebuyCount(0);
        entry.setAddonCount(0);
        entry.setEntryNo(entryNo);
        entry.setEliminatedAt(null);
        entry.setCreatedAt(now);
        entry.setUpdatedAt(now);
        entryMapper.insert(entry);

        boolean paid = request.getPaid() == null || request.getPaid();
        String category = reentry ? LedgerService.CAT_REENTRY : LedgerService.CAT_BUY_IN;
        long buyIn = tournament.getBuyInCents() == null ? 0L : tournament.getBuyInCents();
        long bounty = tournament.getBountyCents() == null ? 0L : tournament.getBountyCents();
        long fee = tournament.getFeeCents() == null ? 0L : tournament.getFeeCents();
        ledgerService.recordCharge(tournamentId, entry.getId(), player.getId(), category, buyIn, paid,
                reentry ? "重新报名" : "报名", null);
        ledgerService.recordCharge(tournamentId, entry.getId(), player.getId(), LedgerService.CAT_BOUNTY,
                bounty, paid, "赏金", null);
        ledgerService.recordCharge(tournamentId, entry.getId(), player.getId(), LedgerService.CAT_FEE,
                fee, paid, "服务费", null);
        eventLogService.log(tournamentId, "ENTRY", player.getName()
                + (reentry ? " 重新报名（第 " + entryNo + " 条）" : " 报名"));
        timerService.publishSnapshot(tournamentId);
        return toVO(entry, ledgerService.entryTotals(tournamentId).get(entry.getId()));
    }

    @Transactional
    public EntryVO rebuy(Long tournamentId, Long entryId, ChargeActionRequest request) {
        Tournament tournament = requireTournament(tournamentId);
        TournamentEntry entry = requireActiveEntry(tournamentId, entryId);
        requirePlaying(tournamentId, "重买");
        int ordinal = requireStartedOrdinal(tournamentId);
        int limit = tournament.getRebuyUntilLevel() == null ? 0 : tournament.getRebuyUntilLevel();
        if (ordinal > limit) {
            throw BizException.badRequest("已超过重买截止级别（第 " + limit + " 级）");
        }
        long amount = request != null && request.getAmountCents() != null
                ? request.getAmountCents() : (tournament.getBuyInCents() == null ? 0L : tournament.getBuyInCents());
        if (amount < 0) {
            throw BizException.badRequest("重买金额不能为负数");
        }
        int addChips = tournament.getStartingStack() == null ? 0 : tournament.getStartingStack();
        entry.setChips((entry.getChips() == null ? 0 : entry.getChips()) + addChips);
        entry.setRebuyCount((entry.getRebuyCount() == null ? 0 : entry.getRebuyCount()) + 1);
        entryMapper.updateById(entry);
        if (amount > 0) {
            boolean paid = request == null || request.getPaid() == null || request.getPaid();
            ledgerService.recordCharge(tournamentId, entry.getId(), entry.getPlayerId(),
                    LedgerService.CAT_REBUY, amount, paid,
                    request == null || request.getNote() == null ? "重买" : request.getNote(), null);
        }
        eventLogService.log(tournamentId, "REBUY", entry.getNameSnapshot() + " 重买 " + addChips + " 筹码");
        timerService.publishSnapshot(tournamentId);
        return toVO(entry, ledgerService.entryTotals(tournamentId).get(entry.getId()));
    }

    @Transactional
    public EntryVO addon(Long tournamentId, Long entryId, ChargeActionRequest request) {
        Tournament tournament = requireTournament(tournamentId);
        TournamentEntry entry = requireActiveEntry(tournamentId, entryId);
        requirePlaying(tournamentId, "Add-on");
        if (entry.getAddonCount() != null && entry.getAddonCount() > 0) {
            throw BizException.badRequest("每条报名只能购买一次 Add-on");
        }
        int ordinal = requireStartedOrdinal(tournamentId);
        int limit = tournament.getAddonUntilLevel() == null ? 0 : tournament.getAddonUntilLevel();
        if (ordinal > limit) {
            throw BizException.badRequest("已超过 Add-on 截止级别（第 " + limit + " 级）");
        }
        long amount = request != null && request.getAmountCents() != null
                ? request.getAmountCents() : (tournament.getAddOnCents() == null ? 0L : tournament.getAddOnCents());
        if (amount < 0) {
            throw BizException.badRequest("Add-on 金额不能为负数");
        }
        int addChips = tournament.getAddOnChips() == null ? 0 : tournament.getAddOnChips();
        entry.setChips((entry.getChips() == null ? 0 : entry.getChips()) + addChips);
        entry.setAddonCount((entry.getAddonCount() == null ? 0 : entry.getAddonCount()) + 1);
        entryMapper.updateById(entry);
        if (amount > 0) {
            boolean paid = request == null || request.getPaid() == null || request.getPaid();
            ledgerService.recordCharge(tournamentId, entry.getId(), entry.getPlayerId(),
                    LedgerService.CAT_ADD_ON, amount, paid,
                    request == null || request.getNote() == null ? "Add-on" : request.getNote(), null);
        }
        eventLogService.log(tournamentId, "ADDON", entry.getNameSnapshot() + " 购买 Add-on " + addChips + " 筹码");
        timerService.publishSnapshot(tournamentId);
        return toVO(entry, ledgerService.entryTotals(tournamentId).get(entry.getId()));
    }

    @Transactional
    public EntryVO eliminate(Long tournamentId, Long entryId, EliminateRequest request) {
        Tournament tournament = requireTournament(tournamentId);
        if (!"RUNNING".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事未在进行中，不能淘汰选手");
        }
        TournamentEntry target = entryMapper.selectById(entryId);
        if (target == null || !tournamentId.equals(target.getTournamentId())) {
            throw BizException.notFound("报名记录不存在");
        }
        if (!"ACTIVE".equals(target.getStatus())) {
            throw BizException.badRequest("该选手已不在比赛中");
        }
        Long activeCount = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId).eq("status", "ACTIVE"));
        if (activeCount == null || activeCount <= 1) {
            throw BizException.badRequest("只剩一名在场比赛选手，不能淘汰");
        }
        TournamentEntry eliminator = null;
        if (request != null && request.getEliminatorEntryId() != null) {
            eliminator = entryMapper.selectById(request.getEliminatorEntryId());
            if (eliminator == null || !tournamentId.equals(eliminator.getTournamentId())
                    || !"ACTIVE".equals(eliminator.getStatus())) {
                throw BizException.badRequest("淘汰者必须是在场比赛选手");
            }
            if (eliminator.getId().equals(target.getId())) {
                throw BizException.badRequest("选手不能淘汰自己");
            }
        }
        long bounty = target.getBountyCents() == null ? 0L : target.getBountyCents();
        if (bounty > 0 && eliminator == null) {
            throw BizException.badRequest("请选择淘汰者，以便发放赏金");
        }
        String bountyType = request == null || request.getBountyType() == null
                ? "STANDARD" : request.getBountyType().trim().toUpperCase();
        if (!"STANDARD".equals(bountyType) && !"PROGRESSIVE".equals(bountyType)) {
            throw BizException.badRequest("不支持的赏金类型");
        }
        long immediate;
        long carried;
        if ("PROGRESSIVE".equals(bountyType)) {
            immediate = bounty / 2L;
            carried = bounty - immediate;
        } else {
            immediate = bounty;
            carried = 0L;
        }

        Knockout knockout = new Knockout();
        knockout.setTournamentId(tournamentId);
        knockout.setEliminatedEntryId(target.getId());
        knockout.setEliminatorEntryId(eliminator == null ? null : eliminator.getId());
        knockout.setBountyType(bountyType);
        knockout.setImmediateCents(immediate);
        knockout.setCarriedCents(carried);
        knockoutMapper.insert(knockout);

        target.setStatus("ELIMINATED");
        target.setEliminatedAt(System.currentTimeMillis());
        target.setFinishRank(null);
        entryMapper.updateById(target);

        if (eliminator != null) {
            if (carried > 0) {
                eliminator.setBountyCents((eliminator.getBountyCents() == null ? 0L : eliminator.getBountyCents()) + carried);
                entryMapper.updateById(eliminator);
            }
            if (immediate > 0) {
                ledgerService.recordAward(tournamentId, eliminator.getId(), eliminator.getPlayerId(),
                        LedgerService.CAT_BOUNTY_WIN, immediate, true,
                        "赏金：淘汰 " + target.getNameSnapshot(), knockout.getId());
            }
        }
        String message = target.getNameSnapshot() + " 被淘汰";
        if (eliminator != null) {
            message += "（淘汰者：" + eliminator.getNameSnapshot();
            if (immediate > 0) {
                message += "，赏金 " + immediate + " 分";
            }
            message += "）";
        }
        eventLogService.log(tournamentId, "ELIMINATE", message);
        timerService.publishSnapshot(tournamentId);
        return toVO(entryMapper.selectById(target.getId()), ledgerService.entryTotals(tournamentId).get(target.getId()));
    }

    @Transactional
    public EntryVO undoLastElimination(Long tournamentId) {
        Tournament tournament = requireTournament(tournamentId);
        if ("FINISHED".equals(tournament.getStatus()) || "CANCELLED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已结束，不能撤销淘汰");
        }
        List<Knockout> knockouts = knockoutMapper.selectList(new QueryWrapper<Knockout>()
                .eq("tournament_id", tournamentId).orderByDesc("id").last("LIMIT 1"));
        if (knockouts.isEmpty()) {
            throw BizException.badRequest("没有可撤销的淘汰记录");
        }
        Knockout knockout = knockouts.get(0);
        TournamentEntry target = entryMapper.selectById(knockout.getEliminatedEntryId());
        if (target == null) {
            throw BizException.badRequest("淘汰记录对应的选手不存在");
        }
        if (!"ELIMINATED".equals(target.getStatus())) {
            throw BizException.badRequest("该选手已被重新报名，无法撤销淘汰");
        }
        Long laterEntries = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("player_id", target.getPlayerId())
                .eq("tournament_id", tournamentId)
                .gt("id", target.getId()));
        if (laterEntries != null && laterEntries > 0) {
            throw BizException.badRequest("该选手已经重新报名，无法撤销淘汰");
        }
        TournamentEntry eliminator = knockout.getEliminatorEntryId() == null
                ? null : entryMapper.selectById(knockout.getEliminatorEntryId());
        long carried = knockout.getCarriedCents() == null ? 0L : knockout.getCarriedCents();
        if (eliminator != null && carried > 0) {
            long current = eliminator.getBountyCents() == null ? 0L : eliminator.getBountyCents();
            eliminator.setBountyCents(Math.max(0L, current - carried));
            entryMapper.updateById(eliminator);
        }
        ledgerService.cancelByRef(tournamentId, knockout.getId(), LedgerService.CAT_BOUNTY_WIN);
        knockoutMapper.deleteById(knockout.getId());
        target.setStatus("ACTIVE");
        target.setEliminatedAt(null);
        target.setFinishRank(null);
        entryMapper.updateById(target);
        eventLogService.log(tournamentId, "UNDO", "撤销淘汰：" + target.getNameSnapshot() + " 重新回到比赛");
        timerService.publishSnapshot(tournamentId);
        return toVO(target, ledgerService.entryTotals(tournamentId).get(target.getId()));
    }

    public List<KnockoutVO> knockouts(Long tournamentId) {
        requireTournament(tournamentId);
        List<Knockout> knocks = knockoutMapper.selectList(new QueryWrapper<Knockout>()
                .eq("tournament_id", tournamentId).orderByDesc("id"));
        Map<Long, TournamentEntry> entries = new HashMap<Long, TournamentEntry>();
        for (TournamentEntry entry : entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId))) {
            entries.put(entry.getId(), entry);
        }
        List<KnockoutVO> result = new ArrayList<KnockoutVO>();
        for (Knockout knockout : knocks) {
            KnockoutVO vo = new KnockoutVO();
            vo.setId(knockout.getId());
            vo.setTournamentId(knockout.getTournamentId());
            vo.setEliminatedEntryId(knockout.getEliminatedEntryId());
            vo.setEliminatorEntryId(knockout.getEliminatorEntryId());
            vo.setBountyType(knockout.getBountyType());
            vo.setImmediateCents(knockout.getImmediateCents());
            vo.setCarriedCents(knockout.getCarriedCents());
            vo.setCreatedAt(knockout.getCreatedAt());
            TournamentEntry eliminated = entries.get(knockout.getEliminatedEntryId());
            TournamentEntry eliminator = knockout.getEliminatorEntryId() == null
                    ? null : entries.get(knockout.getEliminatorEntryId());
            vo.setEliminatedName(eliminated == null ? null : eliminated.getNameSnapshot());
            vo.setEliminatorName(eliminator == null ? null : eliminator.getNameSnapshot());
            result.add(vo);
        }
        return result;
    }

    /**
     * 返回当前不能报名的原因；可用于公开报名页展示，null 表示可以报名。
     */
    public String registrationBlockReason(Long tournamentId) {
        return registrationBlockReason(requireTournament(tournamentId));
    }

    private String registrationBlockReason(Tournament tournament) {
        if ("FINISHED".equals(tournament.getStatus()) || "CANCELLED".equals(tournament.getStatus())) {
            return "赛事已结束，不能报名";
        }
        if (Boolean.TRUE.equals(tournament.getRegistrationClosed())) {
            return "报名已截止";
        }
        if ("RUNNING".equals(tournament.getStatus())) {
            String timerStatus = timerService.timerStatus(tournament.getId());
            if (TimerEngine.RUNNING.equals(timerStatus) || TimerEngine.PAUSED.equals(timerStatus)
                    || TimerEngine.OVERTIME.equals(timerStatus)) {
                int ordinal = timerService.currentBlindOrdinal(tournament.getId());
                int limit = tournament.getLateEntryUntilLevel() == null ? 0 : tournament.getLateEntryUntilLevel();
                if (ordinal > limit) {
                    return "已超过迟到报名截止级别（第 " + limit + " 级）";
                }
            }
        }
        return null;
    }

    private void requireRegistrationOpen(Tournament tournament) {
        String reason = registrationBlockReason(tournament);
        if (reason != null) {
            throw BizException.badRequest(reason);
        }
    }

    private Player resolvePlayer(EntryCreateRequest request) {
        if (request.getPlayerId() != null) {
            Player player = playerMapper.selectById(request.getPlayerId());
            if (player == null) {
                throw BizException.badRequest("玩家不存在");
            }
            return player;
        }
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.isEmpty()) {
            throw BizException.badRequest("请输入玩家名称");
        }
        List<Player> matched = playerMapper.selectList(new QueryWrapper<Player>()
                .eq("name", name).orderByAsc("id"));
        if (!matched.isEmpty()) {
            return matched.get(0);
        }
        Player player = new Player();
        player.setName(name);
        player.setPhone(request.getPhone());
        player.setNote(request.getNote());
        playerMapper.insert(player);
        return player;
    }

    private void requirePlaying(Long tournamentId, String action) {
        Tournament tournament = requireTournament(tournamentId);
        if (!"RUNNING".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事未在进行中，不能" + action);
        }
    }

    private int requireStartedOrdinal(Long tournamentId) {
        String status = timerService.timerStatus(tournamentId);
        if (!TimerEngine.RUNNING.equals(status) && !TimerEngine.PAUSED.equals(status)
                && !TimerEngine.OVERTIME.equals(status)) {
            throw BizException.badRequest("计时尚未开始");
        }
        return timerService.currentBlindOrdinal(tournamentId);
    }

    private TournamentEntry requireActiveEntry(Long tournamentId, Long entryId) {
        TournamentEntry entry = entryMapper.selectById(entryId);
        if (entry == null || !tournamentId.equals(entry.getTournamentId())) {
            throw BizException.notFound("报名记录不存在");
        }
        if (!"ACTIVE".equals(entry.getStatus())) {
            throw BizException.badRequest("该选手已不在比赛中");
        }
        return entry;
    }

    private int nextEntryNo(Long tournamentId) {
        Long count = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId));
        return (count == null ? 0 : count.intValue()) + 1;
    }

    private Tournament requireTournament(Long tournamentId) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        return tournament;
    }

    private EntryVO toVO(TournamentEntry entry, LedgerService.EntryTotals totals) {
        EntryVO vo = new EntryVO();
        vo.setId(entry.getId());
        vo.setTournamentId(entry.getTournamentId());
        vo.setPlayerId(entry.getPlayerId());
        vo.setPlayerName(entry.getNameSnapshot());
        vo.setStatus(entry.getStatus());
        vo.setTableNo(entry.getTableNo());
        vo.setSeatNo(entry.getSeatNo());
        vo.setChips(entry.getChips());
        vo.setBountyCents(entry.getBountyCents());
        vo.setRebuyCount(entry.getRebuyCount());
        vo.setAddonCount(entry.getAddonCount());
        vo.setEntryNo(entry.getEntryNo());
        vo.setFinishRank(entry.getFinishRank());
        vo.setEliminatedAt(entry.getEliminatedAt());
        vo.setCreatedAt(entry.getCreatedAt());
        vo.setTotalChargeCents(totals == null ? 0L : totals.getTotalChargeCents());
        vo.setPaidChargeCents(totals == null ? 0L : totals.getPaidChargeCents());
        vo.setOutstandingChargeCents(totals == null ? 0L : totals.getOutstandingChargeCents());
        vo.setAwardCents(totals == null ? 0L : totals.getAwardCents());
        vo.setRefundCents(totals == null ? 0L : totals.getRefundCents());
        vo.setNetCents(totals == null ? 0L : totals.getNetCents());
        return vo;
    }
}
