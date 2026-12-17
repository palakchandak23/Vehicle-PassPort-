# Vehicle Passport

### A Tamper-Evident History for Used Cars — Java Full Stack

**_The meter can lie. The record can't._**

*Team Parallax*

Vehicle Passport is a tamper-evident, VIN-linked vehicle history system designed to make used-car records more trustworthy.

It creates an append-only history of vehicle mileage, service records, corrections, and supporting evidence. Instead of relying only on the dashboard reading or scattered records, buyers can view a verifiable timeline and receive an explained verdict about whether the vehicle's history is **Verified**, **Partially Verified**, or **Suspicious**.

> **This is the Java full-stack version.** The React UI and every feature are unchanged. The backend is now **Spring Boot (Java) + MySQL** — no Node.js server, no Hardhat, no Solidity.

---

## Problem

Used-car buyers often have to rely on the odometer and seller-provided records. Odometers can be rolled back, while vehicle records are usually scattered across garages, insurers, manufacturers, and inspection centres, where they are easy to lose, hide or edit.

A car's past affects its price, safety and resale value. Hidden mileage manipulation, accident/repair history and missing records can cause buyers to overpay, inherit unexpected problems, and make vehicles harder to value accurately.

Existing tools provide useful pieces (registration/history data, inspections, probability scores), but they offer only a snapshot or a single source of information. They do not provide a shared, tamper-evident, multi-source mileage timeline with evidence-based explanations.

**Who is affected:** used-car buyers, honest sellers, lenders and insurers.

### Market context

- **7M+** used cars are expected to be sold in India in FY27 (CRISIL).
- **~26%** of used-car sales go through organised players (CRISIL).

Manipulable data + fragmented records + limited verification → information asymmetry.

Vehicle Passport brings multiple records together into one tamper-evident timeline with evidence-backed investigation.

---

## Solution

Vehicle Passport works by:

- Linking vehicle records to a hashed VIN
- Allowing approved issuers to add **signed** mileage and evidence records (signed in MetaMask, verified by the Java server)
- Allowing owners to upload supporting documents such as service and insurance records
- Storing records in an **append-only, hash-chained ledger** in MySQL
- Flagging suspicious lower mileage readings instead of silently overwriting history
- Preserving corrections while keeping the original record
- Running rule-based analysis to detect rollback, history gaps and conflicting readings
- Using an AI layer to explain the verdict in simple language (with a template fallback)
- Allowing owners to share the vehicle passport through a QR/link
- Comparing up to 3 vehicles side by side (checks passed, latest verified reading, longest gap)
- Supporting ownership transfer, so the vehicle's full history moves with the car to the new owner while earlier records stay intact (a transfer fee applies, as described in the revenue model)

### What makes it different

| Differentiator | Description |
|---|---|
| **Provenance, not just history** | Every important vehicle record is tied to its source and preserved as a tamper-evident timeline, making silent changes detectable. |
| **Reconciliation, not just a score** | Records from multiple sources are cross-checked to detect contradictions, missing evidence and suspicious mileage patterns, and the verdict is explained. |
| **Evidence-backed verdicts** | The verdict links to the supporting evidence rather than showing a bare score. |

---

## Architecture

```
React UI (unchanged)  ──►  Spring Boot REST API  ──►  MySQL
   │  MetaMask signs            │                       issuers
   │  the issuer's record       ├─ LedgerService        ledger_head
   │                            ├─ Rule engine          ledger_entries (hash-chained)
   └────────────────────────    └─ Gemini explanation
```

### 1. Presentation Layer

- React + Vite + TypeScript (the original UI, untouched)
- Role-based views: **Buyer, Owner, Issuer**
- Passport, Proof Ledger, Investigation and Vehicle Comparison views
- The built UI is served by Spring Boot itself (`src/main/resources/static`), so one command runs everything

### 2. Issuer signing

- **MetaMask** signs a short, readable message for every record an issuer adds
- The browser hashes the VIN and the evidence with keccak256 (ethers.js)
- The Java server recovers the signer's address from the signature and checks it against the approved-issuer list

