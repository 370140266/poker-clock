package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.model.entity.BlindLevel;
import com.pokerclock.model.entity.BlindStructure;
import com.pokerclock.model.entity.PayoutTemplate;
import com.pokerclock.model.entity.PayoutTemplateItem;
import com.pokerclock.service.mapper.BlindLevelMapper;
import com.pokerclock.service.mapper.BlindStructureMapper;
import com.pokerclock.service.mapper.PayoutTemplateItemMapper;
import com.pokerclock.service.mapper.PayoutTemplateMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class SeedDataService {

    private static final Logger log = LoggerFactory.getLogger(SeedDataService.class);

    private final BlindStructureMapper structureMapper;
    private final BlindLevelMapper levelMapper;
    private final PayoutTemplateMapper templateMapper;
    private final PayoutTemplateItemMapper itemMapper;
    private final SettingsService settingsService;

    public SeedDataService(BlindStructureMapper structureMapper, BlindLevelMapper levelMapper,
                           PayoutTemplateMapper templateMapper, PayoutTemplateItemMapper itemMapper,
                           SettingsService settingsService) {
        this.structureMapper = structureMapper;
        this.levelMapper = levelMapper;
        this.templateMapper = templateMapper;
        this.itemMapper = itemMapper;
        this.settingsService = settingsService;
    }

    @Transactional
    public void ensureSeedData() {
        for (Map.Entry<String, String> entry : settingsService.defaults().entrySet()) {
            settingsService.putIfAbsent(entry.getKey(), entry.getValue());
        }
        Long builtinStructures = structureMapper.selectCount(
                new QueryWrapper<BlindStructure>().eq("builtin", true));
        if (builtinStructures == null || builtinStructures == 0) {
            seedStructures();
        }
        Long builtinTemplates = templateMapper.selectCount(
                new QueryWrapper<PayoutTemplate>().eq("builtin", true));
        if (builtinTemplates == null || builtinTemplates == 0) {
            seedPayoutTemplates();
        }
        log.info("PokerClock 默认数据检查完成");
    }

    private void seedStructures() {
        Long standard = createStructure("标准赛 · 20 分钟", "常规俱乐部赛事盲注结构，含 3 次休息");
        addLevel(standard, 1, 25, 50, 0, 1200, null, false);
        addLevel(standard, 2, 50, 100, 0, 1200, null, false);
        addLevel(standard, 3, 75, 150, 0, 1200, null, false);
        addLevel(standard, 4, 100, 200, 0, 1200, null, false);
        addLevel(standard, 5, 150, 300, 25, 1200, null, false);
        addLevel(standard, 6, 0, 0, 0, 600, "休息", true);
        addLevel(standard, 7, 200, 400, 50, 1200, null, false);
        addLevel(standard, 8, 300, 600, 75, 1200, null, false);
        addLevel(standard, 9, 400, 800, 100, 1200, null, false);
        addLevel(standard, 10, 600, 1200, 150, 1200, null, false);
        addLevel(standard, 11, 0, 0, 0, 600, "休息", true);
        addLevel(standard, 12, 800, 1600, 200, 1200, null, false);
        addLevel(standard, 13, 1000, 2000, 300, 1200, null, false);
        addLevel(standard, 14, 1500, 3000, 400, 1200, null, false);
        addLevel(standard, 15, 2000, 4000, 500, 1200, null, false);
        addLevel(standard, 16, 0, 0, 0, 600, "休息", true);
        addLevel(standard, 17, 3000, 6000, 800, 1200, null, false);
        addLevel(standard, 18, 4000, 8000, 1000, 1200, null, false);
        addLevel(standard, 19, 5000, 10000, 1500, 1200, null, false);
        addLevel(standard, 20, 7000, 14000, 2000, 1200, null, false);
        addLevel(standard, 21, 10000, 20000, 3000, 1200, null, false);

        Long turbo = createStructure("快速赛 · 10 分钟", "节奏紧凑，适合小型快速赛事");
        addLevel(turbo, 1, 25, 50, 0, 600, null, false);
        addLevel(turbo, 2, 50, 100, 0, 600, null, false);
        addLevel(turbo, 3, 75, 150, 0, 600, null, false);
        addLevel(turbo, 4, 100, 200, 0, 600, null, false);
        addLevel(turbo, 5, 150, 300, 25, 600, null, false);
        addLevel(turbo, 6, 0, 0, 0, 300, "休息", true);
        addLevel(turbo, 7, 200, 400, 50, 600, null, false);
        addLevel(turbo, 8, 300, 600, 75, 600, null, false);
        addLevel(turbo, 9, 500, 1000, 100, 600, null, false);
        addLevel(turbo, 10, 800, 1600, 200, 600, null, false);
        addLevel(turbo, 11, 0, 0, 0, 300, "休息", true);
        addLevel(turbo, 12, 1200, 2400, 300, 600, null, false);
        addLevel(turbo, 13, 2000, 4000, 500, 600, null, false);
        addLevel(turbo, 14, 3000, 6000, 800, 600, null, false);
        addLevel(turbo, 15, 5000, 10000, 1500, 600, null, false);

        Long deep = createStructure("深筹赛 · 30 分钟", "起始筹码更深，适合正式锦标赛");
        addLevel(deep, 1, 25, 50, 0, 1800, null, false);
        addLevel(deep, 2, 50, 100, 0, 1800, null, false);
        addLevel(deep, 3, 75, 150, 0, 1800, null, false);
        addLevel(deep, 4, 100, 200, 0, 1800, null, false);
        addLevel(deep, 5, 150, 300, 25, 1800, null, false);
        addLevel(deep, 6, 0, 0, 0, 600, "休息", true);
        addLevel(deep, 7, 200, 400, 50, 1800, null, false);
        addLevel(deep, 8, 300, 600, 75, 1800, null, false);
        addLevel(deep, 9, 400, 800, 100, 1800, null, false);
        addLevel(deep, 10, 600, 1200, 150, 1800, null, false);
        addLevel(deep, 11, 0, 0, 0, 600, "休息", true);
        addLevel(deep, 12, 800, 1600, 200, 1800, null, false);
        addLevel(deep, 13, 1000, 2000, 300, 1800, null, false);
        addLevel(deep, 14, 1500, 3000, 400, 1800, null, false);
        addLevel(deep, 15, 2000, 4000, 500, 1800, null, false);
        addLevel(deep, 16, 0, 0, 0, 600, "休息", true);
        addLevel(deep, 17, 3000, 6000, 800, 1800, null, false);
        addLevel(deep, 18, 4000, 8000, 1000, 1800, null, false);
        addLevel(deep, 19, 6000, 12000, 1500, 1800, null, false);
        addLevel(deep, 20, 8000, 16000, 2000, 1800, null, false);
        addLevel(deep, 21, 10000, 20000, 3000, 1800, null, false);
    }

    private void seedPayoutTemplates() {
        Long standard = createTemplate("标准奖励", "覆盖 2-20 人，名次递减的通用奖励结构");
        addRange(standard, 2, 2, 100);
        addRange(standard, 3, 3, 65, 35);
        addRange(standard, 4, 4, 50, 30, 20);
        addRange(standard, 5, 5, 45, 27, 18, 10);
        addRange(standard, 6, 6, 40, 25, 16, 10, 6, 3);
        addRange(standard, 7, 7, 38, 24, 15, 10, 6, 4, 3);
        addRange(standard, 8, 8, 35, 22, 15, 10, 7, 5, 4, 2);
        addRange(standard, 9, 9, 33, 21, 14, 10, 8, 6, 4, 2.5, 1.5);
        addRange(standard, 10, 12, 30, 20, 14, 10, 8, 6, 5, 3.5, 2, 1.5);
        addRange(standard, 13, 20, 28, 18, 13, 10, 8, 6, 5, 4, 3, 2, 1.5, 1.5);

        Long top = createTemplate("冠军优先", "冠军奖金更高，适合竞技型赛事");
        addRange(top, 2, 2, 100);
        addRange(top, 3, 3, 70, 30);
        addRange(top, 4, 4, 55, 27, 18);
        addRange(top, 5, 5, 50, 27, 14, 9);
        addRange(top, 6, 6, 48, 25, 14, 8, 5);
        addRange(top, 7, 7, 45, 24, 13, 8, 5, 3, 2);
        addRange(top, 8, 8, 42, 23, 13, 8, 6, 4, 2.5, 1.5);
        addRange(top, 9, 9, 40, 22, 13, 8, 6, 4, 3, 2.5, 1.5);
        addRange(top, 10, 12, 38, 21, 12, 8, 6, 4, 3.5, 3, 2.5, 2);
        addRange(top, 13, 20, 36, 21, 12, 8, 6, 4, 3, 2.5, 2, 2, 1.75, 1.75);

        Long flat = createTemplate("扁平奖励", "更多进钱圈，适合娱乐型赛事");
        addRange(flat, 2, 2, 100);
        addRange(flat, 3, 3, 60, 40);
        addRange(flat, 4, 4, 45, 30, 25);
        addRange(flat, 5, 5, 35, 25, 22, 18);
        addRange(flat, 6, 6, 30, 24, 19, 13, 8, 6);
        addRange(flat, 7, 7, 27, 21, 17, 13, 9, 7, 6);
        addRange(flat, 8, 8, 25, 19, 15, 12, 9, 8, 7, 5);
        addRange(flat, 9, 9, 23, 18, 14, 11, 9, 7, 6, 6, 6);
        addRange(flat, 10, 12, 22, 17, 14, 11, 9, 8, 6, 5, 4, 4);
        addRange(flat, 13, 20, 18, 15, 12, 10, 9, 8, 7, 6, 5, 4, 3, 3);
    }

    private Long createStructure(String name, String description) {
        BlindStructure structure = new BlindStructure();
        structure.setName(name);
        structure.setDescription(description);
        structure.setBuiltin(Boolean.TRUE);
        structure.setLevelCount(0);
        structureMapper.insert(structure);
        return structure.getId();
    }

    private void addLevel(Long structureId, int order, int smallBlind, int bigBlind, int ante,
                          int durationSeconds, String label, boolean isBreak) {
        BlindLevel level = new BlindLevel();
        level.setStructureId(structureId);
        level.setLevelOrder(order);
        level.setIsBreak(isBreak);
        level.setSmallBlind(smallBlind);
        level.setBigBlind(bigBlind);
        level.setAnte(ante);
        level.setDurationSeconds(durationSeconds);
        level.setLabel(label);
        levelMapper.insert(level);
        BlindStructure structure = structureMapper.selectById(structureId);
        structure.setLevelCount(order);
        structureMapper.updateById(structure);
    }

    private Long createTemplate(String name, String description) {
        PayoutTemplate template = new PayoutTemplate();
        template.setName(name);
        template.setDescription(description);
        template.setBuiltin(Boolean.TRUE);
        templateMapper.insert(template);
        return template.getId();
    }

    private void addRange(Long templateId, int playerMin, int playerMax, double... percentages) {
        int rank = 1;
        for (double percentage : percentages) {
            PayoutTemplateItem item = new PayoutTemplateItem();
            item.setTemplateId(templateId);
            item.setPlayerMin(playerMin);
            item.setPlayerMax(playerMax);
            item.setRankNo(rank++);
            item.setPercentage(BigDecimal.valueOf(percentage));
            itemMapper.insert(item);
        }
    }
}
