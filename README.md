# J-Billing — Jewellery Billing System

A generic, multi-shop billing system for jewellery shops.
**React + Tailwind CSS (JavaScript only)** frontend and **Java Spring Boot (Maven)** backend.

## Features

- **Sign up / login** with mobile or email + password (JWT). Every shop's data is fully private.
- **Shop profile**: shop name, tagline, address, GSTIN, PAN, BIS licence, phone, bank, UPI, logo and signature. All of it prints on every bill.
- **Settings**
  - Today's rates: Gold 24K/22K/18K/14K, Silver, Platinum (with auto-calculate from 24K)
  - GST on/off, GST %, default CGST+SGST or IGST, HSN codes
  - Default making charge (majuri): % of metal, ₹ per gram, or fixed; hallmark charge
  - Invoice prefix and next number, round off, HUID, old gold exchange, amount in words, bank/QR, signature
  - 4 bill templates (Royal, Classic, Modern, Minimal) + accent colour, with live preview
  - Terms & conditions and footer note
- **New bill**
  - Customer search (auto-saves customers by mobile)
  - Gold/Silver/Platinum selection with purity; rate auto-fills from Settings
  - Gross/stone/net weight, making charges, stone & hallmark charges, HUID, pieces
  - Quick-add presets (Ring, Chain, Necklace…), duplicate item
  - Old gold/silver exchange with deduction %
  - Discount, CGST/SGST/IGST/No-GST, round-off, live totals
  - Payment mode, partial payment and balance due
  - `Ctrl + S` to save
- **Print & share**
  - Print (A4), download PDF
  - Send to the customer on WhatsApp, with a bill summary and link
  - Native share on mobile (sends the PDF file)
  - **Public bill link**: the customer opens `/bill/<secret>` without logging in to view, print or download
  - UPI "Scan to Pay" QR on the bill
- **Dashboard**: today's and month's sales, metal sold, GST collected, outstanding, 7-day chart, recent bills
- **Invoices**: search, date and status filters, record payments, edit, delete, CSV export
- **Customers**: add/edit, purchase history, WhatsApp

## Run it

### 1. Backend (port 8080)

Requires JDK 17+. On Windows, simply double-click **`backend/start-backend.cmd`**, or:

```bash
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

By default it uses an **H2 file database** (`backend/database/`), so nothing needs to be installed.

**Use MySQL instead:** edit `backend/src/main/resources/application-mysql.properties`, then run:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql
```

Change `app.jwt.secret` in `application.properties` before going to production.

### 2. Frontend (port 5173)

```bash
npm install
npm run dev
```

Open http://localhost:5173, create your shop account, fill in the profile, then the settings, and start billing.
Vite forwards `/api` calls to the backend on port 8080 (see `vite.config.js`).

## Bill calculation

```
Net Wt      = Gross Wt − Stone Wt
Metal Value = Net Wt × Rate/g
Making      = % of Metal Value | Net Wt × ₹/g | Fixed
Item Amount = Metal + Making + Stone ₹ + Hallmark ₹
Taxable     = Σ Items − Discount
GST         = Taxable × GST%   (CGST + SGST split equally, or IGST)
Grand Total = Taxable + GST − Old Gold Exchange (± round off)
```

The browser shows totals live, and the server recalculates everything again when the bill is saved.

## Project layout

```
backend/                       Spring Boot (Maven)
  src/main/java/com/jbilling/
    config/      JWT, security, CORS
    entity/      User, ShopProfile, BillingSettings, Customer, Invoice, InvoiceItem, ExchangeItem
    repository/  Spring Data JPA
    service/     Auth, Shop, Invoice (calculation), Dashboard
    controller/  REST API (/api/...)
  src/main/resources/application.properties
src/                           React app
  pages/        Login, Signup, Dashboard, InvoiceEditor, InvoiceView, PublicBill, Invoices, Customers, Profile, Settings
  components/   Layout, UI kit, InvoiceTemplate, BillActions
  lib/          api, calc, format, share, templates
```

## Mobile app (React Native)

An Android and iOS app (Expo, plain JavaScript) lives in [`mobile/`](mobile/). It uses the same backend and account. See [mobile/README.md](mobile/README.md) for setup: `cd mobile && npm install && npx expo start`, then scan the QR code with Expo Go.

## Deploy the backend on Render

The backend is deployed as a **Docker** service (Render has no native Java runtime) with a **PostgreSQL** database. The default H2 file database would be wiped on every deploy.

1. **Create the database**: Render → New → **PostgreSQL**, in the same region as the web service. After it's created, copy its **Internal Database URL**.
2. **Create the web service**: Render → New → **Web Service** → this repo:
   - Language: **Docker**
   - Branch: `master`
   - Root Directory: `backend`
   - Dockerfile Path: `./Dockerfile`
   - Health Check Path: `/api/public/health`
3. **Environment variables**:
   | Key | Value |
   |-----|-------|
   | `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | **MySQL** (recommended): your database details. Optional `DB_PARAMS`, e.g. `sslMode=REQUIRED` if your host needs SSL. |
   | `DATABASE_URL` | *alternative*: one URL, `mysql://user:password@host:3306/dbname` (or `postgresql://…`). Special characters in the password must be URL-encoded (`@` → `%40`, `#` → `%23`). |
   | *(neither)* | Database is stored as files in `/app/database` (`DB_DIR`). **On the free plan this is wiped on every restart**, so use it for testing only. |
   | `APP_JWT_SECRET` | a long random string (40+ characters) |
   | `APP_CORS_ALLOWED_ORIGINS` | URL(s) of the web app, comma separated, e.g. `https://j-billing-web.onrender.com` |
   (`SPRING_PROFILES_ACTIVE=prod` is already set in the Dockerfile.)
4. Deploy, then open `https://<your-service>.onrender.com/api/public/health`. It should return `{"status":"UP"}`.
5. Point the apps at it:
   - Web: build with `VITE_API_URL=https://<your-service>.onrender.com/api`
   - Mobile: More → Server → `https://<your-service>.onrender.com`

Note: the free instance sleeps after 15 minutes without traffic, and the first request after that takes about a minute.
