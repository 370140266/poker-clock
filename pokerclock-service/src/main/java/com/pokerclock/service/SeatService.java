package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.SeatDrawRequest;
import com.pokerclock.model.dto.SeatMoveRequest;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.SeatBalanceMoveVO;
import com.pokerclock.model.vo.SeatTableVO;
import com.pokerclock.model.vo.SeatVO;
import com.pokerclock.model.vo.SeatingVO;
import com.pokerclock.service.calculator.SeatDrawer;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Service
public class SeatService {

    private final TournamentMapper tournamentMapper;
    private final TournamentEntryMapper entryMapper;
    private final EventLogService eventLogService;
    private final TimerService timerService;

    public SeatService(TournamentMapper tournamentMapper, TournamentEntryMapper entryMapper,
                       EventLogService eventLogService, TimerService timerService) {
        this.tournamentMapper = tournamentMapper;
        this.entryMapper = entryMapper;
        this.eventLogService = eventLogService;
        this.timerService = timerService;
    }

    public SeatingVO seating(Long tournamentId) {
        Tournament tournament = require(tournamentId);
        int tableCount = tournament.getTableCount() == null ? 1 : tournament.getTableCount();
        int seatsPerTable = tournament.getSeatsPerTable() == null ? 9 : tournament.getSeatsPerTable();
        List<TournamentEntry> active = activeEntries(tournamentId);
        Map<String, TournamentEntry> occupied = new HashMap<String, TournamentEntry>();
        for (TournamentEntry entry : active) {
            if (entry.getTableNo() != null && entry.getSeatNo() != null
                    && entry.getTableNo() >= 1 && entry.getTableNo() <= tableCount
                    && entry.getSeatNo() >= 1 && entry.getSeatNo() <= seatsPerTable) {
                String key = entry.getTableNo() + "-" + entry.getSeatNo();
                if (!occupied.containsKey(key)) {
                    occupied.put(key, entry);
                }
            }
        }
        SeatingVO vo = new SeatingVO();
        vo.setTableCount(tableCount);
        vo.setSeatsPerTable(seatsPerTable);
        for (int tableNo = 1; tableNo <= tableCount; tableNo++) {
            SeatTableVO table = new SeatTableVO();
            table.setTableNo(tableNo);
            table.setCapacity(seatsPerTable);
            for (int seatNo = 1; seatNo <= seatsPerTable; seatNo++) {
                TournamentEntry entry = occupied.get(tableNo + "-" + seatNo);
                SeatVO seat = new SeatVO();
                seat.setTableNo(tableNo);
                seat.setSeatNo(seatNo);
                if (entry == null) {
                    seat.setStatus("EMPTY");
                } else {
                    fillSeat(seat, entry);
                }
                table.getSeats().add(seat);
            }
            vo.getTables().add(table);
        }
        for (TournamentEntry entry : active) {
            boolean assigned = entry.getTableNo() != null && entry.getSeatNo() != null
                    && occupied.containsValue(entry);
            if (!assigned) {
                SeatVO seat = new SeatVO();
                fillSeat(seat, entry);
                vo.getUnassigned().add(seat);
            }
        }
        return vo;
    }

