package com.stelcom.recharge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/telecom")
public class TelecomController {

    private static final Logger log = LoggerFactory.getLogger(TelecomController.class);

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    @Value("${stelcom.gateway.api-key:stelcom-secret-key-9988}")
    private String configuredApiKey;

    // ==========================================
    // 1. RECHARGE ENDPOINT (/recharge)
    // ==========================================
    @PostMapping(value = "/recharge", consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.ALL_VALUE}, produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> processRecharge(@RequestBody(required = false) String xmlPayload,
                                                  @RequestHeader(value = "X-Conversation-ID", required = false) String headerConvId,
                                                  @RequestHeader(value = "X-API-Key", required = false) String apiKey) {
        String convId = headerConvId;

        if (xmlPayload == null || xmlPayload.isBlank()) {
            return ResponseEntity.badRequest().body(buildErrorXml(convId, "400", "Schema Error", "Empty XML payload received."));
        }

        try {
            Document doc = parseXml(xmlPayload);

            if (convId == null || convId.isEmpty()) {
                var node = doc.getElementsByTagNameNS("*", "ConversationId").item(0);
                convId = (node != null) ? node.getTextContent() : "CONV-" + UUID.randomUUID().toString().substring(0, 8);
            }

            MDC.put("conv-id", convId);
            log.info("Processing Recharge Request. conv-id: {}", convId);

            // 1. Auth Validation (Code 100)
            if (apiKey == null || !apiKey.equals(configuredApiKey)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(buildErrorXml(convId, "100", "Auth Error", "Invalid or missing X-API-Key credentials."));
            }

            // 2. Schema Validation (Code 400)
            var msisdnNode = doc.getElementsByTagNameNS("*", "SubscriberMsisdn").item(0);
            var amountNode = doc.getElementsByTagNameNS("*", "Amount").item(0);
            var planNode = doc.getElementsByTagNameNS("*", "PlanId").item(0);

            if (msisdnNode == null || amountNode == null || planNode == null) {
                return ResponseEntity.badRequest().body(buildErrorXml(convId, "400", "Schema Error", "Mandatory elements (SubscriberMsisdn/Amount/PlanId) missing."));
            }

            String msisdn = msisdnNode.getTextContent();
            double amount;
            try {
                amount = Double.parseDouble(amountNode.getTextContent());
            } catch (NumberFormatException nfe) {
                return ResponseEntity.badRequest().body(buildErrorXml(convId, "400", "Schema Error", "Amount must be a valid numeric format."));
            }
            String planId = planNode.getTextContent();

            // 3. Database Execution & Validation (Code 300)
            if (jdbcTemplate != null) {
                try {
                    String checkSql = "SELECT id, balance FROM subscribers WHERE msisdn = ?";
                    Map<String, Object> subscriber = jdbcTemplate.queryForMap(checkSql, msisdn);
                    double currentBal = ((Number) subscriber.get("balance")).doubleValue();

                    String refNum = "TXN-" + System.currentTimeMillis();
                    jdbcTemplate.update("UPDATE subscribers SET balance = balance + ?, updated_at = NOW() WHERE msisdn = ?", amount, msisdn);
                    jdbcTemplate.update("INSERT INTO recharge_transactions (conv_id, msisdn, plan_id, amount, status, txn_ref) VALUES (?, ?, ?, ?, ?, ?)",
                            convId, msisdn, planId, amount, "SUCCESS", refNum);

                    log.info("DB Updated successfully. MSISDN: {}, New Balance: {}", msisdn, (currentBal + amount));
                    return ResponseEntity.ok(buildSuccessXml(convId, refNum, msisdn, amount, planId));

                } catch (EmptyResultDataAccessException e) {
                    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(buildErrorXml(convId, "300", "Data Error", "Subscriber MSISDN " + msisdn + " not registered in database."));
                }
            } else {
                if (msisdn.length() != 10 || !msisdn.matches("\\d+")) {
                    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(buildErrorXml(convId, "300", "Data Error", "Subscriber MSISDN must be 10 digits."));
                }
                return ResponseEntity.ok(buildSuccessXml(convId, "TXN-" + System.currentTimeMillis(), msisdn, amount, planId));
            }

        } catch (Exception e) {
            log.error("Execution runtime error", e);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(buildErrorXml(convId, "200", "Service Unavailable", "Backend Service/DB Fault: " + e.getMessage()));
        } finally {
            MDC.clear();
        }
    }

