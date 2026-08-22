package com.stelcom.recharge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/admin")
public class StelcomAdminController {

    private static final Logger log = LoggerFactory.getLogger(StelcomAdminController.class);

    private final JdbcTemplate jdbcTemplate;

    public StelcomAdminController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private void ensureMdcContext() {
        if (MDC.get("conv-id") == null) {
            MDC.put("conv-id", UUID.randomUUID().toString().substring(0, 8));
        }
    }

    // 1. Health & DB Check (GET /admin/ping)
    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        ensureMdcContext();
        try {
            log.info("Executing health and DB ping check");

            Map<String, Object> status = new HashMap<>();
            status.put("status", "UP");
            status.put("service", "stelcom-backend");
            status.put("timestamp", System.currentTimeMillis());

            try {
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                status.put("database", "CONNECTED");
                log.info("Database connectivity check: OK");
                return ResponseEntity.ok(status);
            } catch (Exception e) {
                log.error("Database connectivity check failed: {}", e.getMessage(), e);
                status.put("database", "DISCONNECTED: " + e.getMessage());
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(status);
            }
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 2. All Subscribers (GET /admin/subscribers)
    @GetMapping("/subscribers")
    public ResponseEntity<?> getAllSubscribers() {
        ensureMdcContext();
        try {
            log.info("Fetching all subscribers list");
            String sql = "SELECT id, msisdn, subscriber_name, balance, daily_data, active_plan FROM subscribers ORDER BY msisdn ASC";
            List<Map<String, Object>> subscribers = jdbcTemplate.queryForList(sql);
            log.info("Successfully fetched {} subscribers", subscribers.size());
            return ResponseEntity.ok(subscribers);
        } catch (Exception e) {
            log.error("Error fetching subscribers: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 3. Transactions Audit Log (GET /admin/transactions)
    @GetMapping("/transactions")
    public ResponseEntity<?> getTransactions(@RequestParam(defaultValue = "10") int limit) {
        ensureMdcContext();
        try {
            log.info("Fetching transaction logs with limit: {}", limit);
            String sql = "SELECT * FROM recharge_transactions ORDER BY created_at DESC LIMIT ?";
            List<Map<String, Object>> transactions = jdbcTemplate.queryForList(sql, limit);
            log.info("Retrieved {} transaction records", transactions.size());
            return ResponseEntity.ok(transactions);
        } catch (Exception e) {
            log.error("Error fetching transactions: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 4. Onboard New Subscriber (POST /admin/subscribers)
    @PostMapping("/subscribers")
    public ResponseEntity<?> addSubscriber(@RequestBody Map<String, Object> req) {
        ensureMdcContext();
        try {
            String msisdn = (String) req.get("msisdn");
            String name = (String) req.get("subscriber_name");

            log.info("Request received to add new subscriber: msisdn={}, name={}", msisdn, name);

            if (msisdn == null || name == null) {
                log.warn("Validation failed: msisdn or subscriber_name missing");
                return ResponseEntity.badRequest().body(Map.of("error", "msisdn and subscriber_name required"));
            }

            Double balance = req.get("balance") != null ? Double.valueOf(req.get("balance").toString()) : 0.0;
            String data = (String) req.getOrDefault("daily_data", "1.5 GB / 1.5 GB");
            String plan = (String) req.getOrDefault("active_plan", "UNLTD_28D_1.5GB");

            String sql = "INSERT INTO subscribers (msisdn, subscriber_name, balance, daily_data, active_plan) VALUES (?, ?, ?, ?, ?)";
            jdbcTemplate.update(sql, msisdn, name, balance, data, plan);
            log.info("Subscriber onboarded successfully: msisdn={}", msisdn);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Subscriber created", "msisdn", msisdn));
        } catch (Exception e) {
            log.error("Failed to add subscriber: {}", e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 5. Update Existing Subscriber (PUT /admin/subscribers/{msisdn})
    @PutMapping("/subscribers/{msisdn}")
    public ResponseEntity<?> updateSubscriber(@PathVariable String msisdn, @RequestBody Map<String, Object> req) {
        ensureMdcContext();
        try {
            log.info("Request received to update subscriber: msisdn={}", msisdn);

            String name = (String) req.get("subscriber_name");
            Double balance = req.get("balance") != null ? Double.valueOf(req.get("balance").toString()) : 0.0;
            String data = (String) req.getOrDefault("daily_data", "1.5 GB / 1.5 GB");
            String plan = (String) req.getOrDefault("active_plan", "UNLTD_28D_1.5GB");

            String sql = "UPDATE subscribers SET subscriber_name = ?, balance = ?, daily_data = ?, active_plan = ? WHERE msisdn = ?";
            int rows = jdbcTemplate.update(sql, name, balance, data, plan, msisdn);
            if (rows > 0) {
                log.info("Subscriber updated successfully: msisdn={}", msisdn);
                return ResponseEntity.ok(Map.of("message", "Subscriber updated successfully", "msisdn", msisdn));
            }
            log.warn("Subscriber not found for update: msisdn={}", msisdn);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Subscriber not found"));
        } catch (Exception e) {
            log.error("Failed to update subscriber msisdn={}: {}", msisdn, e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 6. Delete Subscriber (DELETE /admin/subscribers/{msisdn})
    @DeleteMapping("/subscribers/{msisdn}")
    public ResponseEntity<?> deleteSubscriber(@PathVariable String msisdn) {
        ensureMdcContext();
        try {
            log.info("Request received to delete subscriber: msisdn={}", msisdn);

            String sql = "DELETE FROM subscribers WHERE msisdn = ?";
            int rows = jdbcTemplate.update(sql, msisdn);
            if (rows > 0) {
                log.info("Subscriber deleted successfully: msisdn={}", msisdn);
                return ResponseEntity.ok(Map.of("message", "Subscriber deleted successfully", "msisdn", msisdn));
            }
            log.warn("Subscriber not found for deletion: msisdn={}", msisdn);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Subscriber not found"));
        } catch (Exception e) {
            log.error("Failed to delete subscriber msisdn={}: {}", msisdn, e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }
}