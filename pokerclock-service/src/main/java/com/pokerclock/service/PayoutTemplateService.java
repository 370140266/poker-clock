package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.PayoutItemDto;
import com.pokerclock.model.dto.PayoutTemplateSaveRequest;
import com.pokerclock.model.entity.PayoutTemplate;
import com.pokerclock.model.entity.PayoutTemplateItem;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.vo.PayoutTemplateVO;
import com.pokerclock.service.mapper.PayoutTemplateItemMapper;
import com.pokerclock.service.mapper.PayoutTemplateMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class PayoutTemplateService {

    private final PayoutTemplateMapper templateMapper;
    private final PayoutTemplateItemMapper itemMapper;
    private final TournamentMapper tournamentMapper;

    public PayoutTemplateService(PayoutTemplateMapper templateMapper, PayoutTemplateItemMapper itemMapper,
                                 TournamentMapper tournamentMapper) {
        this.templateMapper = templateMapper;
        this.itemMapper = itemMapper;
        this.tournamentMapper = tournamentMapper;
    }

    public List<PayoutTemplateVO> list() {
        List<PayoutTemplate> templates = templateMapper.selectList(
                new QueryWrapper<PayoutTemplate>().orderByDesc("builtin").orderByAsc("id"));
        List<PayoutTemplateVO> result = new ArrayList<PayoutTemplateVO>();
        for (PayoutTemplate template : templates) {
            result.add(get(template.getId()));
        }
        return result;
    }

    public PayoutTemplateVO get(Long id) {
        PayoutTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw BizException.notFound("奖励模板不存在");
        }
        PayoutTemplateVO vo = new PayoutTemplateVO();
        vo.setTemplate(template);
        vo.setItems(itemMapper.selectList(new QueryWrapper<PayoutTemplateItem>()
                .eq("template_id", id).orderByAsc("player_min").orderByAsc("rank_no")));
        return vo;
    }

    public List<PayoutTemplateItem> itemsOf(Long templateId) {
        if (templateId == null) {
            return Collections.emptyList();
        }
        return itemMapper.selectList(new QueryWrapper<PayoutTemplateItem>()
                .eq("template_id", templateId).orderByAsc("player_min").orderByAsc("rank_no"));
    }

    @Transactional
    public PayoutTemplateVO create(PayoutTemplateSaveRequest request) {
        validate(request.getItems());
        PayoutTemplate template = new PayoutTemplate();
        template.setName(request.getName().trim());
        template.setDescription(request.getDescription());
        template.setBuiltin(Boolean.FALSE);
        templateMapper.insert(template);
        insertItems(template.getId(), request.getItems());
        return get(template.getId());
    }

    @Transactional
    public PayoutTemplateVO update(Long id, PayoutTemplateSaveRequest request) {
        PayoutTemplate template = require(id);
        if (Boolean.TRUE.equals(template.getBuiltin())) {
            throw BizException.badRequest("内置模板不可修改，请先克隆");
        }
        validate(request.getItems());
        template.setName(request.getName().trim());
        template.setDescription(request.getDescription());
        templateMapper.updateById(template);
        itemMapper.delete(new QueryWrapper<PayoutTemplateItem>().eq("template_id", id));
        insertItems(id, request.getItems());
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        PayoutTemplate template = require(id);
        if (Boolean.TRUE.equals(template.getBuiltin())) {
            throw BizException.badRequest("内置模板不可删除");
        }
        Long used = tournamentMapper.selectCount(new QueryWrapper<Tournament>().eq("payout_template_id", id));
        if (used != null && used > 0) {
            throw BizException.conflict("该模板已被赛事使用，无法删除");
        }
        templateMapper.deleteById(id);
    }

    @Transactional
    public PayoutTemplateVO clone(Long id) {
        PayoutTemplate source = require(id);
        PayoutTemplate copy = new PayoutTemplate();
        copy.setName(source.getName() + " 副本");
        copy.setDescription(source.getDescription());
        copy.setBuiltin(Boolean.FALSE);
        templateMapper.insert(copy);
        List<PayoutTemplateItem> items = itemMapper.selectList(new QueryWrapper<PayoutTemplateItem>()
                .eq("template_id", id).orderByAsc("player_min").orderByAsc("rank_no"));
        for (PayoutTemplateItem item : items) {
            PayoutTemplateItem clone = new PayoutTemplateItem();
            clone.setTemplateId(copy.getId());
            clone.setPlayerMin(item.getPlayerMin());
            clone.setPlayerMax(item.getPlayerMax());
            clone.setRankNo(item.getRankNo());
            clone.setPercentage(item.getPercentage());
            itemMapper.insert(clone);
        }
        return get(copy.getId());
    }

    private void insertItems(Long templateId, List<PayoutItemDto> items) {
        for (PayoutItemDto dto : items) {
            PayoutTemplateItem item = new PayoutTemplateItem();
            item.setTemplateId(templateId);
            item.setPlayerMin(dto.getPlayerMin());
            item.setPlayerMax(dto.getPlayerMax());
            item.setRankNo(dto.getRankNo());
            item.setPercentage(dto.getPercentage());
            itemMapper.insert(item);
        }
    }

    private void validate(List<PayoutItemDto> items) {
        if (items == null || items.isEmpty()) {
            throw BizException.badRequest("至少需要一条奖励配置");
        }
        // 按人数区间分组校验
        List<String> ranges = new ArrayList<String>();
        for (PayoutItemDto dto : items) {
            if (dto.getPlayerMin() == null || dto.getPlayerMax() == null || dto.getRankNo() == null
                    || dto.getPercentage() == null) {
                throw BizException.badRequest("奖励配置不完整");
            }
            if (dto.getPlayerMin() < 2) {
                throw BizException.badRequest("最少人数至少为 2");
            }
            if (dto.getPlayerMax() < dto.getPlayerMin()) {
                throw BizException.badRequest("人数区间上限不能小于下限");
            }
            if (dto.getRankNo() < 1 || dto.getRankNo() > dto.getPlayerMin()) {
                throw BizException.badRequest("人数区间 " + dto.getPlayerMin() + "-" + dto.getPlayerMax()
                        + " 名次 " + dto.getRankNo() + " 超过最少人数，无法保证每个名次都有玩家");
            }
            if (dto.getPercentage().compareTo(BigDecimal.ZERO) <= 0) {
                throw BizException.badRequest("奖励比例必须大于 0");
            }
            String key = dto.getPlayerMin() + "-" + dto.getPlayerMax();
            if (!ranges.contains(key)) {
                ranges.add(key);
            }
        }
        // 区间不能重叠
        Collections.sort(ranges, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return Integer.valueOf(a.split("-")[0]).compareTo(Integer.valueOf(b.split("-")[0]));
            }
        });
        for (int i = 1; i < ranges.size(); i++) {
            int prevMax = Integer.parseInt(ranges.get(i - 1).split("-")[1]);
            int currentMin = Integer.parseInt(ranges.get(i).split("-")[0]);
            if (currentMin <= prevMax) {
                throw BizException.badRequest("人数区间重叠: " + ranges.get(i - 1) + " 与 " + ranges.get(i));
            }
        }
        for (String range : ranges) {
            BigDecimal sum = BigDecimal.ZERO;
            Set<Integer> ranks = new HashSet<Integer>();
            for (PayoutItemDto dto : items) {
                if (range.equals(dto.getPlayerMin() + "-" + dto.getPlayerMax())) {
                    if (!ranks.add(dto.getRankNo())) {
                        throw BizException.badRequest("人数区间 " + range + " 名次 " + dto.getRankNo() + " 重复");
                    }
                    sum = sum.add(dto.getPercentage());
                }
            }
            if (sum.subtract(BigDecimal.valueOf(100)).abs().compareTo(BigDecimal.valueOf(0.01)) > 0) {
                throw BizException.badRequest("人数区间 " + range + " 的奖励比例合计必须为 100%，当前为 "
                        + sum.stripTrailingZeros().toPlainString() + "%");
            }
        }
    }

    private PayoutTemplate require(Long id) {
        PayoutTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw BizException.notFound("奖励模板不存在");
        }
        return template;
    }
}
