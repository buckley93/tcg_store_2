package com.tcgstore.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tcgstore.TestProps;
import com.tcgstore.dto.CatalogDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CatalogSet;
import com.tcgstore.model.CatalogSetStatus;
import com.tcgstore.repository.CatalogCardRepository;
import com.tcgstore.repository.CatalogSetRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CatalogSyncServiceTest {
    private PriceTrackerService tracker;
    private CatalogStore store;
    private CatalogSetRepository sets;
    private EmailService email;
    private CatalogSyncService sync;

    @BeforeEach void setUp() {
        tracker = mock(PriceTrackerService.class);
        store = mock(CatalogStore.class);
        sets = mock(CatalogSetRepository.class);
        email = mock(EmailService.class);
        when(sets.save(any())).thenAnswer(i -> i.getArgument(0));
        sync = new CatalogSyncService(tracker, store, sets, mock(CatalogCardRepository.class), email, TestProps.props());
    }

    private CatalogSet set(String id, String name, int count, CatalogSetStatus status) {
        CatalogSet s = new CatalogSet();
        s.setProviderId(id); s.setName(name); s.setCardCount(count); s.setStatus(status); s.setReleaseDate(LocalDate.of(2026, 1, 1));
        return s;
    }

    private PriceTrackerService.SetDownload download(int n) {
        List<CatalogDto.Printing> cards = java.util.stream.IntStream.range(0, n)
                .mapToObj(i -> new CatalogDto.Printing("id" + i, "Card " + i, "S", String.valueOf(i), "Common", "img", BigDecimal.ONE)).toList();
        return new PriceTrackerService.SetDownload(cards, n, true);
    }

    // ---------- spotting new sets
    @Test void newSetsAreSavedAsPendingAndNothingIsDownloaded() {
        when(tracker.listSets()).thenReturn(List.of(new PriceTrackerService.SetInfo("1", "Base Set", 102, null, "english")));
        when(sets.findByProviderId("1")).thenReturn(Optional.empty());
        List<CatalogSet> added = sync.refreshSetList();
        assertEquals(1, added.size());
        assertEquals(CatalogSetStatus.PENDING, added.get(0).getStatus());
        verify(tracker, never()).fetchSet(any(), any());
    }

    @Test void setsInAnotherLanguageAreIgnored() {
        when(tracker.listSets()).thenReturn(List.of(new PriceTrackerService.SetInfo("2", "Japanese Set", 50, null, "japanese")));
        assertTrue(sync.refreshSetList().isEmpty());
        verify(sets, never()).save(any());
    }

    @Test void aFinishedSetThatGrewIsMarkedForRedownload() {
        CatalogSet existing = set("1", "Base Set", 102, CatalogSetStatus.COMPLETE);
        existing.setCardsDownloaded(102);
        when(sets.findByProviderId("1")).thenReturn(Optional.of(existing));
        when(tracker.listSets()).thenReturn(List.of(new PriceTrackerService.SetInfo("1", "Base Set", 110, null, "english")));
        assertTrue(sync.refreshSetList().isEmpty());
        assertEquals(CatalogSetStatus.PENDING, existing.getStatus());
    }

    @Test void theDailySyncEmailsTheOwnerAboutNewSetsAndDownloadsThem() {
        when(tracker.listSets()).thenReturn(List.of(new PriceTrackerService.SetInfo("9", "Fresh Set", 3, null, "english")));
        when(sets.findByProviderId("9")).thenReturn(Optional.empty());
        CatalogSet fresh = set("9", "Fresh Set", 3, CatalogSetStatus.PENDING);
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING)).thenReturn(List.of(fresh));
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED)).thenReturn(List.of());
        when(tracker.fetchSet("9", "Fresh Set")).thenReturn(download(3));
        sync.dailySync();
        verify(email).sendAlert(contains("Fresh Set"), anyString());
        verify(store).saveSet(eq(fresh), any());
    }

    // ---------- downloading
    @Test void downloadsNewestFirstAndStopsBeforeExceedingTheCreditBudget() {
        CatalogSet a = set("1", "Newest", 100, CatalogSetStatus.PENDING);
        CatalogSet b = set("2", "Older", 300, CatalogSetStatus.PENDING);
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING)).thenReturn(List.of(a, b));
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED)).thenReturn(List.of());
        when(tracker.fetchSet("1", "Newest")).thenReturn(download(100));
        sync.downloadPending(150);
        verify(store).saveSet(eq(a), any());
        verify(tracker, never()).fetchSet(eq("2"), any());      // 100 + 300 would blow the 150 budget
        assertFalse(sync.isRunning());
        assertTrue(sync.progress().message().startsWith("Stopped"));
    }

    @Test void aSetBiggerThanTheWholeBudgetExplainsWhatToDo() {
        CatalogSet big = set("1", "Huge", 500, CatalogSetStatus.PENDING);
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING)).thenReturn(List.of(big));
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED)).thenReturn(List.of());
        sync.downloadPending(100);
        verify(tracker, never()).fetchSet(any(), any());
        assertTrue(sync.progress().message().contains("Raise the budget"));
    }

    @Test void hittingTheProvidersLimitStopsCleanlyAndLeavesTheRestPending() {
        CatalogSet a = set("1", "A", 10, CatalogSetStatus.PENDING);
        CatalogSet b = set("2", "B", 10, CatalogSetStatus.PENDING);
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING)).thenReturn(List.of(a, b));
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED)).thenReturn(List.of());
        when(tracker.fetchSet("1", "A")).thenThrow(new ApiException(HttpStatus.TOO_MANY_REQUESTS, "limit"));
        sync.downloadPending(1000);
        verify(store, never()).saveSet(any(), any());
        verify(store, never()).markFailed(any(), any());
        verify(tracker, never()).fetchSet(eq("2"), any());
        assertEquals(CatalogSetStatus.PENDING, a.getStatus());
    }

    @Test void oneBrokenSetIsMarkedFailedAndTheRestStillDownload() {
        CatalogSet a = set("1", "Bad", 10, CatalogSetStatus.PENDING);
        CatalogSet b = set("2", "Good", 10, CatalogSetStatus.PENDING);
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING)).thenReturn(List.of(a, b));
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED)).thenReturn(List.of());
        when(tracker.fetchSet("1", "Bad")).thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "boom"));
        when(tracker.fetchSet("2", "Good")).thenReturn(download(10));
        sync.downloadPending(1000);
        verify(store).markFailed(eq(a), contains("boom"));
        verify(store).saveSet(eq(b), any());
    }

    @Test void aPartialSetIsNeverSavedAsComplete() {
        CatalogSet a = set("1", "Partial", 10, CatalogSetStatus.PENDING);
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING)).thenReturn(List.of(a));
        when(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED)).thenReturn(List.of());
        when(tracker.fetchSet("1", "Partial")).thenReturn(new PriceTrackerService.SetDownload(download(4).cards(), 4, false));
        sync.downloadPending(1000);
        verify(store, never()).saveSet(any(), any());
        verify(store).markFailed(eq(a), contains("part"));
    }

    @Test void skippingASetTakesItOutOfTheQueue() {
        CatalogSet s = set("1", "Unwanted", 10, CatalogSetStatus.PENDING);
        s.setId(5L);
        when(sets.findById(5L)).thenReturn(Optional.of(s));
        sync.setSkipped(5L, true);
        assertEquals(CatalogSetStatus.SKIPPED, s.getStatus());
        sync.setSkipped(5L, false);
        assertEquals(CatalogSetStatus.PENDING, s.getStatus());
    }
}
