package com.stelcom.recharge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/services")
public class StelcomServicesController {

    private static final Logger log = LoggerFactory.getLogger(StelcomServicesController.class);

    private final JdbcTemplate jdbcTemplate;

    public StelcomServicesController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private void ensureMdcContext() {
        if (MDC.get("conv-id") == null) {
            MDC.put("conv-id", UUID.randomUUID().toString().substring(0, 8));
        }
    }

    // 1. Data Consumption Simulator (POST /api/services/data/consume)
    @PostMapping("/data/consume")
    public ResponseEntity<?> consumeData(@RequestBody Map<String, Object> req) {
        ensureMdcContext();
        try {
            String msisdn = (String) req.get("msisdn");
            String usedMB = String.valueOf(req.getOrDefault("used_mb", "500"));

            log.info("Processing data consumption request: msisdn={}, usedMB={}", msisdn, usedMB);

            if (msisdn == null || msisdn.trim().isEmpty()) {
                log.warn("Data consumption failed: MSISDN missing in request");
                return ResponseEntity.badRequest().body(Map.of("error", "MSISDN required"));
            }

            int mbToConsume;
            try {
                mbToConsume = Integer.parseInt(usedMB);
            } catch (NumberFormatException e) {
                log.warn("Invalid used_mb value provided: {}", usedMB);
                return ResponseEntity.badRequest().body(Map.of("error", "Invalid used_mb numeric value"));
            }

            String sql = "UPDATE subscribers SET daily_data = ?, updated_at = NOW() WHERE msisdn = ?";
            int remaining = Math.max(0, 1500 - mbToConsume);
            int rows = jdbcTemplate.update(sql, "Remaining: " + remaining + " MB / 1.5 GB", msisdn);

            if (rows == 0) {
                log.warn("Subscriber not found for data consumption: msisdn={}", msisdn);
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Subscriber not found"));
            }

            log.info("Data consumption updated successfully: msisdn={}, remainingMB={}", msisdn, remaining);
            return ResponseEntity.ok(Map.of("status", "SUCCESS", "msisdn", msisdn, "consumed_mb", usedMB));
        } catch (Exception e) {
            log.error("Error processing data consumption: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 2. SIM Network Profile (GET /api/services/sim/status/{msisdn})
    @GetMapping("/sim/status/{msisdn}")
    public ResponseEntity<?> getSimStatus(@PathVariable String msisdn) {
        ensureMdcContext();
        try {
            log.info("Fetching SIM network profile: msisdn={}", msisdn);

            Map<String, Object> simProfile = new HashMap<>();
            simProfile.put("msisdn", msisdn);
            simProfile.put("imsi", "40445" + msisdn);
            simProfile.put("sim_status", "ACTIVE_LTE_5G");
            simProfile.put("volte_status", "PROVISIONED");
            simProfile.put("circle", "MAHARASHTRA_GOA");

            try {
                Map<String, Object> sub = jdbcTemplate.queryForMap(
                        "SELECT subscriber_name, active_plan FROM subscribers WHERE msisdn = ?", msisdn
                );
                simProfile.putAll(sub);
                log.info("Subscriber profile details attached for msisdn={}", msisdn);
            } catch (EmptyResultDataAccessException e) {
                log.warn("No active subscriber record in database for msisdn={}", msisdn);
            } catch (Exception e) {
                log.error("Database query failed while fetching SIM profile: {}", e.getMessage(), e);
            }

            return ResponseEntity.ok(simProfile);
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 3. Tariff Catalog (GET /api/services/plans)
    @GetMapping("/plans")
    public ResponseEntity<List<Map<String, Object>>> getAvailableTariffPlans() {
        ensureMdcContext();
        try {
            log.info("Fetching tariff plans catalog");
            List<Map<String, Object>> plans = List.of(
                    Map.of("plan_id", "UNLTD_28D_1.5GB", "price", 299.00, "validity", "28 Days", "data", "1.5 GB/Day", "voice", "Unlimited True 5G"),
                    Map.of("plan_id", "UNLTD_84D_2.0GB", "price", 719.00, "validity", "84 Days", "data", "2.0 GB/Day", "voice", "Unlimited 5G + OTT"),
                    Map.of("plan_id", "DATA_BOOSTER_10GB", "price", 101.00, "validity", "Base Plan Validity", "data", "10 GB Booster", "voice", "NA")
            );
            log.info("Tariff plans catalog returned with {} available plans", plans.size());
            return ResponseEntity.ok(plans);
        } finally {
            MDC.remove("conv-id");
        }
    }

    // 4. Telecom Analytics & Revenue Summary (GET /api/services/analytics/summary)
    @GetMapping("/analytics/summary")
    public ResponseEntity<?> getBusinessSummary() {
        ensureMdcContext();
        try {
            log.info("Calculating telecom business analytics and revenue summary");

            Map<String, Object> summary = new HashMap<>();
            Integer totalSubs = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM subscribers", Integer.class);
            Integer totalTxns = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM recharge_transactions", Integer.class);
            Double totalRevenue = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount), 0.0) FROM recharge_transactions WHERE status = 'SUCCESS'", Double.class);

            summary.put("active_subscribers_count", totalSubs != null ? totalSubs : 0);
            summary.put("total_recharge_transactions", totalTxns != null ? totalTxns : 0);
            summary.put("total_revenue_inr", totalRevenue != null ? totalRevenue : 0.0);

            log.info("Business summary computed: total_subscribers={}, total_transactions={}, total_revenue={}",
                    totalSubs, totalTxns, totalRevenue);

            return ResponseEntity.ok(summary);
        } catch (Exception e) {
            log.error("Failed to compute business summary: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        } finally {
            MDC.remove("conv-id");
        }
    }
}