# 💳 Wallet & Money Transfer System

A backend application that simulates a digital wallet system with secure authentication, wallet management, money transfers, payment processing, and transaction reconciliation.

The project focuses on real-world fintech backend concepts such as **double-entry ledger accounting, idempotency, concurrency control, transaction management, and payment failure handling**.

---

## 🚀 Features

### 🔐 Authentication & Security
- User registration and login.
- JWT-based authentication.
- Password encryption using BCrypt.
- Protected REST APIs.

### 💰 Wallet Management
- Automatic wallet creation during registration.
- Check wallet balance.
- Add money through a simulated payment gateway.
- Uses `BigDecimal` for accurate monetary calculations.

### 🔄 Money Transfer
- Transfer money between registered users.
- Transfer using recipient email or phone number.
- Atomic debit and credit operations.
- Prevents negative wallet balances.
- Double-entry ledger accounting.

### 🛡️ Transaction Safety
- Idempotency key support to prevent duplicate transactions.
- Optimistic locking using `@Version`.
- Database row-level locking.
- Consistent wallet updates using database transactions.

### 🏦 Payment Gateway Simulation
- Separate mock payment gateway application.
- Simulates successful, failed, pending, and delayed payment responses.
- Supports payment status verification.
- Does not process real payments.

### 🔁 Transaction Reconciliation
- Scheduled reconciliation of pending add-money transactions.
- Checks payment status with the mock gateway.
- Updates transactions based on the final gateway status.
- Handles uncertain payment responses safely.

### 📊 Transaction Rules
- Per-transaction amount limit.
- Daily outgoing transaction limit.
- Minimum wallet balance validation.
- Configurable transaction rules stored in the database.

---

## 🛠️ Tech Stack

| Technology | Purpose |
|---|---|
| Java 21 | Backend programming |
| Spring Boot 4 | Application framework |
| Spring Security | Application security |
| JWT | Authentication |
| Spring Data JPA | Database operations |
| Hibernate | ORM |
| PostgreSQL | Relational database |
| Flyway | Database migrations |
| Maven | Dependency management |
| RestClient | HTTP communication |
| JUnit 5 | Unit testing |
| Mockito | Mocking dependencies |
| AssertJ | Test assertions |
| Swagger / OpenAPI | API documentation |

---

## 🏗️ Project Architecture

This project contains two independent Spring Boot applications.

1. **wallet-service:** Main application responsible for users, wallets, transactions, ledger entries, and business logic.
2. **mock-gateway:** Simulates an external payment provider and maintains payment statuses in memory.

> This is not a microservices architecture. The mock gateway represents an external payment provider for simulation purposes.

```mermaid
flowchart TD
    A[Client / API Request] --> B[Wallet Service]
    B --> C[Spring Security + JWT]
    C --> D[Controllers]
    D --> E[Service Layer]
    E --> F[(PostgreSQL Database)]
    E --> G[Mock Payment Gateway]
    G --> H[Payment Status Response]
    H --> E
    I[Scheduled Reconciliation] --> E
    I --> G
```

---

## 📁 Project Structure

```text
WalletSystem/
│
├── wallet-service/
│   └── src/main/java/
│       └── .../
│           ├── auth/
│           ├── user/
│           ├── wallet/
│           ├── transaction/
│           ├── transfer/
│           ├── ledger/
│           ├── gateway/
│           ├── reconciliation/
│           ├── rules/
│           └── config/
│
├── mock-gateway/
│   └── src/main/java/
│       └── .../
│           ├── controller/
│           ├── service/
│           ├── config/
│           └── dto/
│
└── README.md
```

---

## 🗄️ Database Design

The application uses PostgreSQL as its primary database.

| Table | Responsibility |
|---|---|
| `users` | Stores user information |
| `wallets` | Stores wallet details and balances |
| `transactions` | Stores transaction records and statuses |
| `ledger_entries` | Stores debit and credit ledger entries |
| `transfer_rules` | Stores transaction limits and rules |
| `bank_accounts` | Stores linked bank account information |

### 📒 Double-Entry Ledger

Every successful money movement creates corresponding debit and credit ledger entries.

For example, when User A transfers ₹500 to User B:

- User A's wallet is debited by ₹500.
- User B's wallet is credited by ₹500.
- Two corresponding ledger entries are created.

Both wallet updates happen within a single database transaction to maintain consistency.

---

## 🔑 Important Backend Concepts Implemented

### 1. Idempotency

