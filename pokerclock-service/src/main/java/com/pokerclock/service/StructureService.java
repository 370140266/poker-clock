package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.BlindLevelItem;
import com.pokerclock.model.dto.BlindStructureSaveRequest;
import com.pokerclock.model.entity.BlindLevel;
import com.pokerclock.model.entity.BlindStructure;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.vo.BlindStructureVO;
import com.pokerclock.service.mapper.BlindLevelMapper;
import com.pokerclock.service.mapper.BlindStructureMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class StructureService {

    private final BlindStructureMapper structureMapper;
    private final BlindLevelMapper levelMapper;
    private final TournamentMapper tournamentMapper;

    public StructureService(BlindStructureMapper structureMapper, BlindLevelMapper levelMapper,
                            TournamentMapper tournamentMapper) {
        this.structureMapper = structureMapper;
        this.levelMapper = levelMapper;
        this.tournamentMapper = tournamentMapper;
    }

    public List<BlindStructureVO> list() {
        List<BlindStructure> structures = structureMapper.selectList(
                new QueryWrapper<BlindStructure>().orderByDesc("builtin").orderByAsc("id"));
        List<BlindStructureVO> result = new ArrayList<BlindStructureVO>();
        for (BlindStructure structure : structures) {
            result.add(get(structure.getId()));
        }
        return result;
    }

    public BlindStructureVO get(Long id) {
        BlindStructure structure = structureMapper.selectById(id);
        if (structure == null) {
            throw BizException.notFound("盲注模板不存在");
        }
        BlindStructureVO vo = new BlindStructureVO();
        vo.setStructure(structure);
        vo.setLevels(levelMapper.selectList(new QueryWrapper<BlindLevel>()
                .eq("structure_id", id).orderByAsc("level_order").orderByAsc("id")));
        return vo;
    }

    @Transactional
    public BlindStructureVO create(BlindStructureSaveRequest request) {
        BlindStructure structure = new BlindStructure();
        structure.setName(request.getName().trim());
        structure.setDescription(request.getDescription());
        structure.setBuiltin(Boolean.FALSE);
        structure.setLevelCount(request.getLevels().size());
        structureMapper.insert(structure);
        insertLevels(structure.getId(), request.getLevels());
        return get(structure.getId());
    }

    @Transactional
    public BlindStructureVO update(Long id, BlindStructureSaveRequest request) {
        BlindStructure structure = require(id);
        if (Boolean.TRUE.equals(structure.getBuiltin())) {
            throw BizException.badRequest("内置模板不可修改，请先克隆");
        }
        structure.setName(request.getName().trim());
        structure.setDescription(request.getDescription());
        structure.setLevelCount(request.getLevels().size());
        structureMapper.updateById(structure);
        levelMapper.delete(new QueryWrapper<BlindLevel>().eq("structure_id", id));
        insertLevels(id, request.getLevels());
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        BlindStructure structure = require(id);
        if (Boolean.TRUE.equals(structure.getBuiltin())) {
            throw BizException.badRequest("内置模板不可删除");
        }
        Long used = tournamentMapper.selectCount(new QueryWrapper<Tournament>().eq("structure_id", id));
        if (used != null && used > 0) {
            throw BizException.conflict("该模板已被赛事使用，无法删除");
        }
        structureMapper.deleteById(id);
    }

    @Transactional
    public BlindStructureVO clone(Long id) {
        BlindStructure source = require(id);
        BlindStructure copy = new BlindStructure();
        copy.setName(source.getName() + " 副本");
        copy.setDescription(source.getDescription());
        copy.setBuiltin(Boolean.FALSE);
        copy.setLevelCount(source.getLevelCount());
        structureMapper.insert(copy);
        List<BlindLevel> levels = levelMapper.selectList(new QueryWrapper<BlindLevel>()
                .eq("structure_id", id).orderByAsc("level_order").orderByAsc("id"));
        for (BlindLevel level : levels) {
            BlindLevel clone = new BlindLevel();
            clone.setStructureId(copy.getId());
            clone.setLevelOrder(level.getLevelOrder());
            clone.setIsBreak(level.getIsBreak());
            clone.setSmallBlind(level.getSmallBlind());
            clone.setBigBlind(level.getBigBlind());
            clone.setAnte(level.getAnte());
            clone.setDurationSeconds(level.getDurationSeconds());
            clone.setLabel(level.getLabel());
            levelMapper.insert(clone);
        }
        return get(copy.getId());
    }

    private void insertLevels(Long structureId, List<BlindLevelItem> items) {
        if (items == null || items.isEmpty()) {
            throw BizException.badRequest("至少需要一个盲注级别");
        }
        int order = 1;
        for (BlindLevelItem item : items) {
            if (item.getDurationSeconds() == null || item.getDurationSeconds() < 1) {
                throw BizException.badRequest("第 " + order + " 个级别时长至少 1 秒");
            }
            boolean isBreak = Boolean.TRUE.equals(item.getIsBreak());
            BlindLevel level = new BlindLevel();
            level.setStructureId(structureId);
            level.setLevelOrder(order++);
            level.setIsBreak(isBreak);
            level.setSmallBlind(isBreak ? 0 : safe(item.getSmallBlind()));
            level.setBigBlind(isBreak ? 0 : safe(item.getBigBlind()));
            level.setAnte(isBreak ? 0 : safe(item.getAnte()));
            level.setDurationSeconds(item.getDurationSeconds());
            level.setLabel(item.getLabel());
            levelMapper.insert(level);
        }
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private BlindStructure require(Long id) {
        BlindStructure structure = structureMapper.selectById(id);
        if (structure == null) {
            throw BizException.notFound("盲注模板不存在");
        }
        return structure;
    }
}
