package com.tcgstore.controller;

import com.tcgstore.service.JobStatusService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemController {
    private final JobStatusService jobs;
    public SystemController(JobStatusService jobs) { this.jobs = jobs; }

    /** Admin "System" tab: last run of each scheduled job. */
    @GetMapping("/api/admin/system")
    public List<JobStatusService.Status> system() { return jobs.snapshot(); }
}
