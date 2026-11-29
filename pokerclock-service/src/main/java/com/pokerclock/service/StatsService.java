package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.model.entity.LedgerEntry;
import com.pokerclock.model.entity.Player;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.LeaderboardRowVO;
import com.pokerclock.model.vo.PlayerHistoryRowVO;
import com.pokerclock.model.vo.PlayerVO;
import com.pokerclock.model.vo.StatsOverviewVO;
import com.pokerclock.service.mapper.LedgerEntryMapper;
import com.pokerclock.service.mapper.PlayerMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class StatsService {

    private final TournamentMapper tournamentMapper;
    private final TournamentEntryMapper entryMapper;
    private final LedgerEntryMapper ledgerEntryMapper;
    private final PlayerMapper playerMapper;

    public StatsService(TournamentMapper tournamentMapper, TournamentEntryMapper entryMapper,
                        LedgerEntryMapper ledgerEntryMapper, PlayerMapper playerMapper) {
        this.tournamentMapper = tournamentMapper;
        this.entryMapper = entryMapper;
        this.ledgerEntryMapper = ledgerEntryMapper;
        this.playerMapper = playerMapper;
    }

    public StatsOverviewVO overview(Integer year) {
        List<Tournament> finished = finishedTournaments(year);
        StatsOverviewVO vo = new StatsOverviewVO();
        vo.setTournamentsFinished(finished.size());
        vo.setTournamentsRunning((int) (long) tournamentMapper.selectCount(
                new QueryWrapper<Tournament>().eq("status", "RUNNING")));
        int totalEntries = 0;
        long prizePool = 0L;
        long bountyPool = 0L;
        long feeTotal = 0L;
        long durationSum = 0L;
        int durationCount = 0;
        List<Long> ids = idsOf(finished);
        for (Tournament tournament : finished) {
            if (tournament.getStartTime() != null && tournament.getEndTime() != null
                    && tournament.getEndTime() > tournament.getStartTime()) {
                durationSum += (tournament.getEndTime() - tournament.getStartTime()) / 60000L;
                durationCount++;
            }
        }
        if (!ids.isEmpty()) {
            totalEntries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                    .in("tournament_id", ids)).size();
            List<LedgerEntry> ledger = ledgerEntryMapper.selectList(new QueryWrapper<LedgerEntry>()
                    .in("tournament_id", ids)
                    .eq("cancelled", Boolean.FALSE));
            for (LedgerEntry item : ledger) {
                if (LedgerService.CAT_BOUNTY.equals(item.getCategory())) {
                    bountyPool += amount(item);
                } else if (LedgerService.CAT_FEE.equals(item.getCategory())
                        || LedgerService.CAT_FOOD.equals(item.getCategory())) {
                    feeTotal += amount(item);
                } else if (LedgerService.GAME_CHARGE_CATEGORIES.contains(item.getCategory())) {
                    prizePool += amount(item);
                }
            }
        }
        vo.setTotalEntries(totalEntries);
        vo.setTotalPlayers((int) (long) playerMapper.selectCount(null));
        vo.setTotalPrizePoolCents(prizePool);
        vo.setTotalBountyCents(bountyPool);
        vo.setTotalFeeCents(feeTotal);
        vo.setAvgDurationMinutes(durationCount == 0 ? 0L : durationSum / durationCount);
        List<Tournament> running = tournamentMapper.selectList(new QueryWrapper<Tournament>()
                .eq("status", "RUNNING").orderByDesc("id"));
        vo.setActiveTournamentId(running.isEmpty() ? null : running.get(0).getId());
        return vo;
    }

    public List<LeaderboardRowVO> leaderboard(Integer year) {
        Map<Long, Agg> agg = aggregate(year);
        List<LeaderboardRowVO> rows = new ArrayList<LeaderboardRowVO>();
        for (Map.Entry<Long, Agg> e : agg.entrySet()) {
            Agg a = e.getValue();
            if (a.games.isEmpty() && a.entries == 0) {
                continue;
            }
            LeaderboardRowVO row = new LeaderboardRowVO();
            row.setPlayerId(e.getKey());
            row.setPlayerName(a.name);
            row.setGames(a.games.size());
            row.setEntries(a.entries);
            row.setWins(a.wins);
            row.setCashes(a.cashTournaments.size());
            row.setWinningsCents(a.winnings);
            row.setCostCents(a.cost);
            row.setNetCents(a.winnings - a.cost);
            row.setPoints(a.points);
            row.setRoiPct(a.cost > 0 ? round(a.winnings * 100D / a.cost) : 0D);
            rows.add(row);
        }
        rows.sort(new Comparator<LeaderboardRowVO>() {
            @Override
            public int compare(LeaderboardRowVO a, LeaderboardRowVO b) {
                int cmp = Integer.compare(b.getPoints(), a.getPoints());
                if (cmp != 0) {
                    return cmp;
                }
                cmp = Long.compare(b.getNetCents(), a.getNetCents());
                if (cmp != 0) {
                    return cmp;
                }
                return Integer.compare(b.getGames(), a.getGames());
            }
        });
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).setRank(i + 1);
        }
        return rows;
    }

    public String leaderboardCsv(Integer year) {
        List<LeaderboardRowVO> rows = leaderboard(year);
        StringBuilder sb = new StringBuilder("﻿");
        sb.append("排名,玩家,场次,买入次数,冠军,进钱次数,总奖励,总支出,净收益,积分,ROI%\n");
        for (LeaderboardRowVO row : rows) {
            sb.append(row.getRank()).append(',')
                    .append(csv(row.getPlayerName())).append(',')
                    .append(row.getGames()).append(',')
                    .append(row.getEntries()).append(',')
                    .append(row.getWins()).append(',')
                    .append(row.getCashes()).append(',')
                    .append(yuan(row.getWinningsCents())).append(',')
                    .append(yuan(row.getCostCents())).append(',')
                    .append(yuan(row.getNetCents())).append(',')
                    .append(row.getPoints()).append(',')
                    .append(String.format(Locale.ROOT, "%.1f", row.getRoiPct() == null ? 0D : row.getRoiPct()))
                    .append('\n');
        }
        return sb.toString();
    }

    public List<PlayerVO> listPlayersWithStats(String keyword, Integer year) {
        QueryWrapper<Player> wrapper = new QueryWrapper<Player>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String value = keyword.trim();
            wrapper.and(w -> w.like("name", value).or().like("phone", value));
        }
        wrapper.orderByAsc("name");
        List<Player> players = playerMapper.selectList(wrapper);
        Map<Long, Agg> agg = aggregate(year);
        List<PlayerVO> result = new ArrayList<PlayerVO>();
        for (Player player : players) {
            PlayerVO vo = new PlayerVO();
            vo.setId(player.getId());
            vo.setName(player.getName());
            vo.setPhone(player.getPhone());
            vo.setNote(player.getNote());
            vo.setCreatedAt(player.getCreatedAt());
            Agg a = agg.get(player.getId());
            if (a == null) {
                vo.setGames(0);
                vo.setEntries(0);
                vo.setWins(0);
                vo.setCashes(0);
                vo.setTotalWinningsCents(0L);
                vo.setTotalCostCents(0L);
                vo.setNetCents(0L);
                vo.setPoints(0);
            } else {
                vo.setGames(a.games.size());
                vo.setEntries(a.entries);
                vo.setWins(a.wins);
                vo.setCashes(a.cashTournaments.size());
                vo.setTotalWinningsCents(a.winnings);
                vo.setTotalCostCents(a.cost);
                vo.setNetCents(a.winnings - a.cost);
                vo.setPoints(a.points);
            }
            result.add(vo);
        }
        return result;
    }

    public List<PlayerHistoryRowVO> playerHistory(Long playerId, Integer year) {
        List<Tournament> finished = finishedTournaments(year);
        Map<Long, Tournament> tournamentMap = new HashMap<Long, Tournament>();
        for (Tournament tournament : finished) {
            tournamentMap.put(tournament.getId(), tournament);
        }
        List<PlayerHistoryRowVO> rows = new ArrayList<PlayerHistoryRowVO>();
        if (finished.isEmpty()) {
            return rows;
        }
        List<Long> ids = idsOf(finished);
        List<TournamentEntry> entries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .in("tournament_id", ids)
                .eq("player_id", playerId));
        if (entries.isEmpty()) {
            return rows;
        }
        Map<Long, Integer> participants = participantsByTournament(ids);
        Map<Long, HistoryAgg> byTournament = new HashMap<Long, HistoryAgg>();
        for (TournamentEntry entry : entries) {
            HistoryAgg h = byTournament.computeIfAbsent(entry.getTournamentId(), k -> new HistoryAgg());
            h.entries++;
            if (!"REENTERED".equals(entry.getStatus()) && entry.getFinishRank() != null) {
                if (h.bestRank == null || entry.getFinishRank() < h.bestRank) {
                    h.bestRank = entry.getFinishRank();
                }
            }
        }
        List<LedgerEntry> ledger = ledgerEntryMapper.selectList(new QueryWrapper<LedgerEntry>()
                .in("tournament_id", ids)
                .eq("player_id", playerId)
                .eq("cancelled", Boolean.FALSE));
        for (LedgerEntry item : ledger) {
            HistoryAgg h = byTournament.computeIfAbsent(item.getTournamentId(), k -> new HistoryAgg());
            long amount = amount(item);
            if (LedgerService.CAT_PRIZE.equals(item.getCategory())) {
                h.prize += amount;
            } else if (LedgerService.CAT_BOUNTY_WIN.equals(item.getCategory())) {
                h.bounty += amount;
            } else if (LedgerService.GAME_CHARGE_CATEGORIES.contains(item.getCategory())) {
                h.charge += amount;
            }
        }
        for (Map.Entry<Long, HistoryAgg> e : byTournament.entrySet()) {
            Tournament tournament = tournamentMap.get(e.getKey());
            if (tournament == null) {
                continue;
            }
            HistoryAgg h = e.getValue();
            PlayerHistoryRowVO row = new PlayerHistoryRowVO();
            row.setTournamentId(tournament.getId());
            row.setTournamentName(tournament.getName());
            row.setEndTime(tournament.getEndTime());
            row.setEntries(h.entries);
            row.setBestRank(h.bestRank);
            row.setPrizeCents(h.prize);
            row.setBountyCents(h.bounty);
            row.setChargeCents(h.charge);
            row.setNetCents(h.prize + h.bounty - h.charge);
            row.setPoints(pointsFor(participants.get(tournament.getId()), h.bestRank));
            rows.add(row);
        }
        rows.sort(new Comparator<PlayerHistoryRowVO>() {
            @Override
            public int compare(PlayerHistoryRowVO a, PlayerHistoryRowVO b) {
                long ta = a.getEndTime() == null ? 0L : a.getEndTime();
                long tb = b.getEndTime() == null ? 0L : b.getEndTime();
                return Long.compare(tb, ta);
            }
        });
        return rows;
    }

    private Map<Long, Agg> aggregate(Integer year) {
        List<Tournament> finished = finishedTournaments(year);
        Map<Long, Agg> result = new HashMap<Long, Agg>();
        if (finished.isEmpty()) {
            return result;
        }
        List<Long> ids = idsOf(finished);
        Map<Long, Integer> participants = participantsByTournament(ids);
        List<TournamentEntry> entries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .in("tournament_id", ids));
        Map<Long, Player> players = new HashMap<Long, Player>();
        for (Player player : playerMapper.selectList(null)) {
            players.put(player.getId(), player);
        }
        for (TournamentEntry entry : entries) {
            if (entry.getPlayerId() == null) {
                continue;
            }
            Agg a = result.computeIfAbsent(entry.getPlayerId(), k -> new Agg());
            if (a.name == null) {
                Player player = players.get(entry.getPlayerId());
                a.name = player != null ? player.getName() : entry.getNameSnapshot();
            }
            a.entries++;
            if (!"REENTERED".equals(entry.getStatus())) {
                a.games.add(entry.getTournamentId());
                if (entry.getFinishRank() != null) {
                    Integer old = a.bestRanks.get(entry.getTournamentId());
                    if (old == null || entry.getFinishRank() < old) {
                        a.bestRanks.put(entry.getTournamentId(), entry.getFinishRank());
                    }
                    if (entry.getFinishRank() == 1) {
                        a.wins++;
                    }
                }
            }
        }
        List<LedgerEntry> ledger = ledgerEntryMapper.selectList(new QueryWrapper<LedgerEntry>()
                .in("tournament_id", ids)
                .eq("cancelled", Boolean.FALSE));
        for (LedgerEntry item : ledger) {
            if (item.getPlayerId() == null) {
                continue;
            }
            Agg a = result.computeIfAbsent(item.getPlayerId(), k -> new Agg());
            long amount = amount(item);
            if (LedgerService.AWARD_CATEGORIES.contains(item.getCategory())) {
                a.winnings += amount;
                if (amount > 0) {
                    a.cashTournaments.add(item.getTournamentId());
                }
            } else if (LedgerService.GAME_CHARGE_CATEGORIES.contains(item.getCategory())) {
                a.cost += amount;
            }
        }
        for (Agg a : result.values()) {
            if (a.name == null) {
                a.name = "玩家";
            }
            int points = 0;
            for (Map.Entry<Long, Integer> best : a.bestRanks.entrySet()) {
                points += pointsFor(participants.get(best.getKey()), best.getValue());
            }
            a.points = points;
        }
        return result;
    }

    private Map<Long, Integer> participantsByTournament(List<Long> tournamentIds) {
        Map<Long, Integer> participants = new HashMap<Long, Integer>();
        if (tournamentIds.isEmpty()) {
            return participants;
        }
        List<TournamentEntry> entries = entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .in("tournament_id", tournamentIds)
                .ne("status", "REENTERED"));
        for (TournamentEntry entry : entries) {
            Integer count = participants.get(entry.getTournamentId());
            participants.put(entry.getTournamentId(), count == null ? 1 : count + 1);
        }
        return participants;
    }

    private int pointsFor(Integer participants, Integer rank) {
        if (participants == null || participants <= 0 || rank == null || rank <= 0) {
            return 0;
        }
        long value = Math.round(10D * (participants - rank + 1) / participants);
        return (int) Math.max(1L, value);
    }

    private List<Tournament> finishedTournaments(Integer year) {
        List<Tournament> all = tournamentMapper.selectList(new QueryWrapper<Tournament>()
                .eq("status", "FINISHED")
                .orderByDesc("end_time"));
        if (year == null) {
            return all;
        }
        ZoneId zone = ZoneId.systemDefault();
        long start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli();
        long end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Tournament> filtered = new ArrayList<Tournament>();
        for (Tournament tournament : all) {
            if (tournament.getEndTime() != null
                    && tournament.getEndTime() >= start && tournament.getEndTime() < end) {
                filtered.add(tournament);
            }
        }
        return filtered;
    }

    private List<Long> idsOf(List<Tournament> tournaments) {
        List<Long> ids = new ArrayList<Long>();
        for (Tournament tournament : tournaments) {
            ids.add(tournament.getId());
        }
        return ids;
    }

    private static long amount(LedgerEntry entry) {
        return entry.getAmountCents() == null ? 0L : entry.getAmountCents();
    }

    private static double round(double value) {
        return Math.round(value * 10D) / 10D;
    }

    private static String yuan(Long cents) {
        long value = cents == null ? 0L : cents;
        return String.format(Locale.ROOT, "%.2f", value / 100D);
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static class Agg {
        private String name;
        private int entries;
        private int wins;
        private long winnings;
        private long cost;
        private int points;
        private final Set<Long> games = new LinkedHashSet<Long>();
        private final Set<Long> cashTournaments = new HashSet<Long>();
        private final Map<Long, Integer> bestRanks = new HashMap<Long, Integer>();
    }

    private static class HistoryAgg {
        private int entries;
        private Integer bestRank;
        private long prize;
        private long bounty;
        private long charge;
    }
}
