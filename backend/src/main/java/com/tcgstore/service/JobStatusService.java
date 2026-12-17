package com.tcgstore.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/** Remembers when each scheduled job last ran and how it went, so the Admin "System" tab can show it. */
@Service
public class JobStatusService {
    public record Status(String job, Instant at, boolean ok, String message) {}
    private final Map<String, Status> last = new ConcurrentHashMap<>();

    public void record(String job, boolean ok, String message) { last.put(job, new Status(job, Instant.now(), ok, message)); }
    public List<Status> snapshot() { return last.values().stream().sorted(Comparator.comparing(Status::job)).toList(); }
}
