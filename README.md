# STelcoM (Subscriber & Telecom Recharge Management Engine)

STelcoM is a production-grade, enterprise 3-tier telecom recharge and subscriber management application built with high observability, robust security, and cloud-native Kubernetes standards.

---

## 🚀 Key Features

- **Enterprise SOAP/XML Engine**: Native XML request/response processing for telecom transactions with standard schema validation.
- **MDC-based Distributed Tracing**: Automated correlation ID (`X-Conversation-ID` / `conv-id`) tracking across every request lifecycle for OpenSearch/Splunk log ingestion.
- **Standard Error Handling**: Categorized 3-digit telecom domain error codes:
  - `100`: Authentication / Authorization Error (`X-API-Key`)
  - `200`: Service Unavailable / Database Fault
  - `300`: Data / Business Validation Error (Unregistered MSISDN / Invalid format)
  - `400`: Schema / Missing Element Validation Error
- **Real-time Persistence**: Dynamic balance updates and transaction audit trails using PostgreSQL 15 & HikariCP pooling.
- **Chaos & Fault Injection Simulator**: Built-in test playground for simulating real-world telecom failure scenarios.
- **Cloud-Native & Production-Ready**: Pre-configured for Kubernetes deployment (Gateway API `HTTPRoute`, Multi-stage Docker builds, Health Actuators).

---

## 🛠️ Tech Stack

| Layer | Technology |
| --- | --- |
| **Frontend** | HTML5, Tailwind CSS, JavaScript (Fetch API, XML DOM Parser) |
| **Backend** | Java 17, Spring Boot 3.2.x, Spring JDBC (JdbcTemplate), HikariCP |
| **Database** | PostgreSQL 15 (with H2 compatibility layer for local tests) |
| **Gateway & Ingress** | Kubernetes Gateway API (`HTTPRoute`), Nginx Reverse Proxy |
| **Observability** | SLF4J + MDC Logging, Spring Boot Actuator (`/actuator/health`, `/actuator/metrics`) |

---

## 📁 Repository Structure

```text
stelcom/
├── backend/
│   ├── src/
│   │   └── main/
│   │       ├── java/com/stelcom/recharge/
│   │       │   ├── TelecomApplication.java       # Spring Boot main entrypoint
│   │       │   ├── TelecomController.java        # Core SOAP/XML REST controller
│   │       │   └── CorsConfig.java               # Global CORS configuration
│   │       └── resources/
│   │           ├── application.properties        # App & DB configuration
│   │           └── schema.sql                    # DDL and seed subscribers data
│   ├── pom.xml                                   # Maven dependencies
│   └── Dockerfile                                # Multi-stage backend build
├── frontend/
│   ├── index.html                                # Single-page Tailwind operations hub
│   └── Dockerfile                                # Nginx-based frontend container
├── docker-compose.yaml                           # Local multi-container stack definition
└── README.md
```

---

## 📡 API Specifications

### 1. Execute Recharge

- **Endpoint**: `POST /api/telecom/recharge`
- **Headers**:
  - `Content-Type`: `application/xml`
  - `X-Conversation-ID`: `CONV-YYYYMMDD-HHMMSS-XXX`
  - `X-API-Key`: `stelcom-secret-key-9988`
- **Request Payload**:

  ```xml
  <?xml version="1.0" encoding="UTF-8"?>
  <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tel="http://stelcom.local/telecom">
      <soapenv:Header>
          <tel:ConversationId>CONV-20260818-001</tel:ConversationId>
          <tel:Timestamp>2026-08-18T05:00:00Z</tel:Timestamp>
          <tel:ApiKey>stelcom-secret-key-9988</tel:ApiKey>
      </soapenv:Header>
      <soapenv:Body>
          <tel:RechargeRequest>
              <tel:SubscriberMsisdn>9876543210</tel:SubscriberMsisdn>
              <tel:PlanId>UNLTD_28D_1.5GB</tel:PlanId>
              <tel:Amount currency="INR">299.00</tel:Amount>
          </tel:RechargeRequest>
      </soapenv:Body>
  </soapenv:Envelope>
  ```

---

### 2. Check Subscriber Balance

- **Endpoint**: `POST /api/telecom/balance`
- **Headers**:
  - `Content-Type`: `application/xml`
  - `X-Conversation-ID`: `CONV-YYYYMMDD-HHMMSS-XXX`
  - `X-API-Key`: `stelcom-secret-key-9988`
- **Request Payload**:

  ```xml
  <?xml version="1.0" encoding="UTF-8"?>
  <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tel="http://stelcom.local/telecom">
      <soapenv:Header>
          <tel:ConversationId>CONV-20260818-002</tel:ConversationId>
          <tel:Timestamp>2026-08-18T05:00:00Z</tel:Timestamp>
          <tel:ApiKey>stelcom-secret-key-9988</tel:ApiKey>
      </soapenv:Header>
      <soapenv:Body>
          <tel:BalanceQueryRequest>
              <tel:SubscriberMsisdn>9876543210</tel:SubscriberMsisdn>
          </tel:BalanceQueryRequest>
      </soapenv:Body>
  </soapenv:Envelope>
  ```

---

## ⚙️ Environment Variables

| Variable | Default Value | Description |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Spring Boot listening port |
| `DB_URL` | `jdbc:postgresql://telecom-db:5432/stelcom_db` | PostgreSQL JDBC connection URL |
| `DB_USER` | `stelcom_admin` | Database username |
| `DB_PASSWORD` | `StelcomSecurePass2026` | Database password |
| `GATEWAY_API_KEY` | `stelcom-secret-key-9988` | Internal Gateway authentication key |
| `ALLOWED_ORIGINS` | `*` | Allowed CORS origins for browser clients |

---

## 🏃 Quick Start (Local Docker)

```bash
# 1. Build and run all services
docker compose up --build -d

# 2. Access the Applications
# Frontend UI: http://localhost:3000
# Backend API: http://localhost:8080/actuator/health
```
