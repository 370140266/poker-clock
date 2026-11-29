package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.vo.LeaderboardRowVO;
import com.pokerclock.model.vo.PlayerHistoryRowVO;
import com.pokerclock.model.vo.StatsOverviewVO;
import com.pokerclock.service.StatsService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/overview")
    public R<StatsOverviewVO> overview(@RequestParam(value = "year", required = false) Integer year) {
        return R.ok(statsService.overview(year));
    }

    @GetMapping("/leaderboard")
    public R<List<LeaderboardRowVO>> leaderboard(@RequestParam(value = "year", required = false) Integer year) {
        return R.ok(statsService.leaderboard(year));
    }

    @GetMapping("/leaderboard/export")
    public ResponseEntity<byte[]> exportLeaderboard(
            @RequestParam(value = "year", required = false) Integer year) {
        byte[] data = statsService.leaderboardCsv(year).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"leaderboard.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(data);
    }

    @GetMapping("/players/{id}/history")
    public R<List<PlayerHistoryRowVO>> playerHistory(@PathVariable Long id,
                                                     @RequestParam(value = "year", required = false) Integer year) {
        return R.ok(statsService.playerHistory(id, year));
    }
}
