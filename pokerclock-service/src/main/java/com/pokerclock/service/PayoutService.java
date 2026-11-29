package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.entity.PayoutTemplateItem;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.PayoutProjectionVO;
import com.pokerclock.model.vo.PayoutRowVO;
import com.pokerclock.service.calculator.PayoutCalculator;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class PayoutService {

    private final TournamentMapper tournamentMapper;
    private final TournamentEntryMapper entryMapper;
    private final PayoutTemplateService payoutTemplateService;
    private final LedgerService ledgerService;
    private final PayoutCalculator payoutCalculator = new PayoutCalculator();

    public PayoutService(TournamentMapper tournamentMapper, TournamentEntryMapper entryMapper,
                         PayoutTemplateService payoutTemplateService, LedgerService ledgerService) {
        this.tournamentMapper = tournamentMapper;
        this.entryMapper = entryMapper;
        this.payoutTemplateService = payoutTemplateService;
        this.ledgerService = ledgerService;
    }

    public PayoutProjectionVO projection(Long tournamentId) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        return projection(tournament);
    }

    public PayoutProjectionVO projection(Tournament tournament) {
        int entries = rankedEntryCount(tournament.getId());
        LedgerService.Pools pools = ledgerService.pools(tournament.getId());
        List<PayoutTemplateItem> items = payoutTemplateService.itemsOf(tournament.getPayoutTemplateId());
        PayoutProjectionVO projection = payoutCalculator.calculate(entries, pools.getPrizePoolCents(),
                tournament.getPayoutTemplateId(), items);
        if (projection.getRows().isEmpty() && entries >= 2 && pools.getPrizePoolCents() > 0
                && (items == null || items.isEmpty())) {
            PayoutRowVO row = new PayoutRowVO();
            row.setRank(1);
            row.setPercentage(BigDecimal.valueOf(100));
            row.setAmountCents(pools.getPrizePoolCents());
            projection.getRows().add(row);
            projection.setPaidPlaces(1);
        }
        return projection;
    }

    public int rankedEntryCount(Long tournamentId) {
        Long count = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId)
                .ne("status", "REENTERED"));
        return count == null ? 0 : count.intValue();
    }

    public int totalEntryCount(Long tournamentId) {
        Long count = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId));
        return count == null ? 0 : count.intValue();
    }
}
