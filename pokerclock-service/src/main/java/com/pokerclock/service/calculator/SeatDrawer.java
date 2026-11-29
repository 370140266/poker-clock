package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.entity.TournamentEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class SeatDrawer {

    public static class Assignment {
        private final Long entryId;
        private final int tableNo;
        private final int seatNo;

        public Assignment(Long entryId, int tableNo, int seatNo) {
            this.entryId = entryId;
            this.tableNo = tableNo;
            this.seatNo = seatNo;
        }

        public Long getEntryId() {
            return entryId;
        }

        public int getTableNo() {
            return tableNo;
        }

        public int getSeatNo() {
            return seatNo;
        }
    }

    public static class BalanceMove {
        private final Long entryId;
        private final int fromTable;
        private final int toTable;

        public BalanceMove(Long entryId, int fromTable, int toTable) {
            this.entryId = entryId;
            this.fromTable = fromTable;
            this.toTable = toTable;
        }

        public Long getEntryId() {
            return entryId;
        }

        public int getFromTable() {
            return fromTable;
        }

        public int getToTable() {
            return toTable;
        }
    }

    public List<Assignment> draw(List<TournamentEntry> activeEntries, int tableCount, int seatsPerTable, Random random) {
        if (tableCount < 1 || seatsPerTable < 2) {
            throw BizException.badRequest("桌数或座位数不合法");
        }
        if (activeEntries.size() > tableCount * seatsPerTable) {
            throw BizException.badRequest("座位不足：需要 " + activeEntries.size() + " 个座位，当前只有 "
                    + (tableCount * seatsPerTable) + " 个");
        }
        List<TournamentEntry> shuffled = new ArrayList<TournamentEntry>(activeEntries);
        Collections.shuffle(shuffled, random);
        List<Assignment> assignments = new ArrayList<Assignment>();
        for (int i = 0; i < shuffled.size(); i++) {
            int tableNo = i % tableCount + 1;
            int seatNo = i / tableCount + 1;
            assignments.add(new Assignment(shuffled.get(i).getId(), tableNo, seatNo));
        }
        return assignments;
    }

    public List<BalanceMove> suggestions(List<TournamentEntry> activeEntries, int tableCount) {
        List<BalanceMove> moves = new ArrayList<BalanceMove>();
        Map<Integer, List<TournamentEntry>> byTable = new HashMap<Integer, List<TournamentEntry>>();
        for (int t = 1; t <= tableCount; t++) {
            byTable.put(t, new ArrayList<TournamentEntry>());
        }
        for (TournamentEntry entry : activeEntries) {
            if (entry.getTableNo() != null && entry.getTableNo() >= 1 && entry.getTableNo() <= tableCount) {
                byTable.get(entry.getTableNo()).add(entry);
            }
        }
        for (int guard = 0; guard < activeEntries.size(); guard++) {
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
            if (byTable.get(maxTable).size() - byTable.get(minTable).size() <= 1) {
                break;
            }
            List<TournamentEntry> from = byTable.get(maxTable);
            TournamentEntry candidate = from.remove(from.size() - 1);
            byTable.get(minTable).add(candidate);
            moves.add(new BalanceMove(candidate.getId(), maxTable, minTable));
        }
        return moves;
    }
}
