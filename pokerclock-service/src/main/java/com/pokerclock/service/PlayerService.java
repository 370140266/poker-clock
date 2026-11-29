package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.PlayerSaveRequest;
import com.pokerclock.model.entity.Player;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.PlayerVO;
import com.pokerclock.service.mapper.PlayerMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PlayerService {

    private final PlayerMapper playerMapper;
    private final TournamentEntryMapper entryMapper;
    private final StatsService statsService;

    public PlayerService(PlayerMapper playerMapper, TournamentEntryMapper entryMapper, StatsService statsService) {
        this.playerMapper = playerMapper;
        this.entryMapper = entryMapper;
        this.statsService = statsService;
    }

    public List<PlayerVO> list(String keyword, Integer year) {
        return statsService.listPlayersWithStats(keyword, year);
    }

    public Player get(Long id) {
        Player player = playerMapper.selectById(id);
        if (player == null) {
            throw BizException.notFound("玩家不存在");
        }
        return player;
    }

    @Transactional
    public Player create(PlayerSaveRequest request) {
        String name = request.getName().trim();
        checkDuplicate(name, null);
        Player player = new Player();
        player.setName(name);
        player.setPhone(trimToNull(request.getPhone()));
        player.setNote(trimToNull(request.getNote()));
        playerMapper.insert(player);
        return player;
    }

    @Transactional
    public Player update(Long id, PlayerSaveRequest request) {
        Player player = get(id);
        String name = request.getName().trim();
        checkDuplicate(name, id);
        player.setName(name);
        player.setPhone(trimToNull(request.getPhone()));
        player.setNote(trimToNull(request.getNote()));
        playerMapper.updateById(player);
        return player;
    }

    @Transactional
    public void delete(Long id) {
        get(id);
        Long count = entryMapper.selectCount(new QueryWrapper<TournamentEntry>().eq("player_id", id));
        if (count != null && count > 0) {
            throw BizException.badRequest("该玩家已有参赛记录，不能删除");
        }
        playerMapper.deleteById(id);
    }

    private void checkDuplicate(String name, Long excludeId) {
        QueryWrapper<Player> wrapper = new QueryWrapper<Player>().eq("name", name);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        Long count = playerMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw BizException.conflict("已存在同名玩家：" + name);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
