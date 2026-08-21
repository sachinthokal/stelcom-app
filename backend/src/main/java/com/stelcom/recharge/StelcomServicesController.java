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
@RequestMapping("/api/services")
@CrossOrigin(origins = "*")
public class StelcomServicesController {

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    // 1. Data Consumption Simulator (POST /api/services/data/consume)
    @PostMapping("/data/consume")
    public ResponseEntity<?> consumeData(@RequestBody Map<String, Object> req) {
        String msisdn = (String) req.get("msisdn");
        String usedMB = String.valueOf(req.getOrDefault("used_mb", "500"));

        if (msisdn == null) return ResponseEntity.badRequest().body(Map.of("error", "MSISDN required"));

        if (jdbcTemplate != null) {
            try {
                String sql = "UPDATE subscribers SET daily_data = ?, updated_at = NOW() WHERE msisdn = ?";
                int rows = jdbcTemplate.update(sql, "Remaining: " + (1500 - Integer.parseInt(usedMB)) + " MB / 1.5 GB", msisdn);
                if (rows == 0) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Subscriber not found"));
                return ResponseEntity.ok(Map.of("status", "SUCCESS", "msisdn", msisdn, "consumed_mb", usedMB));
            } catch (Exception e) {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
            }
        }
        return ResponseEntity.ok(Map.of("status", "SUCCESS", "msisdn", msisdn));
    }

    // 2. SIM Network Profile (GET /api/services/sim/status/{msisdn})
    @GetMapping("/sim/status/{msisdn}")
    public ResponseEntity<?> getSimStatus(@PathVariable String msisdn) {
        Map<String, Object> simProfile = new HashMap<>();
        simProfile.put("msisdn", msisdn);
        simProfile.put("imsi", "40445" + msisdn);
        simProfile.put("sim_status", "ACTIVE_LTE_5G");
        simProfile.put("volte_status", "PROVISIONED");
        simProfile.put("circle", "MAHARASHTRA_GOA");

        if (jdbcTemplate != null) {
            try {
                Map<String, Object> sub = jdbcTemplate.queryForMap("SELECT subscriber_name, plan_validity FROM subscribers WHERE msisdn = ?", msisdn);
                simProfile.putAll(sub);
            } catch (Exception ignored) {}
        }
        return ResponseEntity.ok(simProfile);
    }

    // 3. Tariff Catalog (GET /api/services/plans)
    @GetMapping("/plans")
    public ResponseEntity<List<Map<String, Object>>> getAvailableTariffPlans() {
        List<Map<String, Object>> plans = List.of(
            Map.of("plan_id", "UNLTD_28D_1.5GB", "price", 299.00, "validity", "28 Days", "data", "1.5 GB/Day", "voice", "Unlimited True 5G"),
            Map.of("plan_id", "UNLTD_84D_2.0GB", "price", 719.00, "validity", "84 Days", "data", "2.0 GB/Day", "voice", "Unlimited 5G + OTT"),
            Map.of("plan_id", "DATA_BOOSTER_10GB", "price", 101.00, "validity", "Base Plan Validity", "data", "10 GB Booster", "voice", "NA")
        );
        return ResponseEntity.ok(plans);
    }

    // 4. Telecom Analytics & Revenue Summary (GET /api/services/analytics/summary)
    @GetMapping("/analytics/summary")
    public ResponseEntity<?> getBusinessSummary() {
        if (jdbcTemplate == null) return ResponseEntity.ok(Map.of("message", "Mock Mode"));

        try {
            Map<String, Object> summary = new HashMap<>();
            Integer totalSubs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM subscribers", Integer.class);
            Integer totalTxns = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM recharge_transactions", Integer.class);
            Double totalRevenue = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount), 0.0) FROM recharge_transactions WHERE status = 'SUCCESS'", Double.class);

            summary.put("active_subscribers_count", totalSubs);
            summary.put("total_recharge_transactions", totalTxns);
            summary.put("total_revenue_inr", totalRevenue);
            return ResponseEntity.ok(summary);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        }
    }
}