package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.EntryCreateRequest;
import com.pokerclock.model.dto.RegistrationDecisionRequest;
import com.pokerclock.model.dto.SelfRegistrationRequest;
import com.pokerclock.model.entity.RegistrationRequest;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.model.vo.EntryVO;
import com.pokerclock.model.vo.PublicRegistrationInfoVO;
import com.pokerclock.model.vo.PublicRegistrationResultVO;
import com.pokerclock.model.vo.RegistrationRequestVO;
import com.pokerclock.service.mapper.RegistrationRequestMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class SelfRegistrationService {

    private static final int MAX_SUBMISSIONS_PER_WINDOW = 5;
    private static final long SUBMISSION_WINDOW_MS = 10 * 60 * 1000L;

    private final RegistrationRequestMapper registrationMapper;
    private final TournamentMapper tournamentMapper;
    private final TournamentEntryMapper entryMapper;
    private final EntryService entryService;
    private final EventLogService eventLogService;
    private final PublicRateLimiter publicRateLimiter;

    public SelfRegistrationService(RegistrationRequestMapper registrationMapper,
                                   TournamentMapper tournamentMapper,
                                   TournamentEntryMapper entryMapper,
                                   EntryService entryService,
                                   EventLogService eventLogService,
                                   PublicRateLimiter publicRateLimiter) {
        this.registrationMapper = registrationMapper;
        this.tournamentMapper = tournamentMapper;
        this.entryMapper = entryMapper;
        this.entryService = entryService;
        this.eventLogService = eventLogService;
        this.publicRateLimiter = publicRateLimiter;
    }

    public PublicRegistrationInfoVO info(Long tournamentId) {
        Tournament tournament = requireTournament(tournamentId);
        String reason = entryService.registrationBlockReason(tournamentId);
        PublicRegistrationInfoVO vo = new PublicRegistrationInfoVO();
        vo.setId(tournament.getId());
        vo.setName(tournament.getName());
        vo.setStatus(tournament.getStatus());
        vo.setBuyInCents(tournament.getBuyInCents());
        vo.setFeeCents(tournament.getFeeCents());
        vo.setBountyCents(tournament.getBountyCents());
        vo.setStartingStack(tournament.getStartingStack());
        vo.setCurrencySymbol(tournament.getCurrencySymbol());
        vo.setLateEntryUntilLevel(tournament.getLateEntryUntilLevel());
        Long entries = entryMapper.selectCount(new QueryWrapper<TournamentEntry>()
                .eq("tournament_id", tournamentId));
        vo.setEntriesTotal(entries == null ? 0 : entries.intValue());
        vo.setRegistrationOpen(reason == null);
        vo.setClosedReason(reason);
        return vo;
    }

    @Transactional
    public PublicRegistrationResultVO submit(Long tournamentId, SelfRegistrationRequest request, String clientIp) {
        requireTournament(tournamentId);
        String reason = entryService.registrationBlockReason(tournamentId);
        if (reason != null) {
            throw BizException.badRequest(reason);
        }
        publicRateLimiter.check("self-register:" + clientIp + ":" + tournamentId,
                MAX_SUBMISSIONS_PER_WINDOW, SUBMISSION_WINDOW_MS);

        String name = trimToEmpty(request.getName());
        String phone = trimToEmpty(request.getPhone());
        String note = trimToNull(request.getNote());
        if (name.isEmpty()) {
            throw BizException.badRequest("请输入姓名");
        }
        if (phone.isEmpty()) {
            throw BizException.badRequest("请输入联系电话");
        }

        Long samePhone = registrationMapper.selectCount(new QueryWrapper<RegistrationRequest>()
                .eq("tournament_id", tournamentId)
                .eq("status", "PENDING")
                .eq("phone", phone));
        if (samePhone != null && samePhone > 0) {
            throw BizException.conflict("该电话已经提交过报名申请，请等待管理员审核");
        }
        Long sameName = registrationMapper.selectCount(new QueryWrapper<RegistrationRequest>()
                .eq("tournament_id", tournamentId)
                .eq("status", "PENDING")
                .eq("name", name));
        if (sameName != null && sameName > 0) {
            throw BizException.conflict("该姓名已经提交过报名申请，请等待管理员审核");
        }

        RegistrationRequest entity = new RegistrationRequest();
        entity.setTournamentId(tournamentId);
        entity.setName(name);
        entity.setPhone(phone);
        entity.setNote(note);
        entity.setStatus("PENDING");
        entity.setCreatedAt(System.currentTimeMillis());
        registrationMapper.insert(entity);

        PublicRegistrationResultVO result = new PublicRegistrationResultVO();
        result.setId(entity.getId());
        result.setStatus(entity.getStatus());
        result.setMessage("报名申请已提交，请等待管理员审核");
        return result;
    }

    public List<RegistrationRequestVO> list(Long tournamentId, String status) {
        requireTournament(tournamentId);
        QueryWrapper<RegistrationRequest> wrapper = new QueryWrapper<RegistrationRequest>()
                .eq("tournament_id", tournamentId)
                .orderByDesc("id");
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq("status", status.trim().toUpperCase());
        }
        List<RegistrationRequest> list = registrationMapper.selectList(wrapper);
        List<RegistrationRequestVO> result = new ArrayList<RegistrationRequestVO>();
        for (RegistrationRequest item : list) {
            result.add(toVO(item));
        }
        return result;
    }

    @Transactional
    public RegistrationRequestVO approve(Long tournamentId, Long requestId, RegistrationDecisionRequest decision) {
        RegistrationRequest request = requirePending(tournamentId, requestId);
        EntryCreateRequest entryRequest = new EntryCreateRequest();
        entryRequest.setName(request.getName());
        entryRequest.setPhone(request.getPhone());
        entryRequest.setPaid(decision != null && Boolean.TRUE.equals(decision.getPaid()));
        entryRequest.setNote(joinNote(request.getNote(), decision == null ? null : decision.getNote()));
        EntryVO entry = entryService.register(tournamentId, entryRequest);

        RegistrationRequest refreshed = registrationMapper.selectById(requestId);
        refreshed.setStatus("APPROVED");
        refreshed.setEntryId(entry == null ? null : entry.getId());
        refreshed.setDecisionNote(decision == null ? null : trimToNull(decision.getNote()));
        refreshed.setDecidedAt(System.currentTimeMillis());
        registrationMapper.updateById(refreshed);
        eventLogService.log(tournamentId, "ENTRY", "自助报名审核通过：" + refreshed.getName());
        return toVO(refreshed);
    }

    @Transactional
    public RegistrationRequestVO reject(Long tournamentId, Long requestId, RegistrationDecisionRequest decision) {
        RegistrationRequest request = requirePending(tournamentId, requestId);
        request.setStatus("REJECTED");
        request.setDecisionNote(decision == null ? null : trimToNull(decision.getNote()));
        request.setDecidedAt(System.currentTimeMillis());
        registrationMapper.updateById(request);
        eventLogService.log(tournamentId, "ENTRY", "自助报名未通过：" + request.getName());
        return toVO(request);
    }

    private RegistrationRequest requirePending(Long tournamentId, Long requestId) {
        requireTournament(tournamentId);
        RegistrationRequest request = registrationMapper.selectById(requestId);
        if (request == null || !tournamentId.equals(request.getTournamentId())) {
            throw BizException.notFound("报名申请不存在");
        }
        if (!"PENDING".equals(request.getStatus())) {
            throw BizException.conflict("该报名申请已处理");
        }
        return request;
    }

    private RegistrationRequestVO toVO(RegistrationRequest entity) {
        RegistrationRequestVO vo = new RegistrationRequestVO();
        vo.setId(entity.getId());
        vo.setTournamentId(entity.getTournamentId());
        vo.setName(entity.getName());
        vo.setPhone(entity.getPhone());
        vo.setNote(entity.getNote());
        vo.setStatus(entity.getStatus());
        vo.setEntryId(entity.getEntryId());
        vo.setDecisionNote(entity.getDecisionNote());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setDecidedAt(entity.getDecidedAt());
        return vo;
    }

    private Tournament requireTournament(Long tournamentId) {
        Tournament tournament = tournamentMapper.selectById(tournamentId);
        if (tournament == null) {
            throw BizException.notFound("赛事不存在");
        }
        return tournament;
    }

    private String joinNote(String playerNote, String decisionNote) {
        String a = trimToNull(playerNote);
        String b = trimToNull(decisionNote);
        if (a == null) return b;
        if (b == null) return a;
        return a + "；审核备注：" + b;
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
