package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.model.entity.EventLog;
import com.pokerclock.model.vo.EventItemVO;
import com.pokerclock.service.mapper.EventLogMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class EventLogService {

    private final EventLogMapper eventLogMapper;

    public EventLogService(EventLogMapper eventLogMapper) {
        this.eventLogMapper = eventLogMapper;
    }

    public void log(Long tournamentId, String type, String message) {
        EventLog log = new EventLog();
        log.setTournamentId(tournamentId);
        log.setType(type);
        log.setMessage(message);
        eventLogMapper.insert(log);
    }

    public List<EventItemVO> recent(Long tournamentId, int limit) {
        int safeLimit = Math.max(1, Math.min(50, limit));
        List<EventLog> list = eventLogMapper.selectList(new QueryWrapper<EventLog>()
                .eq("tournament_id", tournamentId)
                .orderByDesc("id")
                .last("LIMIT " + safeLimit));
        List<EventItemVO> result = new ArrayList<EventItemVO>();
        for (EventLog log : list) {
            EventItemVO item = new EventItemVO();
            item.setType(log.getType());
            item.setMessage(log.getMessage());
            item.setCreatedAt(log.getCreatedAt());
            result.add(item);
        }
        return result;
    }
}