Idempotency prevents duplicate transactions when clients retry the same request.

The client sends an `Idempotency-Key` with the request. The application uses a database uniqueness constraint to prevent duplicate processing.

### 2. Double-Entry Accounting

Every successful money movement records both debit and credit entries in the ledger.

This helps maintain an auditable record of wallet movements.

### 3. Concurrency Control

The application uses:

- Optimistic locking with `@Version`.
- Database row-level locking.
- Consistent wallet locking order during transfers.

These mechanisms help prevent race conditions and concurrent balance updates.

### 4. Transaction Management

Money movement operations use database transactions to ensure that related updates succeed or roll back together.

### 5. Payment Reconciliation

A scheduled job periodically checks pending add-money transactions with the mock gateway.

This helps resolve cases where the payment response is delayed or uncertain.

---

## 🔌 API Endpoints

### 🔐 Authentication APIs

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/auth/register` | Register a new user |
| POST | `/api/auth/login` | Authenticate user and generate JWT |

### 💰 Wallet APIs

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/wallet` | Get wallet details and balance |
| POST | `/api/wallet/add-money` | Add money through mock gateway |

### 🔄 Transfer APIs

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/transfers` | Transfer money to another user |

### 🏦 Mock Gateway APIs

| Method | Endpoint | Description |
|---|---|---|
| POST | `/mock/payments/charge` | Initiate simulated payment |
| GET | `/mock/payments/{gatewayRef}` | Check payment using gateway reference |
| GET | `/mock/payments/by-order/{orderId}` | Check payment using order ID |

---

## ⚙️ Getting Started

### 📌 Prerequisites

Make sure you have installed:

- Java 21
- Maven
- PostgreSQL
- Git

### 1️⃣ Clone the Repository

```bash
git clone <YOUR_GITHUB_REPOSITORY_URL>
cd WalletSystem
```

### 2️⃣ Create PostgreSQL Database

Create a database named:

```sql
CREATE DATABASE wallet_db;
```

Configure your database credentials in the environment variables.

### 3️⃣ Configure Environment Variables

| Variable | Description |
|---|---|
| `DB_USERNAME` | PostgreSQL username |
| `DB_PASSWORD` | PostgreSQL password |
| `JWT_SECRET` | Secret key for JWT signing (at least 32 characters) |
| `GATEWAY_BASE_URL` | Mock gateway URL |

Example:

```properties
DB_USERNAME=wallet_app
DB_PASSWORD=your_password
JWT_SECRET=your_secret_key_of_at_least_32_characters
GATEWAY_BASE_URL=http://localhost:8081
```

### 4️⃣ Run the Applications

Start the applications in this order:

**First: Start Mock Gateway**

Run the `mock-gateway` Spring Boot application.

It runs on:

```text
http://localhost:8081
```

**Second: Start Wallet Service**

Run the `wallet-service` Spring Boot application.

It runs on:

```text
http://localhost:8080
```

Flyway automatically manages database migrations when the wallet service starts.

---

## 📖 API Documentation

Swagger UI is available at:

```text
http://localhost:8080/swagger-ui.html
```

Use Swagger to explore and test the available REST APIs.

---

## 🧪 Testing

The project uses JUnit 5, Mockito, and AssertJ for unit testing.

Test coverage includes:

- Wallet operations.
- Idempotency key handling.
- Reference ID generation.
- Transaction rules.
- Add-money service.
- Money transfer service.
- Pending transaction reconciliation.
- Mock payment gateway.

**Testing status:** Unit tests have been written for the major service components. Some test execution and final verification are still pending. Integration testing and automated database concurrency testing are also future tasks.

---

## 🛣️ Future Enhancements

- [ ] Implement wallet withdrawal and payout functionality.
- [ ] Add transaction history and wallet statements.
- [ ] Implement bank account management APIs.
- [ ] Add admin functionality.
- [ ] Implement refresh token functionality.
- [ ] Add rate limiting.
- [ ] Introduce Redis for distributed idempotency.
- [ ] Dockerize the applications.
- [ ] Deploy the application.

---

## ⚠️ Disclaimer

This project is developed for learning and demonstration purposes.

The mock payment gateway simulates payment provider behaviour. **No real money is transferred or processed.**

---

## 👨‍💻 Author

**Dishila Mewada**

GitHub: [Dishikamewada-01](https://github.com/Dishikamewada-01)

---

⭐ If you find this project interesting, feel free to explore the repository!
