package com.tcgstore.dto;

import com.tcgstore.model.CatalogSetStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class CatalogAdminDto {
    private CatalogAdminDto() {}
    public record SetView(Long id, String name, Integer cardCount, LocalDate releaseDate, CatalogSetStatus status,
                          int cardsDownloaded, Instant syncedAt, String note) {}
    public record Progress(boolean running, String message, int setsDone, int setsTotal, int creditsUsed) {}
    public record Status(long totalCards, long pendingSets, long pendingCards, int dailyCreditBudget,
                         Progress progress, List<SetView> sets) {}
    public record CheckResult(int newSets, List<String> names) {}
    public record Started(boolean started, String message) {}
    public record DownloadRequest(Integer creditBudget) {}
    public record SkipRequest(boolean skipped) {}
}
