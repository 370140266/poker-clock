package com.pokerclock.service;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.EliminateRequest;
import com.pokerclock.model.entity.Knockout;
import com.pokerclock.model.entity.Tournament;
import com.pokerclock.model.entity.TournamentEntry;
import com.pokerclock.service.mapper.KnockoutMapper;
import com.pokerclock.service.mapper.PlayerMapper;
import com.pokerclock.service.mapper.TournamentEntryMapper;
import com.pokerclock.service.mapper.TournamentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EntryServiceBountyTest {

    @Mock
    private TournamentMapper tournamentMapper;
    @Mock
    private TournamentEntryMapper entryMapper;
    @Mock
    private PlayerMapper playerMapper;
    @Mock
    private KnockoutMapper knockoutMapper;
    @Mock
    private LedgerService ledgerService;
    @Mock
    private EventLogService eventLogService;
    @Mock
    private TimerService timerService;

    private EntryService service;

    @BeforeEach
    void setUp() {
        service = new EntryService(tournamentMapper, entryMapper, playerMapper, knockoutMapper,
                ledgerService, eventLogService, timerService);
    }

    @Test
    void progressiveBountySplitsExactlyAndCarriesRemainder() {
        Tournament tournament = runningTournament();
        TournamentEntry target = entry(10L, 100L, "Target", 2_501L);
        TournamentEntry eliminator = entry(20L, 200L, "Eliminator", 500L);
        stubRunningTournament(tournament, target, eliminator);
        when(knockoutMapper.insert(any(Knockout.class))).thenAnswer(invocation -> {
            Knockout knockout = invocation.getArgument(0);
            knockout.setId(99L);
            return 1;
        });
        when(ledgerService.entryTotals(1L)).thenReturn(
                Collections.singletonMap(10L, new LedgerService.EntryTotals()));

        EliminateRequest request = new EliminateRequest();
        request.setEliminatorEntryId(20L);
        request.setBountyType("PROGRESSIVE");

        service.eliminate(1L, 10L, request);

        ArgumentCaptor<Knockout> knockoutCaptor = ArgumentCaptor.forClass(Knockout.class);
        verify(knockoutMapper).insert(knockoutCaptor.capture());
        Knockout knockout = knockoutCaptor.getValue();
        assertEquals("PROGRESSIVE", knockout.getBountyType());
        assertEquals(1_250L, knockout.getImmediateCents());
        assertEquals(1_251L, knockout.getCarriedCents());
        assertEquals(2_501L, knockout.getImmediateCents() + knockout.getCarriedCents());

        ArgumentCaptor<TournamentEntry> entryCaptor = ArgumentCaptor.forClass(TournamentEntry.class);
        verify(entryMapper, times(2)).updateById(entryCaptor.capture());
        assertEquals("ELIMINATED", entryCaptor.getAllValues().get(0).getStatus());
        TournamentEntry updatedEliminator = entryCaptor.getAllValues().get(1);
        assertEquals(Long.valueOf(20L), updatedEliminator.getId());
        assertEquals(1_751L, updatedEliminator.getBountyCents());

        verify(ledgerService).recordAward(eq(1L), eq(20L), eq(200L),
                eq(LedgerService.CAT_BOUNTY_WIN), eq(1_250L), eq(true),
                eq("赏金：淘汰 Target"), eq(99L));
        verify(eventLogService).log(eq(1L), eq("ELIMINATE"), anyString());
        verify(timerService).publishSnapshot(1L);
    }

    @Test
    void standardBountyPaysEverythingImmediately() {
        Tournament tournament = runningTournament();
        TournamentEntry target = entry(10L, 100L, "Target", 2_000L);
        TournamentEntry eliminator = entry(20L, 200L, "Eliminator", 500L);
        stubRunningTournament(tournament, target, eliminator);
        when(knockoutMapper.insert(any(Knockout.class))).thenAnswer(invocation -> {
            Knockout knockout = invocation.getArgument(0);
            knockout.setId(77L);
            return 1;
        });
        when(ledgerService.entryTotals(1L)).thenReturn(
                Collections.singletonMap(10L, new LedgerService.EntryTotals()));

        EliminateRequest request = new EliminateRequest();
        request.setEliminatorEntryId(20L);
        request.setBountyType("STANDARD");

        service.eliminate(1L, 10L, request);

        ArgumentCaptor<Knockout> knockoutCaptor = ArgumentCaptor.forClass(Knockout.class);
        verify(knockoutMapper).insert(knockoutCaptor.capture());
        assertEquals(2_000L, knockoutCaptor.getValue().getImmediateCents());
        assertEquals(0L, knockoutCaptor.getValue().getCarriedCents());

        ArgumentCaptor<TournamentEntry> entryCaptor = ArgumentCaptor.forClass(TournamentEntry.class);
        verify(entryMapper).updateById(entryCaptor.capture());
        assertEquals("ELIMINATED", entryCaptor.getValue().getStatus());

        verify(ledgerService).recordAward(eq(1L), eq(20L), eq(200L),
                eq(LedgerService.CAT_BOUNTY_WIN), eq(2_000L), eq(true),
                eq("赏金：淘汰 Target"), eq(77L));
    }

    @Test
    void bountyRequiresAnEliminator() {
        Tournament tournament = runningTournament();
        TournamentEntry target = entry(10L, 100L, "Target", 2_000L);
        when(tournamentMapper.selectById(1L)).thenReturn(tournament);
        when(entryMapper.selectById(10L)).thenReturn(target);
        when(entryMapper.selectCount(any())).thenReturn(2L);

        BizException error = assertThrows(BizException.class,
                () -> service.eliminate(1L, 10L, new EliminateRequest()));
        assertEquals(400, error.getCode());
        verify(knockoutMapper, never()).insert(any(Knockout.class));
    }

    private void stubRunningTournament(Tournament tournament, TournamentEntry target,
                                       TournamentEntry eliminator) {
        when(tournamentMapper.selectById(1L)).thenReturn(tournament);
        when(entryMapper.selectById(10L)).thenReturn(target);
        when(entryMapper.selectById(20L)).thenReturn(eliminator);
        when(entryMapper.selectCount(any())).thenReturn(2L);
    }

    private static Tournament runningTournament() {
        Tournament tournament = new Tournament();
        tournament.setId(1L);
        tournament.setName("Test");
        tournament.setStatus("RUNNING");
        return tournament;
    }

    private static TournamentEntry entry(Long id, Long playerId, String name, Long bountyCents) {
        TournamentEntry entry = new TournamentEntry();
        entry.setId(id);
        entry.setTournamentId(1L);
        entry.setPlayerId(playerId);
        entry.setNameSnapshot(name);
        entry.setStatus("ACTIVE");
        entry.setBountyCents(bountyCents);
        return entry;
    }
}