    @Transactional
    public SeatingVO draw(Long tournamentId, SeatDrawRequest request) {
        Tournament tournament = require(tournamentId);
        requireEditable(tournament);
        int tableCount = request == null || request.getTableCount() == null
                ? (tournament.getTableCount() == null ? 1 : tournament.getTableCount())
                : request.getTableCount();
        int seatsPerTable = request == null || request.getSeatsPerTable() == null
                ? (tournament.getSeatsPerTable() == null ? 9 : tournament.getSeatsPerTable())
                : request.getSeatsPerTable();
        if (tableCount < 1 || seatsPerTable < 2) {
            throw BizException.badRequest("桌数或每桌座位数不合法");
        }
        List<TournamentEntry> active = activeEntries(tournamentId);
        if (active.isEmpty()) {
            throw BizException.badRequest("没有在场比赛选手，无法抽签");
        }
        if (active.size() > tableCount * seatsPerTable) {
            throw BizException.badRequest("座位不足：需要 " + active.size() + " 个座位，当前只有 "
                    + (tableCount * seatsPerTable) + " 个");
        }
        SeatDrawer drawer = new SeatDrawer();
        List<SeatDrawer.Assignment> assignments = drawer.draw(active, tableCount, seatsPerTable, new Random());
        Map<Long, TournamentEntry> map = new HashMap<Long, TournamentEntry>();
        for (TournamentEntry entry : active) {
            map.put(entry.getId(), entry);
        }
        for (SeatDrawer.Assignment assignment : assignments) {
            TournamentEntry entry = map.get(assignment.getEntryId());
            if (entry != null) {
                entry.setTableNo(assignment.getTableNo());
                entry.setSeatNo(assignment.getSeatNo());
                entryMapper.updateById(entry);
            }
        }
        if (request != null && request.getTableCount() != null) {
            tournament.setTableCount(tableCount);
        }
        if (request != null && request.getSeatsPerTable() != null) {
            tournament.setSeatsPerTable(seatsPerTable);
        }
        tournamentMapper.updateById(tournament);
        eventLogService.log(tournamentId, "SEAT", "座位抽签完成：" + active.size()
                + " 名选手，" + tableCount + " 桌");
        timerService.publishSnapshot(tournamentId);
        return seating(tournamentId);
    }

