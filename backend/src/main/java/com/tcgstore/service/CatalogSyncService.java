package com.tcgstore.service;

import com.tcgstore.config.AppProperties;
import com.tcgstore.dto.CatalogAdminDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.exception.ProviderUnavailableException;
import com.tcgstore.model.CatalogSet;
import com.tcgstore.model.CatalogSetStatus;
import com.tcgstore.repository.CatalogCardRepository;
import com.tcgstore.repository.CatalogSetRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Keeps the local card catalog in step with the provider: spots new sets, downloads their cards (newest first),
 * and stays inside a credit budget so it never starves the daily price refresh. Safe to stop and restart: finished
 * sets stay finished, unfinished ones are picked up on the next run.
 */
@Service
public class CatalogSyncService {
    private static final Logger log = LoggerFactory.getLogger(CatalogSyncService.class);
    private static final int ESTIMATE_WHEN_COUNT_UNKNOWN = 300;

    private final PriceTrackerService tracker;
    private final CatalogStore store;
    private final CatalogSetRepository sets;
    private final CatalogCardRepository cards;
    private final EmailService email;
    private final AppProperties props;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile CatalogAdminDto.Progress progress = new CatalogAdminDto.Progress(false, "Idle", 0, 0, 0);

    public CatalogSyncService(PriceTrackerService tracker, CatalogStore store, CatalogSetRepository sets,
                              CatalogCardRepository cards, EmailService email, AppProperties props) {
        this.tracker = tracker; this.store = store; this.sets = sets; this.cards = cards; this.email = email; this.props = props;
    }

    public CatalogAdminDto.Progress progress() { return progress; }
    public boolean isRunning() { return running.get(); }

    /**
     * Compares the provider's set list with ours. New sets are saved as PENDING (nothing is downloaded, no card credits
     * used). A finished set whose card count has grown is flagged PENDING again so the extra cards get fetched.
     */
    public List<CatalogSet> refreshSetList() {
        List<CatalogSet> added = new ArrayList<>();
        String wantLanguage = props.catalog().language();
        for (PriceTrackerService.SetInfo info : tracker.listSets()) {
            if (wantLanguage != null && !wantLanguage.isBlank() && info.language() != null && !info.language().equalsIgnoreCase(wantLanguage)) continue;
            CatalogSet existing = sets.findByProviderId(info.providerId()).orElse(null);
            if (existing == null) {
                CatalogSet s = new CatalogSet();
                s.setProviderId(info.providerId()); s.setName(info.name()); s.setCardCount(info.cardCount()); s.setReleaseDate(info.releaseDate());
                added.add(sets.save(s));
            } else {
                existing.setName(info.name());
                if (info.releaseDate() != null) existing.setReleaseDate(info.releaseDate());
                boolean grew = existing.getStatus() == CatalogSetStatus.COMPLETE && info.cardCount() != null && info.cardCount() > existing.getCardsDownloaded();
                existing.setCardCount(info.cardCount());
                if (grew) { existing.setStatus(CatalogSetStatus.PENDING); existing.setNote("The set has more cards now (" + info.cardCount() + "); re-download to add them"); }
                sets.save(existing);
            }
        }
        return added;
    }

    /** Daily job: look for new sets, tell the owner, and (if enabled) download what's pending. */
    public void dailySync() {
        List<CatalogSet> added = refreshSetList();
        if (!added.isEmpty()) {
            int credits = added.stream().mapToInt(s -> s.getCardCount() == null ? 0 : s.getCardCount()).sum();
            String names = String.join(", ", added.stream().map(CatalogSet::getName).toList());
            email.sendAlert("New card set(s) found: " + names,
                    added.size() + " new set(s) were released: " + names + ".\n\nDownloading them uses about " + credits + " price-provider credits. "
                    + (props.catalog().autoDownloadNewSets() ? "They are being downloaded automatically now." : "Open Admin > Catalog and press Download when you're ready."));
        }
        if (props.catalog().autoDownloadNewSets()) downloadPending(props.catalog().dailyCreditBudget());
    }

    /** Starts a download in the background. Returns false if one is already running. */
    public boolean startInBackground(int creditBudget) {
        if (running.get()) return false;
        Thread t = new Thread(() -> downloadPending(creditBudget), "catalog-download");
        t.setDaemon(true);
        t.start();
        return true;
    }

