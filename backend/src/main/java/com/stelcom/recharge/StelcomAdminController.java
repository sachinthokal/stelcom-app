package com.stelcom.recharge;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class StelcomAdminController {

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    // 1. Health & DB Check (GET /api/admin/ping)
    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        Map<String, Object> status = new HashMap<>();
        status.put("status", "UP");
        status.put("service", "stelcom-backend");
        status.put("timestamp", System.currentTimeMillis());

        if (jdbcTemplate != null) {
            try {
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                status.put("database", "CONNECTED");
            } catch (Exception e) {
                status.put("database", "DISCONNECTED: " + e.getMessage());
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(status);
            }
        }
        return ResponseEntity.ok(status);
    }

    // 2. All Subscribers (GET /api/admin/subscribers)
    @GetMapping("/subscribers")
    public ResponseEntity<?> getAllSubscribers() {
        if (jdbcTemplate == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "DB not available"));
        String sql = "SELECT id, msisdn, subscriber_name, balance, daily_data, active_plan FROM subscribers ORDER BY msisdn ASC";
        return ResponseEntity.ok(jdbcTemplate.queryForList(sql));
    }

    // 3. Transactions Audit Log (GET /api/admin/transactions)
    @GetMapping("/transactions")
    public ResponseEntity<?> getTransactions(@RequestParam(defaultValue = "10") int limit) {
        if (jdbcTemplate == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "DB not available"));
        String sql = "SELECT * FROM recharge_transactions ORDER BY created_at DESC LIMIT ?";
        return ResponseEntity.ok(jdbcTemplate.queryForList(sql, limit));
    }

    // 4. Onboard New Subscriber (POST /api/admin/subscribers)
    @PostMapping("/subscribers")
    public ResponseEntity<?> addSubscriber(@RequestBody Map<String, Object> req) {
        if (jdbcTemplate == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "DB not available"));
        String msisdn = (String) req.get("msisdn");
        String name = (String) req.get("subscriber_name");
        Double balance = req.get("balance") != null ? Double.valueOf(req.get("balance").toString()) : 0.0;
        String data = (String) req.getOrDefault("daily_data", "1.5 GB / 1.5 GB");
        String plan = (String) req.getOrDefault("active_plan", "UNLTD_28D_1.5GB");

        if (msisdn == null || name == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "msisdn and subscriber_name required"));
        }

        try {
            String sql = "INSERT INTO subscribers (msisdn, subscriber_name, balance, daily_data, active_plan) VALUES (?, ?, ?, ?, ?)";
            jdbcTemplate.update(sql, msisdn, name, balance, data, plan);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Subscriber created", "msisdn", msisdn));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // 5. Update Existing Subscriber (PUT /api/admin/subscribers/{msisdn})
    @PutMapping("/subscribers/{msisdn}")
    public ResponseEntity<?> updateSubscriber(@PathVariable String msisdn, @RequestBody Map<String, Object> req) {
        if (jdbcTemplate == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "DB not available"));
        String name = (String) req.get("subscriber_name");
        Double balance = req.get("balance") != null ? Double.valueOf(req.get("balance").toString()) : 0.0;
        String data = (String) req.getOrDefault("daily_data", "1.5 GB / 1.5 GB");
        String plan = (String) req.getOrDefault("active_plan", "UNLTD_28D_1.5GB");

        try {
            String sql = "UPDATE subscribers SET subscriber_name = ?, balance = ?, daily_data = ?, active_plan = ? WHERE msisdn = ?";
            int rows = jdbcTemplate.update(sql, name, balance, data, plan, msisdn);
            if (rows > 0) {
                return ResponseEntity.ok(Map.of("message", "Subscriber updated successfully", "msisdn", msisdn));
            }
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Subscriber not found"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // 6. Delete Subscriber (DELETE /api/admin/subscribers/{msisdn})
    @DeleteMapping("/subscribers/{msisdn}")
    public ResponseEntity<?> deleteSubscriber(@PathVariable String msisdn) {
        if (jdbcTemplate == null) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "DB not available"));
        try {
            String sql = "DELETE FROM subscribers WHERE msisdn = ?";
            int rows = jdbcTemplate.update(sql, msisdn);
            if (rows > 0) {
                return ResponseEntity.ok(Map.of("message", "Subscriber deleted successfully", "msisdn", msisdn));
            }
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Subscriber not found"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}