### 3. Ledger (replaces the Solidity smart contract)

Implemented in `LedgerService.java`. It enforces the same rules the contract did:

- Append-only vehicle records indexed by hashed VIN
- Approved-issuer access control (only approved issuers can write)
- Lower mileage readings are **flagged**, not rejected or overwritten
- Corrections link to the original record without modifying it
- Each record stores km, issuer, evidence hash, flag, signature and the **hash of the previous record**
- Full vehicle timeline can be retrieved from the API

### 4. Database — MySQL

| Table | Purpose |
|---|---|
| `issuers` | Allow-list of approved issuers (address → name) |
| `ledger_head` | One row: ledger length + hash of the newest entry (locked while writing) |
| `ledger_entries` | The append-only, hash-chained records |

Tables are created automatically at startup from `src/main/resources/schema.sql`.

### 5. Analysis Service

- Deterministic rule engine (`RuleEngine.java`) checks mileage rollback and thin / single-source history
- REST API: `GET /api/analyze/{vin}`
- Reads the ledger without modifying it

### 6. AI Explanation Layer

- **Gemini**, called from Java (`GeminiService.java`)
- Converts the rule engine's result into a simple explanation
- Falls back to a template explanation if Gemini is unavailable or no key is set
- **The rules determine the verdict; the AI only explains it**

---

## Data Flow

```
Issuer submits a record
        ↓
React UI (VIN + evidence hashed, message built)
        ↓
MetaMask (message signed)
        ↓
POST /api/records  →  Spring Boot verifies the signature + approved issuer
        ↓
LedgerService (flags lower readings, links to previous hash, saves to MySQL)
        ↓
Append-only vehicle timeline
        ↓
Rule Engine  →  AI Explanation
        ↓
Buyer / Owner (status + evidence; owner shares via QR)
```

**Privacy:** the VIN is only stored as a hash; personal data and documents stay out of the ledger.

### Integrity Verification

- In the UI, **Verify integrity** replays the flagging rules and recomputes evidence hashes.
- On the server, `GET /api/ledger/verify` replays the **entire** ledger: it recomputes every hash, checks every link to the previous record, re-checks the flagging rules and re-verifies every issuer signature.

---

## Trust Model

Vehicle Passport separates record integrity from record truth:

- **Hash-chained ledger** → makes later alteration detectable
- **Issuer allow-list + signatures** → identifies approved issuers, and proves who signed
- **Evidence hashes** → prove that referenced evidence has not changed
- **Rule engine** → detects inconsistencies
- **AI layer** → explains the detected issues

> The ledger cannot prove that an issuer's original reading is truthful. It proves that the record was not silently changed afterwards.

Note: this is a *permissioned, single-operator* ledger. It is tamper-**evident** (any edit breaks the hash chain and is reported), but it is not a decentralised public blockchain.

---

## Tech Stack

| Layer | Technologies |
|---|---|
| Frontend | React, Vite, TypeScript (unchanged) |
| Backend | Java 17+, Spring Boot 3, REST API |
| Database | MySQL 8 (JDBC via Spring `JdbcTemplate`) |
| Signing | MetaMask (ethers.js in the browser), signature verification in Java |
| AI | Gemini (with template fallback) |
| Styling | CSS |
| Development | Git, Maven |

### Project structure

```
vehicle-passport-java/
├── pom.xml                         Maven build file
├── .env.example                    copy to .env
├── reset-demo.bat / reset-demo.sh  reload the demo data
├── src/main/java/com/parallax/vehiclepassport/
│   ├── VehiclePassportApplication.java
│   ├── controller/ApiController.java     REST endpoints
│   ├── service/LedgerService.java        ledger rules (was the smart contract)
│   ├── service/AnalysisService.java      verdict + explanation
│   ├── service/GeminiService.java        Gemini call + fallback
│   ├── repository/                       all SQL (JDBC)
│   ├── rules/                            RuleEngine, SignedMessages, LedgerHasher
│   ├── crypto/                           Keccak256, MetaMask signature check
│   ├── model/                            data classes
│   └── config/                           startup seeder, CORS, error handler
├── src/main/resources/
│   ├── application.properties
│   ├── schema.sql                        MySQL tables
│   └── static/                           the built React UI
└── frontend/                             React source (only needed to change the UI)
```