    /** Downloads pending sets, newest first, until the credit budget would be exceeded. Blocks until done. */
    public void downloadPending(int creditBudget) {
        if (!running.compareAndSet(false, true)) return;
        int used = 0, done = 0;
        try {
            List<CatalogSet> todo = sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.PENDING);
            todo = new ArrayList<>(todo);
            todo.addAll(sets.findByStatusOrderByReleaseDateDescNameAsc(CatalogSetStatus.FAILED));   // retry earlier failures
            progress = new CatalogAdminDto.Progress(true, "Starting…", 0, todo.size(), 0);
            for (CatalogSet set : todo) {
                int cost = set.getCardCount() != null ? set.getCardCount() : ESTIMATE_WHEN_COUNT_UNKNOWN;
                if (used + cost > creditBudget) {
                    progress = new CatalogAdminDto.Progress(true, done == 0 && used == 0
                            ? "\"" + set.getName() + "\" has " + cost + " cards, more than the budget of " + creditBudget + " credits. Raise the budget."
                            : "Stopped at the credit budget (" + used + " of " + creditBudget + " used). The rest will download on the next run.", done, todo.size(), used);
                    break;
                }
                progress = new CatalogAdminDto.Progress(true, "Downloading " + set.getName() + "…", done, todo.size(), used);
                try {
                    PriceTrackerService.SetDownload d = tracker.fetchSet(set.getProviderId(), set.getName());
                    used += Math.max(d.credits(), d.cards().size());
                    if (d.cards().isEmpty()) { store.markFailed(set, "The provider returned no cards for this set"); }
                    else if (!d.complete()) { store.markFailed(set, "The provider returned only part of this set; try again later"); }
                    else { store.saveSet(set, d.cards()); done++; }
                } catch (ApiException e) {
                    if (e instanceof ProviderUnavailableException) {
                        progress = new CatalogAdminDto.Progress(true, "The price provider is temporarily unavailable. The rest will continue on the next run.", done, todo.size(), used);
                        break;
                    }
                    if (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
                        progress = new CatalogAdminDto.Progress(true, "The provider's credit or rate limit was reached. The rest will continue on the next run.", done, todo.size(), used);
                        break;
                    }
                    log.warn("Catalog download of '{}' failed: {}", set.getName(), e.getMessage());
                    store.markFailed(set, e.getMessage());
                }
            }
            log.info("Catalog download finished: {} sets, about {} credits", done, used);
        } finally {
            CatalogAdminDto.Progress last = progress;
            boolean paused = last.message() != null && (last.message().startsWith("Stopped") || last.message().contains("temporarily unavailable") || last.message().contains("limit was reached") || last.message().contains("Raise the budget"));
            progress = new CatalogAdminDto.Progress(false, paused ? last.message() : "Finished: " + done + " set(s) downloaded, about " + used + " credits used", done, last.setsTotal(), used);
            running.set(false);
        }
    }

    /** Downloads one chosen set regardless of budget (the admin asked for it). */
    public boolean startSetInBackground(Long setId) {
        CatalogSet set = sets.findById(setId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Set not found"));
        if (running.get()) return false;
        set.setStatus(CatalogSetStatus.PENDING);
        set.setNote(null);
        sets.save(set);
        Thread t = new Thread(() -> {
            if (!running.compareAndSet(false, true)) return;
            try {
                progress = new CatalogAdminDto.Progress(true, "Downloading " + set.getName() + "…", 0, 1, 0);
                PriceTrackerService.SetDownload d = tracker.fetchSet(set.getProviderId(), set.getName());
                if (d.cards().isEmpty() || !d.complete()) store.markFailed(set, "The provider returned no cards or only part of this set");
                else store.saveSet(set, d.cards());
                progress = new CatalogAdminDto.Progress(false, "Finished " + set.getName() + " (" + d.cards().size() + " cards)", 1, 1, d.credits());
            } catch (Exception e) {
                store.markFailed(set, e.getMessage());
                progress = new CatalogAdminDto.Progress(false, "Download of " + set.getName() + " failed: " + e.getMessage(), 0, 1, 0);
            } finally { running.set(false); }
        }, "catalog-download-set");
        t.setDaemon(true);
        t.start();
        return true;
    }

    public void setSkipped(Long setId, boolean skipped) {
        CatalogSet set = sets.findById(setId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Set not found"));
        if (skipped) { set.setStatus(CatalogSetStatus.SKIPPED); set.setNote("Skipped by you"); }
        else { set.setStatus(set.getCardsDownloaded() > 0 ? CatalogSetStatus.COMPLETE : CatalogSetStatus.PENDING); set.setNote(null); }
        sets.save(set);
    }

    public CatalogAdminDto.Status status() {
        var all = sets.findAllByOrderByReleaseDateDescNameAsc();
        long pendingSets = 0, pendingCards = 0;
        for (CatalogSet s : all) {
            if (s.getStatus() == CatalogSetStatus.PENDING || s.getStatus() == CatalogSetStatus.FAILED) {
                pendingSets++; pendingCards += s.getCardCount() == null ? 0 : s.getCardCount();
            }
        }
        return new CatalogAdminDto.Status(cards.count(), pendingSets, pendingCards, props.catalog().dailyCreditBudget(), progress,
                all.stream().map(s -> new CatalogAdminDto.SetView(s.getId(), s.getName(), s.getCardCount(), s.getReleaseDate(),
                        s.getStatus(), s.getCardsDownloaded(), s.getSyncedAt(), s.getNote())).toList());
    }
}
