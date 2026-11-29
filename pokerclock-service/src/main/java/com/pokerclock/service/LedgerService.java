package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.LedgerCreateRequest;
import com.pokerclock.model.dto.LedgerUpdateRequest;
import com.pokerclock.model.entity.LedgerEntry;
import com.pokerclock.model.entity.Player;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.LedgerItemVO;
import com.pokerclock.model.vo.LedgerPlayerRowVO;
import com.pokerclock.model.vo.LedgerVO;
import com.pokerclock.model.vo.TransferVO;
import com.pokerclock.service.mapper.LedgerEntryMapper;
import com.pokerclock.service.mapper.PlayerMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class LedgerService {

    public static final String DIRECTION_CHARGE = "CHARGE";
    public static final String DIRECTION_AWARD = "AWARD";

    public static final String CAT_BUY_IN = "BUY_IN";
    public static final String CAT_REENTRY = "REENTRY";
    public static final String CAT_REBUY = "REBUY";
    public static final String CAT_ADD_ON = "ADD_ON";
    public static final String CAT_FEE = "FEE";
    public static final String CAT_BOUNTY = "BOUNTY";
    public static final String CAT_FOOD = "FOOD";
    public static final String CAT_PRIZE = "PRIZE";
    public static final String CAT_BOUNTY_WIN = "BOUNTY_WIN";
    public static final String CAT_REFUND = "REFUND";

    public static final Set<String> GAME_CHARGE_CATEGORIES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(CAT_BUY_IN, CAT_REENTRY, CAT_REBUY, CAT_ADD_ON, CAT_BOUNTY)));
    public static final Set<String> HOST_CHARGE_CATEGORIES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(CAT_FEE, CAT_FOOD)));
    public static final Set<String> AWARD_CATEGORIES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(CAT_PRIZE, CAT_BOUNTY_WIN)));

    private final LedgerEntryMapper ledgerEntryMapper;
    private final TournamentEntryMapper entryMapper;
    private final TournamentMapper tournamentMapper;
    private final PlayerMapper playerMapper;

    public LedgerService(LedgerEntryMapper ledgerEntryMapper, TournamentEntryMapper entryMapper,
                         TournamentMapper tournamentMapper, PlayerMapper playerMapper) {
        this.ledgerEntryMapper = ledgerEntryMapper;
        this.entryMapper = entryMapper;
        this.tournamentMapper = tournamentMapper;
        this.playerMapper = playerMapper;
    }

    public static class Pools {
        private long prizePoolCents;
        private long bountyPoolCents;
        private long feeTotalCents;
        private long foodTotalCents;
        private long refundTotalCents;
        private long totalChargesCents;
        private long totalAwardsCents;

        public long getPrizePoolCents() {
            return prizePoolCents;
        }

        public long getBountyPoolCents() {
            return bountyPoolCents;
        }

        public long getFeeTotalCents() {
            return feeTotalCents;
        }

        public long getFoodTotalCents() {
            return foodTotalCents;
        }

        public long getRefundTotalCents() {
            return refundTotalCents;
        }

        public long getTotalChargesCents() {
            return totalChargesCents;
        }

        public long getTotalAwardsCents() {
            return totalAwardsCents;
        }

        public long getGameChargesCents() {
            return prizePoolCents + bountyPoolCents;
        }
    }

    public static class EntryTotals {
        private long totalChargeCents;
        private long paidChargeCents;
        private long outstandingChargeCents;
        private long gameChargeCents;
        private long awardCents;
        private long refundCents;
        private long netCents;

        public long getTotalChargeCents() {
            return totalChargeCents;
        }

        public long getPaidChargeCents() {
            return paidChargeCents;
        }

        public long getOutstandingChargeCents() {
            return outstandingChargeCents;
        }

        public long getGameChargeCents() {
            return gameChargeCents;
        }

        public long getAwardCents() {
            return awardCents;
        }

        public long getRefundCents() {
            return refundCents;
        }

        public long getNetCents() {
            return netCents;
        }
    }

    @Transactional
    public LedgerEntry recordCharge(Long tournamentId, Long entryId, Long playerId, String category,
                                    long amountCents, boolean paid, String note, Long refId) {
        if (amountCents <= 0) {
            return null;
        }
        LedgerEntry entry = new LedgerEntry();
        entry.setDirection(DIRECTION_CHARGE);
        entry.setCategory(category);
        entry.setTournamentId(tournamentId);
        entry.setEntryId(entryId);
        entry.setPlayerId(playerId);
        entry.setAmountCents(amountCents);
        entry.setPaid(paid);
        entry.setCancelled(Boolean.FALSE);
        entry.setRefId(refId);
        entry.setNote(note);
        ledgerEntryMapper.insert(entry);
        return entry;
    }

    @Transactional
    public LedgerEntry recordAward(Long tournamentId, Long entryId, Long playerId, String category,
                                   long amountCents, boolean paid, String note, Long refId) {
        if (amountCents <= 0) {
            return null;
        }
        LedgerEntry entry = new LedgerEntry();
        entry.setDirection(DIRECTION_AWARD);
        entry.setCategory(category);
        entry.setTournamentId(tournamentId);
        entry.setEntryId(entryId);
        entry.setPlayerId(playerId);
        entry.setAmountCents(amountCents);
        entry.setPaid(paid);
        entry.setCancelled(Boolean.FALSE);
        entry.setRefId(refId);
        entry.setNote(note);
        ledgerEntryMapper.insert(entry);
        return entry;
    }

    @Transactional
    public LedgerEntry manualCreate(Long tournamentId, LedgerCreateRequest request) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        if ("FINISHED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已结束，不能新增记账");
        }
        String category = request.getCategory() == null ? "" : request.getCategory().trim().toUpperCase();
        if (!CAT_FEE.equals(category) && !CAT_FOOD.equals(category) && !CAT_REFUND.equals(category)) {
            throw BizException.badRequest("手动记账类型仅支持 FEE / FOOD / REFUND");
        }
        TournamentEntry entry = null;
        if (request.getEntryId() != null) {
            entry = entryMapper.selectById(request.getEntryId());
            if (entry == null || !tournamentId.equals(entry.getTournamentId())) {
                throw BizException.badRequest("报名记录不属于该赛事");
            }
        }
        Long playerId = request.getPlayerId();
        if (playerId == null && entry != null) {
            playerId = entry.getPlayerId();
        }
        if (playerId != null && playerMapper.selectById(playerId) == null) {
            throw BizException.badRequest("玩家不存在");
        }
        if (request.getAmountCents() == null || request.getAmountCents() <= 0) {
            throw BizException.badRequest("金额必须大于 0");
        }
        boolean paid = request.getPaid() == null || request.getPaid();
        String note = request.getNote();
        if (note == null || note.trim().isEmpty()) {
            note = CAT_FEE.equals(category) ? "服务费" : CAT_FOOD.equals(category) ? "餐费" : "退款";
        }
        return recordCharge(tournamentId, entry == null ? null : entry.getId(), playerId, category,
                request.getAmountCents(), paid, note, null);
    }

    @Transactional
    public LedgerEntry update(Long ledgerId, LedgerUpdateRequest request) {
        LedgerEntry entry = ledgerEntryMapper.selectById(ledgerId);
        if (entry == null) {
            throw BizException.notFound("记账记录不存在");
        }
        if (Boolean.TRUE.equals(entry.getCancelled())) {
            throw BizException.badRequest("已作废的记录不能修改");
        }
        Tournament tournament = tournamentMapper.selectById(entry.getTournamentId());
        boolean finished = tournament != null && "FINISHED".equals(tournament.getStatus());
        if (request.getAmountCents() != null) {
            if (finished) {
                throw BizException.badRequest("赛事已结束，不能修改金额");
            }
            if (request.getAmountCents() <= 0) {
                throw BizException.badRequest("金额必须大于 0");
            }
            entry.setAmountCents(request.getAmountCents());
        }
        if (request.getPaid() != null) {
            entry.setPaid(request.getPaid());
        }
        if (request.getNote() != null) {
            entry.setNote(request.getNote());
        }
        ledgerEntryMapper.updateById(entry);
        return entry;
    }

    @Transactional
    public LedgerEntry cancel(Long ledgerId) {
        LedgerEntry entry = ledgerEntryMapper.selectById(ledgerId);
        if (entry == null) {
            throw BizException.notFound("记账记录不存在");
        }
        if (Boolean.TRUE.equals(entry.getCancelled())) {
            return entry;
        }
        Tournament tournament = tournamentMapper.selectById(entry.getTournamentId());
        if (tournament != null && "FINISHED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已结束，不能作废记账");
        }
        entry.setCancelled(Boolean.TRUE);
        ledgerEntryMapper.updateById(entry);
        return entry;
    }

    public List<LedgerEntry> activeLedger(Long tournamentId) {
        return ledgerEntryMapper.selectList(new QueryWrapper<LedgerEntry>()
                .eq("tournament_id", tournamentId)
                .eq("cancelled", Boolean.FALSE)
                .orderByAsc("id"));
    }

    public Pools pools(Long tournamentId) {
        Pools pools = new Pools();
        for (LedgerEntry entry : activeLedger(tournamentId)) {
            applyToPools(pools, entry);
        }
        return pools;
    }

    private void applyToPools(Pools pools, LedgerEntry entry) {
        long amount = entry.getAmountCents() == null ? 0L : entry.getAmountCents();
        if (DIRECTION_CHARGE.equals(entry.getDirection())) {
            String category = entry.getCategory();
            if (CAT_BUY_IN.equals(category) || CAT_REENTRY.equals(category)
                    || CAT_REBUY.equals(category) || CAT_ADD_ON.equals(category)) {
                pools.prizePoolCents += amount;
            } else if (CAT_BOUNTY.equals(category)) {
                pools.bountyPoolCents += amount;
            } else if (CAT_FEE.equals(category)) {
                pools.feeTotalCents += amount;
            } else if (CAT_FOOD.equals(category)) {
                pools.foodTotalCents += amount;
            } else if (CAT_REFUND.equals(category)) {
                pools.refundTotalCents += amount;
            }
        } else if (DIRECTION_AWARD.equals(entry.getDirection())
                && (CAT_PRIZE.equals(entry.getCategory()) || CAT_BOUNTY_WIN.equals(entry.getCategory()))) {
            pools.totalAwardsCents += amount;
        }
        pools.totalChargesCents = pools.prizePoolCents + pools.bountyPoolCents
                + pools.feeTotalCents + pools.foodTotalCents;
    }

    public Map<Long, EntryTotals> entryTotals(Long tournamentId) {
        Map<Long, EntryTotals> result = new HashMap<Long, EntryTotals>();
        for (LedgerEntry ledger : activeLedger(tournamentId)) {
            if (ledger.getEntryId() == null) {
                continue;
            }
            EntryTotals totals = result.get(ledger.getEntryId());
            if (totals == null) {
                totals = new EntryTotals();
                result.put(ledger.getEntryId(), totals);
            }
            long amount = ledger.getAmountCents() == null ? 0L : ledger.getAmountCents();
            boolean paid = Boolean.TRUE.equals(ledger.getPaid());
            if (DIRECTION_CHARGE.equals(ledger.getDirection())) {
                if (CAT_REFUND.equals(ledger.getCategory())) {
                    totals.refundCents += amount;
                } else {
                    totals.totalChargeCents += amount;
                    if (paid) {
                        totals.paidChargeCents += amount;
                    }
                    if (GAME_CHARGE_CATEGORIES.contains(ledger.getCategory())) {
                        totals.gameChargeCents += amount;
                    }
                }
            } else if (DIRECTION_AWARD.equals(ledger.getDirection())) {
                totals.awardCents += amount;
            }
        }
        for (EntryTotals totals : result.values()) {
            totals.outstandingChargeCents = totals.totalChargeCents - totals.paidChargeCents;
            totals.netCents = totals.awardCents - totals.gameChargeCents;
        }
        return result;
    }

    public LedgerVO ledger(Long tournamentId) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        List<LedgerEntry> all = ledgerEntryMapper.selectList(new QueryWrapper<LedgerEntry>()
                .eq("tournament_id", tournamentId).orderByAsc("id"));
        List<TournamentEntry> entries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId).orderByAsc("id"));
        Map<Long, TournamentEntry> entryMap = new HashMap<Long, TournamentEntry>();
        for (TournamentEntry entry : entries) {
            entryMap.put(entry.getId(), entry);
        }
        Map<Long, Player> playerMap = new HashMap<Long, Player>();
        for (Player player : playerMapper.selectList(null)) {
            playerMap.put(player.getId(), player);
        }

        LedgerVO vo = new LedgerVO();
        vo.setTournamentId(tournamentId);
        vo.setTournamentName(tournament.getName());

        Pools pools = new Pools();
        Map<Long, LedgerPlayerRowVO> rows = new LinkedHashMap<Long, LedgerPlayerRowVO>();
        Map<Long, Set<Long>> playerEntries = new HashMap<Long, Set<Long>>();
        for (TournamentEntry entry : entries) {
            Set<Long> set = playerEntries.get(entry.getPlayerId());
            if (set == null) {
                set = new HashSet<Long>();
                playerEntries.put(entry.getPlayerId(), set);
            }
            set.add(entry.getId());
        }

        for (LedgerEntry entry : all) {
            LedgerItemVO item = new LedgerItemVO();
            item.setId(entry.getId());
            item.setDirection(entry.getDirection());
            item.setCategory(entry.getCategory());
            item.setEntryId(entry.getEntryId());
            item.setPlayerId(entry.getPlayerId());
            item.setAmountCents(entry.getAmountCents());
            item.setPaid(entry.getPaid());
            item.setCancelled(entry.getCancelled());
            item.setRefId(entry.getRefId());
            item.setNote(entry.getNote());
            item.setCreatedAt(entry.getCreatedAt());
            TournamentEntry related = entry.getEntryId() == null ? null : entryMap.get(entry.getEntryId());
            if (related != null) {
                item.setEntryNo(related.getEntryNo());
                item.setPlayerName(related.getNameSnapshot());
            }
            Long playerId = entry.getPlayerId() != null ? entry.getPlayerId()
                    : (related == null ? null : related.getPlayerId());
            if (item.getPlayerName() == null && playerId != null) {
                Player player = playerMap.get(playerId);
                item.setPlayerName(player == null ? null : player.getName());
            }
            if (item.getPlayerId() == null) {
                item.setPlayerId(playerId);
            }
            vo.getEntries().add(item);

            if (Boolean.TRUE.equals(entry.getCancelled())) {
                continue;
            }
            applyToPools(pools, entry);
            if (playerId == null) {
                continue;
            }
            LedgerPlayerRowVO row = rows.get(playerId);
            if (row == null) {
                row = new LedgerPlayerRowVO();
                row.setPlayerId(playerId);
                Player player = playerMap.get(playerId);
                String name = player == null ? null : player.getName();
                if (name == null && related != null) {
                    name = related.getNameSnapshot();
                }
                row.setPlayerName(name == null ? "玩家" + playerId : name);
                row.setChargesCents(0L);
                row.setChargesPaidCents(0L);
                row.setChargesOutstandingCents(0L);
                row.setAwardsCents(0L);
                row.setAwardsPaidCents(0L);
                row.setAwardsOutstandingCents(0L);
                row.setRefundCents(0L);
                row.setNetCents(0L);
                rows.put(playerId, row);
            }
            long amount = entry.getAmountCents() == null ? 0L : entry.getAmountCents();
            boolean paid = Boolean.TRUE.equals(entry.getPaid());
            if (DIRECTION_CHARGE.equals(entry.getDirection())) {
                if (CAT_REFUND.equals(entry.getCategory())) {
                    row.setRefundCents(row.getRefundCents() + amount);
                } else if (GAME_CHARGE_CATEGORIES.contains(entry.getCategory())) {
                    row.setChargesCents(row.getChargesCents() + amount);
                    if (paid) {
                        row.setChargesPaidCents(row.getChargesPaidCents() + amount);
                    }
                }
            } else if (DIRECTION_AWARD.equals(entry.getDirection())
                    && AWARD_CATEGORIES.contains(entry.getCategory())) {
                row.setAwardsCents(row.getAwardsCents() + amount);
                if (paid) {
                    row.setAwardsPaidCents(row.getAwardsPaidCents() + amount);
                }
            }
        }

        for (LedgerPlayerRowVO row : rows.values()) {
            row.setChargesOutstandingCents(row.getChargesCents() - row.getChargesPaidCents());
            row.setAwardsOutstandingCents(row.getAwardsCents() - row.getAwardsPaidCents());
            row.setNetCents(row.getAwardsCents() - row.getChargesCents());
            Set<Long> set = playerEntries.get(row.getPlayerId());
            row.setEntries(set == null ? 0 : set.size());
        }
        List<LedgerPlayerRowVO> playerRows = new ArrayList<LedgerPlayerRowVO>(rows.values());
        playerRows.sort(new Comparator<LedgerPlayerRowVO>() {
            @Override
            public int compare(LedgerPlayerRowVO a, LedgerPlayerRowVO b) {
                int cmp = Long.compare(b.getNetCents(), a.getNetCents());
                if (cmp != 0) {
                    return cmp;
                }
                String na = a.getPlayerName() == null ? "" : a.getPlayerName();
                String nb = b.getPlayerName() == null ? "" : b.getPlayerName();
                return na.compareTo(nb);
            }
        });
        vo.setPlayers(playerRows);
        vo.setTransfers(buildTransfers(playerRows));
        vo.setPrizePoolCents(pools.prizePoolCents);
        vo.setBountyPoolCents(pools.bountyPoolCents);
        vo.setFeeTotalCents(pools.feeTotalCents);
        vo.setFoodTotalCents(pools.foodTotalCents);
        vo.setRefundTotalCents(pools.refundTotalCents);
        vo.setTotalChargesCents(pools.totalChargesCents);
        vo.setTotalAwardsCents(pools.totalAwardsCents);
        vo.setBalanced(pools.getGameChargesCents() > 0
                && pools.totalAwardsCents == pools.getGameChargesCents());
        return vo;
    }

    private List<TransferVO> buildTransfers(List<LedgerPlayerRowVO> rows) {
        List<LedgerPlayerRowVO> debtors = new ArrayList<LedgerPlayerRowVO>();
        List<LedgerPlayerRowVO> creditors = new ArrayList<LedgerPlayerRowVO>();
        for (LedgerPlayerRowVO row : rows) {
            if (row.getNetCents() < 0) {
                debtors.add(row);
            } else if (row.getNetCents() > 0) {
                creditors.add(row);
            }
        }
        Comparator<LedgerPlayerRowVO> byAmountDesc = new Comparator<LedgerPlayerRowVO>() {
            @Override
            public int compare(LedgerPlayerRowVO a, LedgerPlayerRowVO b) {
                return Long.compare(Math.abs(b.getNetCents()), Math.abs(a.getNetCents()));
            }
        };
        debtors.sort(byAmountDesc);
        creditors.sort(byAmountDesc);
        long[] available = new long[creditors.size()];
        for (int i = 0; i < creditors.size(); i++) {
            available[i] = creditors.get(i).getNetCents();
        }
        List<TransferVO> result = new ArrayList<TransferVO>();
        int ci = 0;
        for (LedgerPlayerRowVO debtor : debtors) {
            long remaining = -debtor.getNetCents();
            while (remaining > 0 && ci < creditors.size()) {
                LedgerPlayerRowVO creditor = creditors.get(ci);
                long amount = Math.min(remaining, available[ci]);
                if (amount > 0) {
                    TransferVO transfer = new TransferVO();
                    transfer.setFromPlayerId(debtor.getPlayerId());
                    transfer.setFromPlayerName(debtor.getPlayerName());
                    transfer.setToPlayerId(creditor.getPlayerId());
                    transfer.setToPlayerName(creditor.getPlayerName());
                    transfer.setAmountCents(amount);
                    result.add(transfer);
                }
                remaining -= amount;
                available[ci] -= amount;
                if (available[ci] <= 0) {
                    ci++;
                }
            }
        }
        return result;
    }

    @Transactional
    public int cancelByRef(Long tournamentId, Long refId, String category) {
        List<LedgerEntry> list = ledgerEntryMapper.selectList(new QueryWrapper<LedgerEntry>()
                .eq("tournament_id", tournamentId)
                .eq("ref_id", refId)
                .eq("category", category)
                .eq("cancelled", Boolean.FALSE));
        int count = 0;
        for (LedgerEntry entry : list) {
            entry.setCancelled(Boolean.TRUE);
            ledgerEntryMapper.updateById(entry);
            count++;
        }
        return count;
    }
}