    @Transactional
    public SeatingVO move(Long tournamentId, Long entryId, SeatMoveRequest request) {
        Tournament tournament = require(tournamentId);
        requireEditable(tournament);
        TournamentEntry entry = entryMapper.selectById(entryId);
        if (entry == null || !tournamentId.equals(entry.getTournamentId())) {
            throw BizException.notFound("报名记录不存在");
        }
        if (!"ACTIVE".equals(entry.getStatus())) {
            throw BizException.badRequest("只有在场选手可以调整座位");
        }
        int tableCount = tournament.getTableCount() == null ? 1 : tournament.getTableCount();
        int seatsPerTable = tournament.getSeatsPerTable() == null ? 9 : tournament.getSeatsPerTable();
        if (request.getTableNo() > tableCount || request.getSeatNo() > seatsPerTable) {
            throw BizException.badRequest("桌号或座位号超出范围");
        }
        Long occupied = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId)
                .eq("status", "ACTIVE")
                .eq("table_no", request.getTableNo())
                .eq("seat_no", request.getSeatNo())
                .ne("id", entryId));
        if (occupied != null && occupied > 0) {
            throw BizException.badRequest("目标座位已被占用");
        }
        entry.setTableNo(request.getTableNo());
        entry.setSeatNo(request.getSeatNo());
        entryMapper.updateById(entry);
        eventLogService.log(tournamentId, "SEAT", entry.getNameSnapshot() + " 调整到 "
                + request.getTableNo() + " 桌 " + request.getSeatNo() + " 号位");
        timerService.publishSnapshot(tournamentId);
        return seating(tournamentId);
    }

    public List<SeatBalanceMoveVO> balanceSuggestions(Long tournamentId) {
        Tournament tournament = require(tournamentId);
        int tableCount = tournament.getTableCount() == null ? 1 : tournament.getTableCount();
        int seatsPerTable = tournament.getSeatsPerTable() == null ? 9 : tournament.getSeatsPerTable();
        List<TournamentEntry> active = activeEntries(tournamentId);
        Map<Integer, List<TournamentEntry>> byTable = new HashMap<Integer, List<TournamentEntry>>();
        for (int t = 1; t <= tableCount; t++) {
            byTable.put(t, new ArrayList<TournamentEntry>());
        }
        for (TournamentEntry entry : active) {
            if (entry.getTableNo() != null && entry.getTableNo() >= 1 && entry.getTableNo() <= tableCount) {
                byTable.get(entry.getTableNo()).add(entry);
            }
        }
        List<SeatBalanceMoveVO> moves = new ArrayList<SeatBalanceMoveVO>();
        int guard = active.size() * 2 + 2;
        while (guard-- > 0) {
            int maxTable = 1;
            int minTable = 1;
            for (int t = 2; t <= tableCount; t++) {
                if (byTable.get(t).size() > byTable.get(maxTable).size()) {
                    maxTable = t;
                }
                if (byTable.get(t).size() < byTable.get(minTable).size()) {
                    minTable = t;
                }
            }
            List<TournamentEntry> from = byTable.get(maxTable);
            List<TournamentEntry> to = byTable.get(minTable);
            if (from.size() - to.size() <= 1) {
                break;
            }
            TournamentEntry candidate = from.remove(from.size() - 1);
            int seat = firstFreeSeat(byTable.get(minTable), seatsPerTable);
            if (seat < 0) {
                from.add(candidate);
                break;
            }
            candidate.setTableNo(minTable);
            candidate.setSeatNo(seat);
            to.add(candidate);
            SeatBalanceMoveVO move = new SeatBalanceMoveVO();
            move.setEntryId(candidate.getId());
            move.setPlayerName(candidate.getNameSnapshot());
            move.setFromTable(maxTable);
            move.setToTable(minTable);
            move.setToSeat(seat);
            moves.add(move);
        }
        return moves;
    }

    @Transactional
    public SeatingVO applyBalance(Long tournamentId) {
        Tournament tournament = require(tournamentId);
        requireEditable(tournament);
        List<SeatBalanceMoveVO> moves = balanceSuggestions(tournamentId);
        // balanceSuggestions 只修改了内存中的临时对象，这里按建议落库
        for (SeatBalanceMoveVO move : moves) {
            TournamentEntry entry = entryMapper.selectById(move.getEntryId());
            if (entry == null || !"ACTIVE".equals(entry.getStatus())) {
                continue;
            }
            entry.setTableNo(move.getToTable());
            entry.setSeatNo(move.getToSeat());
            entryMapper.updateById(entry);
        }
        if (!moves.isEmpty()) {
            eventLogService.log(tournamentId, "SEAT", "已平衡座位：" + moves.size() + " 名选手移动");
            timerService.publishSnapshot(tournamentId);
        }
        return seating(tournamentId);
    }

    private int firstFreeSeat(List<TournamentEntry> tableEntries, int seatsPerTable) {
        boolean[] used = new boolean[seatsPerTable + 1];
        for (TournamentEntry entry : tableEntries) {
            if (entry.getSeatNo() != null && entry.getSeatNo() >= 1 && entry.getSeatNo() <= seatsPerTable) {
                used[entry.getSeatNo()] = true;
            }
        }
        for (int seat = 1; seat <= seatsPerTable; seat++) {
            if (!used[seat]) {
                return seat;
            }
        }
        return -1;
    }

    private void fillSeat(SeatVO seat, TournamentEntry entry) {
        seat.setEntryId(entry.getId());
        seat.setPlayerId(entry.getPlayerId());
        seat.setPlayerName(entry.getNameSnapshot());
        seat.setChips(entry.getChips());
        seat.setBountyCents(entry.getBountyCents());
        seat.setStatus(entry.getStatus());
        if (entry.getTableNo() != null) {
            seat.setTableNo(entry.getTableNo());
        }
        if (entry.getSeatNo() != null) {
            seat.setSeatNo(entry.getSeatNo());
        }
    }

    private List<TournamentEntry> activeEntries(Long tournamentId) {
        return entryMapper.selectList(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId)
                .eq("status", "ACTIVE")
                .orderByAsc("id"));
    }

    private void requireEditable(Tournament tournament) {
        if ("FINISHED".equals(tournament.getStatus()) || "CANCELLED".equals(tournament.getStatus())) {
            throw BizException.badRequest("赛事已结束，不能调整座位");
        }
    }

    private Tournament require(Long tournamentId) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        return tournament;
    }
}
