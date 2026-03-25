# GenApp React - Customer Menu

React + Express conversion of the CICS GenApp customer menu (SSMAPC1 BMS screen / LGTESTC1 controller program).

## Prerequisites

- Node.js 18+

## Install

```bash
cd react-app
npm run install:all
```

## Run

```bash
npm start
```

This starts:
- **Backend** on http://localhost:3001
- **Frontend** on http://localhost:5173

## COBOL-to-React Mapping

| Original COBOL / BMS       | React Equivalent                         | REST API                        |
| --------------------------- | ---------------------------------------- | ------------------------------- |
| SSMAPC1 (BMS Map)          | `CustomerMenu.jsx`                       | —                               |
| Option 1 — LGICUS01        | `CustomerInquiry.jsx`                    | `GET /api/customers/:id`        |
| Option 2 — LGACUS01        | `CustomerAdd.jsx`                        | `POST /api/customers`           |
| Option 4 — LGUCUS01        | `CustomerUpdate.jsx`                     | `PUT /api/customers/:id`        |
| —                           | (Enhancement) Browse all customers       | `GET /api/customers`            |

## API Endpoints

### GET /api/customers
List all customers.

### GET /api/customers/:id
Inquiry — retrieve a customer by number. Returns 404 with `{ error: "No data was returned." }` if not found.

### POST /api/customers
Add a new customer. Body: `{ firstName, lastName, dateOfBirth, houseName, houseNumber, postcode, phoneHome, phoneMobile, emailAddress }`. Postcode is uppercased before insert. Returns `{ customerNumber, message: "New Customer Inserted" }`.

### PUT /api/customers/:id
Update an existing customer. Same body as POST. Postcode is uppercased before update. Returns `{ customerNumber, message: "Customer details updated" }`.

## Database

SQLite via `better-sqlite3`. The database file (`genapp.db`) is created automatically on first run with the schema matching `base/src/lgpolicy.cpy` lines 31-40. Seeded with 3 sample customers.

## Architecture

```
react-app/
├── backend/
│   ├── db.js              # SQLite init + seed
│   ├── server.js          # Express server (port 3001)
│   └── routes/
│       └── customers.js   # REST routes mirroring COBOL operations
├── frontend/
│   └── src/
│       ├── api/client.js          # Axios instance
│       ├── components/Layout.jsx  # App shell with nav
│       └── pages/customers/
│           ├── CustomerMenu.jsx     # Main menu (SSMAPC1)
│           ├── CustomerInquiry.jsx  # Option 1
│           ├── CustomerAdd.jsx      # Option 2
│           └── CustomerUpdate.jsx   # Option 4
└── package.json           # Root scripts (install:all, start)
```