    // ==========================================
    // 2. BALANCE ENDPOINT (/balance)
    // ==========================================
    @PostMapping(value = "/balance", consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.ALL_VALUE}, produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> checkBalance(@RequestBody(required = false) String xmlPayload,
                                               @RequestHeader(value = "X-Conversation-ID", required = false) String headerConvId,
                                               @RequestHeader(value = "X-API-Key", required = false) String apiKey) {
        String convId = headerConvId;

        if (xmlPayload == null || xmlPayload.isBlank()) {
            return ResponseEntity.badRequest().body(buildErrorXml(convId, "400", "Schema Error", "Empty XML payload."));
        }

        try {
            Document doc = parseXml(xmlPayload);
            if (convId == null || convId.isEmpty()) {
                var node = doc.getElementsByTagNameNS("*", "ConversationId").item(0);
                convId = (node != null) ? node.getTextContent() : "CONV-" + UUID.randomUUID().toString().substring(0, 8);
            }

            MDC.put("conv-id", convId);

            if (apiKey == null || !apiKey.equals(configuredApiKey)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(buildErrorXml(convId, "100", "Auth Error", "Invalid or missing X-API-Key."));
            }

            var msisdnNode = doc.getElementsByTagNameNS("*", "SubscriberMsisdn").item(0);
            if (msisdnNode == null) {
                return ResponseEntity.badRequest().body(buildErrorXml(convId, "400", "Schema Error", "SubscriberMsisdn tag missing."));
            }

            String msisdn = msisdnNode.getTextContent();

            if (jdbcTemplate != null) {
                try {
                    String sql = "SELECT balance, daily_data, plan_validity, active_plan FROM subscribers WHERE msisdn = ?";
                    Map<String, Object> sub = jdbcTemplate.queryForMap(sql, msisdn);

                    double bal = ((Number) sub.get("balance")).doubleValue();
                    String data = (String) sub.get("daily_data");
                    String validity = String.valueOf(sub.get("plan_validity"));
                    String plan = (String) sub.get("active_plan");

                    String balanceResponse = String.format("""
                        <?xml version="1.0" encoding="UTF-8"?>
                        <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tel="http://stelcom.local/telecom">
                            <soapenv:Header>
                                <tel:ConversationId>%s</tel:ConversationId>
                                <tel:ResponseTimestamp>%s</tel:ResponseTimestamp>
                            </soapenv:Header>
                            <soapenv:Body>
                                <tel:BalanceResponse>
                                    <tel:Status>SUCCESS</tel:Status>
                                    <tel:StatusCode>200</tel:StatusCode>
                                    <tel:SubscriberMsisdn>%s</tel:SubscriberMsisdn>
                                    <tel:TalktimeBalance currency="INR">%.2f</tel:TalktimeBalance>
                                    <tel:DailyDataRemaining>%s</tel:DailyDataRemaining>
                                    <tel:PlanValidity>%s</tel:PlanValidity>
                                    <tel:Message>Active Plan: %s (Valid till %s)</tel:Message>
                                </tel:BalanceResponse>
                            </soapenv:Body>
                        </soapenv:Envelope>
                        """, convId, Instant.now().toString(), msisdn, bal, data, validity, plan, validity);

                    return ResponseEntity.ok(balanceResponse);

                } catch (EmptyResultDataAccessException e) {
                    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(buildErrorXml(convId, "300", "Data Error", "Subscriber " + msisdn + " not found in DB."));
                }
            } else {
                return ResponseEntity.ok(String.format("""
                    <?xml version="1.0" encoding="UTF-8"?>
                    <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tel="http://stelcom.local/telecom">
                        <soapenv:Header>
                            <tel:ConversationId>%s</tel:ConversationId>
                            <tel:ResponseTimestamp>%s</tel:ResponseTimestamp>
                        </soapenv:Header>
                        <soapenv:Body>
                            <tel:BalanceResponse>
                                <tel:Status>SUCCESS</tel:Status>
                                <tel:StatusCode>200</tel:StatusCode>
                                <tel:SubscriberMsisdn>%s</tel:SubscriberMsisdn>
                                <tel:TalktimeBalance currency="INR">142.50</tel:TalktimeBalance>
                                <tel:DailyDataRemaining>1.25 GB / 1.5 GB</tel:DailyDataRemaining>
                                <tel:PlanValidity>2026-09-15</tel:PlanValidity>
                                <tel:Message>Active Plan: Unlimited 1.5GB/Day</tel:Message>
                            </tel:BalanceResponse>
                        </soapenv:Body>
                    </soapenv:Envelope>
                    """, convId, Instant.now().toString(), msisdn));
            }

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(buildErrorXml(convId, "200", "Service Unavailable", "DB Error: " + e.getMessage()));
        } finally {
            MDC.clear();
        }
    }

    private Document parseXml(String xmlPayload) throws Exception {
        DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
        dbFactory.setNamespaceAware(true);
        DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
        return dBuilder.parse(new InputSource(new StringReader(xmlPayload)));
    }

    private String buildSuccessXml(String convId, String refNum, String msisdn, double amount, String planId) {
        return String.format("""
            <?xml version="1.0" encoding="UTF-8"?>
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tel="http://stelcom.local/telecom">
                <soapenv:Header>
                    <tel:ConversationId>%s</tel:ConversationId>
                    <tel:ResponseTimestamp>%s</tel:ResponseTimestamp>
                </soapenv:Header>
                <soapenv:Body>
                    <tel:RechargeResponse>
                        <tel:Status>SUCCESS</tel:Status>
                        <tel:StatusCode>200</tel:StatusCode>
                        <tel:TransactionRef>%s</tel:TransactionRef>
                        <tel:SubscriberMsisdn>%s</tel:SubscriberMsisdn>
                        <tel:RechargedAmount currency="INR">%.2f</tel:RechargedAmount>
                        <tel:Message>Recharge pack %s activated successfully.</tel:Message>
                    </tel:RechargeResponse>
                </soapenv:Body>
            </soapenv:Envelope>
            """, convId, Instant.now().toString(), refNum, msisdn, amount, planId);
    }

    private String buildErrorXml(String convId, String code, String type, String msg) {
        return String.format("""
            <?xml version="1.0" encoding="UTF-8"?>
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tel="http://stelcom.local/telecom">
                <soapenv:Header>
                    <tel:ConversationId>%s</tel:ConversationId>
                    <tel:ResponseTimestamp>%s</tel:ResponseTimestamp>
                </soapenv:Header>
                <soapenv:Body>
                    <tel:ErrorResponse>
                        <tel:Status>FAILED</tel:Status>
                        <tel:ErrorCode>%s</tel:ErrorCode>
                        <tel:ErrorType>%s</tel:ErrorType>
                        <tel:ErrorMessage>%s</tel:ErrorMessage>
                    </tel:ErrorResponse>
                </soapenv:Body>
            </soapenv:Envelope>
            """, convId != null ? convId : "UNKNOWN", Instant.now().toString(), code, type, msg);
    }
}