# STelcoM (Subscriber & Telecom Recharge Management Engine)

STelcoM is a production-grade, enterprise 3-tier telecom recharge and subscriber management platform engineered with high observability, standard domain error structures, and full CRUD subscriber capabilities.

---

## 🚀 Key Features

* **Enterprise SOAP/XML Gateway**: Native XML request and response processing for telecom operations with standard envelope validation.
* **Full CRUD Subscriber Management**: Complete subscriber lifecycle operations (Register, Query, Update balance/plans, and Delete) through dedicated administrative REST endpoints.
* **Operations Hub UI**: Modern single-page interface with a modular sidebar, XML gateway payload inspector, live subscriber registry modal, and latency metrics.
* **5G Core Diagnostics & Simulator**: Dedicated tools to simulate SIM HLR status checks, real-time PCRF data quota consumption, and deliberate fault injections (Auth, Data, Schema).
* **MDC Distributed Tracing**: Automated correlation tracking (`X-Conversation-ID` / `conv-id`) across every request lifecycle for log aggregation pipelines.
* **Telecom Domain Error Codes**:
  * `100`: Authentication / Authorization Failure (`X-API-Key`)
  * `200`: Service Unavailable / Database Fault
  * `300`: Data & Business Validation Error (Invalid MSISDN / Unregistered User)
  * `400`: Schema / Payload Syntax Validation Error
* **Real-time Persistence**: Dynamic balance management and transaction audit logging backed by PostgreSQL 15 and HikariCP connection pooling.
* **Cloud-Ready**: Fully containerized multi-stage Docker builds configured for deployment behind API Gateways and Nginx reverse proxies.

---

## 🛠️ Tech Stack

| Layer | Technology |
| --- | --- |
| **Frontend** | HTML5, Tailwind CSS, Vanilla JavaScript (Fetch API, XML DOM Parser) |
| **Backend** | Java 17, Spring Boot 3.2.x, Spring JDBC (`JdbcTemplate`), HikariCP |
| **Database** | PostgreSQL 15 (with H2 fallback support for tests) |
| **Gateway & Proxy** | API Gateway, Nginx Reverse Proxy |
| **Observability** | SLF4J + MDC Logging, Spring Boot Actuator (`/actuator/health`, `/actuator/metrics`) |

---

## 📁 Repository Structure

```text
stelcom/
├── backend/
│   ├── src/
│   │   └── main/
│   │       ├── java/com/stelcom/recharge/
│   │       │   ├── TelecomApplication.java          # Spring Boot main entrypoint
│   │       │   ├── TelecomController.java           # Core SOAP/XML transaction controller
│   │       │   ├── StelcomAdminController.java      # Subscriber CRUD & Admin REST APIs
│   │       │   ├── StelcomServicesController.java   # 5G SIM diagnostics & analytics APIs
│   │       │   └── CorsConfig.java                  # Global CORS configuration
│   │       └── resources/
│   │           ├── application.properties           # App and database configuration
│   │           └── schema.sql                       # DDL schema and seed subscriber records
│   ├── pom.xml                                      # Maven dependencies
│   └── Dockerfile                                   # Multi-stage backend build
├── frontend/
│   ├── index.html                                   # Single-page operations hub
│   ├── nginx.conf                                   # Nginx reverse proxy configuration
│   └── Dockerfile                                   # Nginx static server container
├── docker-compose.yaml                              # Multi-container orchestration
└── README.md

```

---

## 📡 API Specifications

### 1. Execute Recharge (SOAP/XML)

* **Endpoint**: `POST /api/telecom/recharge`
* **Headers**:
* `Content-Type`: `application/xml`
* `X-Conversation-ID`: `CONV-YYYYMMDD-HHMMSS-XXX`
* `X-API-Key`: `stelcom-secret-key-9988`

* **Request Payload**:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="[http://schemas.xmlsoap.org/soap/envelope/](http://schemas.xmlsoap.org/soap/envelope/)" xmlns:tel="[http://stelcom.local/telecom](http://stelcom.local/telecom)">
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

### 2. Check Subscriber Balance (SOAP/XML)

* **Endpoint**: `POST /api/telecom/balance`
* **Headers**:
* `Content-Type`: `application/xml`
* `X-Conversation-ID`: `CONV-YYYYMMDD-HHMMSS-XXX`
* `X-API-Key`: `stelcom-secret-key-9988`

* **Request Payload**:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="[http://schemas.xmlsoap.org/soap/envelope/](http://schemas.xmlsoap.org/soap/envelope/)" xmlns:tel="[http://stelcom.local/telecom](http://stelcom.local/telecom)">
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

### 3. Subscriber Administration (REST)

| Method | Endpoint | Description | Sample Request Body |
| --- | --- | --- | --- |
| `GET` | `/api/admin/ping` | Health and database connectivity check | *None* |
| `GET` | `/api/admin/subscribers` | List all registered subscribers | *None* |
| `POST` | `/api/admin/subscribers` | Onboard a new subscriber | `{"msisdn": "9876543210", "subscriber_name": "John Doe", "balance": 100.0, "daily_data": "1.5 GB / 1.5 GB", "active_plan": "UNLTD_28D_1.5GB"}` |
| `PUT` | `/api/admin/subscribers/{msisdn}` | Update existing subscriber profile | `{"subscriber_name": "John Doe", "balance": 250.0, "daily_data": "2.0 GB / 2.0 GB", "active_plan": "UNLTD_84D_2.0GB"}` |
| `DELETE` | `/api/admin/subscribers/{msisdn}` | Delete subscriber from database | *None* |
| `GET` | `/api/admin/transactions` | Query recent audit transactions | `?limit=10` (query param) |

---

### 4. 5G Services & Diagnostics (REST)

* `GET /api/services/sim/status/{msisdn}` — Returns HLR SIM provisioning state, IMSI, and VoLTE status.
* `POST /api/services/data/consume` — Simulates real-time PCRF data usage (`{"msisdn": "9876543210", "used_mb": 500}`).
* `GET /api/services/analytics/summary` — Aggregated KPI metrics (active subscribers, total transactions, total revenue).

---

## ⚙️ Environment Variables

| Variable | Default Value | Description |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Spring Boot application port |
| `DB_URL` | `jdbc:postgresql://telecom-db:5432/stelcom_db` | PostgreSQL JDBC connection URL |
| `DB_USER` | `stelcom_admin` | Database username |
| `DB_PASSWORD` | `StelcomSecurePass2026` | Database password |
| `GATEWAY_API_KEY` | `stelcom-secret-key-9988` | Internal Gateway authentication secret |
| `ALLOWED_ORIGINS` | `*` | CORS origin policy |

---

## 🏃 Quick Start (Local Setup)

```bash
# 1. Start full container stack
docker compose up --build -d

# 2. Access endpoints
# Frontend Dashboard: http://localhost:3000
# Backend Health:     http://localhost:8080/api/admin/ping
# Actuator Metrics:   http://localhost:8080/actuator/health

```

---