---

## Setup — step by step

You do **not** need Node.js to run the project.

### 1. Install once

| What | Version | Check it |
|---|---|---|
| Java JDK | 17 or newer (21 is fine) | `java -version` |
| MySQL Server | 8.x | make sure the service is running |
| Maven | 3.9+ (or use IntelliJ IDEA, which has Maven built in) | `mvn -v` |
| MetaMask | browser extension | |
| Git | any | |

### 2. Get the code

```bash
git clone <repository-url>
cd vehicle-passport-java
```

### 3. Create your `.env` file

Copy `.env.example` to a new file named exactly `.env` (same folder):

```bash
cp .env.example .env          # Windows (cmd):  copy .env.example .env
```

Open `.env` and set your MySQL password (and, optionally, your Gemini key):

```env
DB_USER=root
DB_PASSWORD=your_mysql_password
GEMINI_API_KEY=your_api_key_here
```

> ⚠️ Never commit `.env` to GitHub. It is already listed in `.gitignore`.
> You do **not** have to create the database or any tables — the app creates the database `vehicle_passport` and all tables by itself.

### 4. Start the app

**Option A — terminal**

```bash
mvn spring-boot:run
```

**Option B — IntelliJ IDEA**

1. *File → Open* → choose the project folder (the one with `pom.xml`) → *Open as Project*.
2. Wait for Maven to finish loading.
3. Open `VehiclePassportApplication.java` and click the green ▶ next to `main`.

The first start downloads libraries (1–3 minutes). When you see `Vehicle Passport is running on http://localhost:8080` in the console, it is ready.

### 5. Open the app

Go to **http://localhost:8080**

You will see the three demo cars straight away (a rollback case, a thin-history case and a clean case).

### 6. Set up MetaMask (only for the Issuer role)

Buyers and owners need nothing. To add records as an issuer:

1. Open MetaMask → account menu → **Import account** → paste a private key from the table below.
2. Any network works. **No custom network, no ETH and no gas are needed** — MetaMask is only used to *sign*.
3. In the app open the **Issuer** view, add a record, and approve the signature request in MetaMask.

| Hardhat Account | Issuer | Address | Private key |
|---|---|---|---|
| #1 | Sunrise Hyundai | `0x70997970C51812dc3A010C7d01b50e0d17dc79C8` | `0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d` |
| #2 | Metro Maruti | `0x3C44CdDdB6a900fa2b585dd299e03d12FA4293BC` | `0x5de4111afa1a4b94908f83103eb1f1706367c2e68ca870fc3fb9a804cdab365a` |
| #3 | Prime Tata | `0x90F79bf6EB2c4f870365E785982E1f101E93b906` | `0x7c852118294e51e653712a81e05800f419141751be58f605c371e15141b007a6` |
| #4 | Raj Auto Works | `0x15d34AAf54267DB7D7c367839AAf71A00a2C6A65` | `0x47e179ec197488593b187f80a00eb0da91f1b9d0b13f8733639f19c30a34926a` |
| #5 | SafeGuard General Insurance | `0x9965507D1a55bcC2695C58ba16FB37d819B0A4dc` | `0x8b3a350cf5c34c9194ca85829a2df0ec3153be0318b5e2d3348e872092edffba` |
| #6 | TrustCheck Inspections | `0x976EA74026E726554dB657fA54763abd0C3a0aa9` | `0x92db14e403b83dfe3df233f83dfa3a0d7096f21ca9b0d6d6b8d88b2b4ec1564e` |
| #7 | AutoVerify Inspections | `0x14dC79964da2C08b23698B3D3cc7Ca32193d9955` | `0x4bbbf85ce3377467afe5d46f804f221813b2bb87f24d81f60f1fcdbf7cbf4356` |

> ⚠️ These are Hardhat's default **public** test accounts. Their keys are known to everyone. Never use them, or send real funds to them, on any live network.

