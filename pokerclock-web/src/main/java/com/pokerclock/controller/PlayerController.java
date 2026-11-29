package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.model.dto.PlayerSaveRequest;
import com.pokerclock.model.entity.Player;
import com.pokerclock.model.vo.PlayerHistoryRowVO;
import com.pokerclock.model.vo.PlayerVO;
import com.pokerclock.service.PlayerService;
import com.pokerclock.service.StatsService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@RestController
@RequestMapping("/api/players")
public class PlayerController {

    private final PlayerService playerService;
    private final StatsService statsService;

    public PlayerController(PlayerService playerService, StatsService statsService) {
        this.playerService = playerService;
        this.statsService = statsService;
    }

    @GetMapping
    public R<List<PlayerVO>> list(@RequestParam(value = "keyword", required = false) String keyword,
                                  @RequestParam(value = "year", required = false) Integer year) {
        return R.ok(playerService.list(keyword, year));
    }

    @GetMapping("/{id}")
    public R<Player> get(@PathVariable Long id) {
        return R.ok(playerService.get(id));
    }

    @GetMapping("/{id}/history")
    public R<List<PlayerHistoryRowVO>> history(@PathVariable Long id,
                                               @RequestParam(value = "year", required = false) Integer year) {
        playerService.get(id);
        return R.ok(statsService.playerHistory(id, year));
    }

    @PostMapping
    public R<Player> create(@Valid @RequestBody PlayerSaveRequest request) {
        return R.ok(playerService.create(request));
    }

    @PutMapping("/{id}")
    public R<Player> update(@PathVariable Long id, @Valid @RequestBody PlayerSaveRequest request) {
        return R.ok(playerService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        playerService.delete(id);
        return R.ok();
    }
}
