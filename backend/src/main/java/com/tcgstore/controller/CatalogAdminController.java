package com.tcgstore.controller;

import com.tcgstore.dto.CatalogAdminDto;
import com.tcgstore.exception.ApiException;
import com.tcgstore.model.CatalogSet;
import com.tcgstore.config.AppProperties;
import com.tcgstore.service.CatalogSyncService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Admin > Catalog: see what's downloaded, check for new sets, download. */
@RestController
@RequestMapping("/api/admin/catalog")
public class CatalogAdminController {
    private final CatalogSyncService sync;
    private final AppProperties props;
    public CatalogAdminController(CatalogSyncService sync, AppProperties props) { this.sync = sync; this.props = props; }

    @GetMapping("/status")
    public CatalogAdminDto.Status status() { return sync.status(); }

    /** Asks the provider for its set list. Finds new releases; downloads nothing and spends no card credits. */
    @PostMapping("/check-new-sets")
    public CatalogAdminDto.CheckResult check() {
        List<CatalogSet> added = sync.refreshSetList();
        return new CatalogAdminDto.CheckResult(added.size(), added.stream().map(CatalogSet::getName).toList());
    }

    /** Downloads pending sets (newest first) in the background, up to the credit budget. */
    @PostMapping("/download")
    public CatalogAdminDto.Started download(@RequestBody(required = false) CatalogAdminDto.DownloadRequest r) {
        int budget = r != null && r.creditBudget() != null && r.creditBudget() > 0 ? r.creditBudget() : props.catalog().dailyCreditBudget();
        boolean started = sync.startInBackground(budget);
        return new CatalogAdminDto.Started(started, started ? "Download started" : "A download is already running");
    }

    @PostMapping("/sets/{id}/download")
    public CatalogAdminDto.Started downloadSet(@PathVariable Long id) {
        boolean started = sync.startSetInBackground(id);
        return new CatalogAdminDto.Started(started, started ? "Download started" : "A download is already running");
    }

    @PostMapping("/sets/{id}/skip")
    public void skip(@PathVariable Long id, @RequestBody CatalogAdminDto.SkipRequest r) {
        if (sync.isRunning()) throw new ApiException(HttpStatus.CONFLICT, "Wait for the running download to finish");
        sync.setSkipped(id, r.skipped());
    }
}