### 7. Fresh demo

To wipe everything and load the three demo cars again, with the server running:

- Windows: double-click `reset-demo.bat`
- Mac/Linux: `./reset-demo.sh`

(or `curl -X POST http://localhost:8080/api/admin/reset`; in Windows PowerShell use `curl.exe`). Reset only works from the machine running the server.

### Tamper test (great for the demo)

1. Open **http://localhost:8080/api/ledger/verify** — it reports `"ok": true`.
2. In MySQL run:
   ```sql
   USE vehicle_passport;
   UPDATE ledger_entries SET km = 1 WHERE id = 5;
   ```
3. Refresh the verify URL — it now reports `"ok": false` and names the edited entry.
4. Run `reset-demo` to restore clean data.

### Troubleshooting

| Problem | Fix |
|---|---|
| `Access denied for user 'root'` | `DB_PASSWORD` in `.env` is wrong |
| `Communications link failure` | MySQL is not running |
| `Port 8080 was already in use` | Change `server.port` in `application.properties` |
| UI shows "Demo ledger (simulated)" | The backend is not running or cannot reach MySQL; read the console |
| `Not an approved issuer` | Switch MetaMask to one of the accounts in the table |
| `Signature expired` | Your computer's clock is off by more than 10 minutes |
| `.env` values ignored | The file must be named `.env` (not `.env.txt`) and sit next to `pom.xml` |

### Changing the UI (optional, needs Node.js)

```bash
cd frontend
npm install
npm run dev      # live-reload UI; /api calls are forwarded to Spring Boot on 8080
npm run build    # writes the finished UI into src/main/resources/static
```

---

## REST API

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/issuers` | Approved issuers (`address → name`) |
| GET | `/api/timeline/{vinHash}` | A vehicle's records, looked up by keccak256(VIN) |
| POST | `/api/records` | Issuer adds a signed mileage reading |
| POST | `/api/corrections` | Issuer adds a signed correction for an earlier entry |
| GET | `/api/analyze/{vin}` | Rule-engine verdict + AI explanation |
| GET | `/api/ledger/verify` | Tamper check of the whole ledger |
| POST | `/api/admin/reset` | Reload demo data (local machine only) |

---

## Screenshots

### Vehicle Passport
<img width="1263" height="677" alt="image" src="https://github.com/user-attachments/assets/f5f9fc95-cfa2-4e33-8c5f-333398c5131b" />

### Proof Ledger

<img width="1279" height="679" alt="image" src="https://github.com/user-attachments/assets/6c01eece-8484-444c-a754-6c2eb055a9f0" />

### Investigation

<img width="1279" height="677" alt="image" src="https://github.com/user-attachments/assets/074c80d4-d924-467c-b7b0-dbd9a39eb7fe" />

### Issuer View

<img width="1279" height="673" alt="image" src="https://github.com/user-attachments/assets/80c4d1c2-5c0d-459e-b013-df7d869b928f" />

### Vehicle Comparison

<img width="1279" height="680" alt="image" src="https://github.com/user-attachments/assets/15d473f2-a51f-4c92-92c2-e20fc95243fd" />

---

## Example Use Case

Rahul is buying a 2019 used car. The dashboard shows **55,310 km**. He scans the seller's QR and finds an attested 2023 inspection record showing **71,800 km**.

The system detects the inconsistency, marks the mileage history as **Suspicious**, and links Rahul to the supporting record. He can renegotiate the price or walk away from the purchase, and in this case he avoids overpaying.

### Before vs After

| Before | After |
|---|---|
| Trusting the dashboard and the seller's word | AI flags inconsistencies and links the verdict to supporting evidence |
| Service bills, inspection reports and insurance records are stored across different sources | Available records are organised into a single VIN-linked timeline |
| Paper documents and digital entries may be altered or difficult to cross-check | Append-only: lower readings are flagged, original kept |

---

## Team

**Team Name:** Parallax

**Team Members:**

- Palak Chandak
- Sanskruti Karwa
- Shreya R
- Mehek Shaha
