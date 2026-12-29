# Design: importing bank statements

- Status: Accepted (review questions answered 2026-11-22; see section 14)
- Date: 2026-11-22
- Service: `finance` (owns transactions), with a new page in `lifehub-web`

## 1. Summary

LifeHub reads the details from a bank statement file the member downloaded from their bank. It never connects to a bank. A member uploads the statement (CSV or OFX/QFX) into a workspace. `finance` reads it, throws the file away, and keeps the rows in a staging area. The member reviews them on one screen: suggested category, income or expense, who paid, possible duplicates and transfers, and, for household expenses, how each one is split. On confirm, the chosen rows become ordinary transactions, so summaries, budgets, reports and notifications treat them like any other. A confirmed import can be undone as a whole.

### Goals

- CSV from any bank, with a one-time column mapping saved per bank.
- OFX 1.x (SGML) and 2.x (XML), and QFX (OFX with Quicken headers), with no mapping needed.
- Never count the same money twice: not across overlapping statements, not against transactions entered by hand or recorded by a recurring rule, and not for money moved between the member's own accounts.
- Rows can be split between household members during review, with the same rules as a shared expense entered by hand.
- Categories are suggested from what the member did before, so the second import needs fewer clicks than the first.
- The uploaded file is never stored.

### Out of scope

- Connecting to banks (Open Banking, bank APIs or aggregators). This is not planned. LifeHub only reads statement files the member uploads, so it holds no bank logins, tokens or consents.
- PDF statements. They have no common layout; reading them needs text extraction or AI, which belongs with the Phase 4 AI module.
- Accounts and balances. LifeHub has no account model; a statement's opening and closing balances are shown for checking, not stored.
- Currency conversion. One import has one currency.

## 2. The flow

```
 Upload ──► Parse (file discarded) ──► Map columns (CSV, first time only) ──► Review ──► Confirm ──► Transactions
                                                                                    │
                                                                                    └──► Discard (nothing recorded)
 Confirmed import ──► Undo (soft deletes its transactions)
```

1. **Upload.** The member picks the file, the workspace (the current one), and whose account it is. That person becomes the default payer (for money out) or receiver (for money in) of every row; it defaults to the uploader and can be changed row by row in review. For CSV they also confirm the currency (defaulting to the workspace's); OFX states its own.
2. **Parse.** `finance` reads the file in memory, discards it, and saves the import and its rows with status `NEEDS_MAPPING` (an unknown CSV layout) or `READY`.
3. **Map columns (CSV only).** The member is shown the first rows and picks the date, description and amount columns (or separate money-in and money-out columns), the date format and the decimal separator. The mapping is saved as a bank profile, keyed by the header row, so the next CSV from that bank is mapped automatically.
4. **Review.** Every row shows date, description, amount, type, who paid, suggested category, a duplicate or transfer flag, and whether it will be imported. The member can change the category and the payer, untick rows, and split expenses.
5. **Confirm.** The ticked rows become transactions in one database transaction. The import is marked `CONFIRMED`.
6. **Undo.** Soft deletes every transaction the import created, including ones edited since, and marks the import `UNDONE`. Before it runs, the member is shown how many there are and which have been edited (by whom and when), and must confirm.

Staged rows that are never confirmed expire after 7 days and are removed.

## 3. Reading the files

### Limits (all configurable)

| Limit | Default | Why |
|---|---|---|
| File size | 5 MB | A year of a busy current account is well under 1 MB |
| Rows | 5,000 per import | Keeps review and confirm fast |
| Open imports per workspace | 10 not yet confirmed or discarded | Stops staging tables filling up |
| Description length | 200 characters (longer is cut) | Matches `transactions.description` |

Spring's multipart limits in `finance` must be raised to match (`spring.servlet.multipart.max-file-size` and `max-request-size`, 6 MB). `lifehub-app` (Spring Cloud Gateway) streams bodies and needs no change.

### CSV

- **Encoding:** UTF-8 (a byte-order mark is skipped); if the bytes are not valid UTF-8, Windows-1252, which older bank exports use.
- **Delimiter:** comma, semicolon or tab, detected from the header line.
- **Header row:** the first line whose cells are mostly non-numeric. Some banks put a few lines of account details above it; those are skipped and shown on the mapping screen.
- **Quoted fields** with embedded commas, quotes and line breaks are read per RFC 4180.
- **Amounts:** one signed column (negative is money out), or separate money-in and money-out columns. Thousands separators, currency symbols and a trailing `CR`/`DR` are understood. Decimal point or decimal comma is part of the mapping.
- **Dates:** chosen in the mapping from `dd/MM/yyyy`, `MM/dd/yyyy`, `yyyy-MM-dd`, `dd-MM-yyyy`, `dd MMM yyyy` and `d/M/yy`. The mapping screen suggests the first format that parses every row, and flags ambiguity (for example, `03/04/2026` with nothing over 12).
- **Bad rows:** a row whose date or amount cannot be read is kept with an error and cannot be ticked, so the member sees what was left out rather than it vanishing.

A **bank profile** stores the mapping, keyed by a fingerprint of the normalised header row. A new upload with the same header uses it automatically. Profiles belong to the workspace and can be renamed ("Monzo current account") or deleted.

### OFX and QFX

- **OFX 2.x** is XML. It is parsed with external entities, DTDs and XInclude turned off (no XXE).
- **OFX 1.x** is SGML: tags often have no closing tag. A small tolerant reader turns it into elements; no general SGML parser is needed.
- **QFX** is OFX with extra Intuit tags, which are ignored.
- From each `STMTTRN`: `DTPOSTED` (date), `TRNAMT` (signed amount), `FITID` (the bank's own transaction ID), `NAME` and `MEMO` (description), and `TRNTYPE` (shown, not needed).
- From the statement: `CURDEF` (currency), the account ID (stored only as its last four digits), the date range, and `LEDGERBAL` (shown for checking).
- A file holding several accounts imports the first and says so; uploading the others separately is rare enough not to design for.

### Turning a row into a transaction

| Statement | Transaction |
|---|---|
| Negative amount, or a money-out value | `EXPENSE` with the absolute amount |
| Positive amount, or a money-in value | `INCOME` |
| Date (a local day) | `occurredAt` at 12:00 in the workspace's timezone, so a date never shifts into the day before or after |
| `NAME` + `MEMO`, or the description column | `description`, whitespace collapsed, cut to 200 characters |
| The row's payer (the import's default unless changed in review) | `payerUserId` |

## 4. Duplicates

Each staged row gets a **fingerprint**: a SHA-256 of the workspace, the account key, the date, the amount in pence, and the description normalised (upper case, digits and punctuation removed, whitespace collapsed). The account key is the OFX account's last four digits, or the bank profile's ID for CSV. For OFX, `FITID` is used instead when present, since it is exact.

A row is flagged, and unticked by default, when:

| Check | Meaning |
|---|---|
| **Already imported:** a live transaction in the workspace has the same fingerprint or FITID | The same row came in on an earlier, overlapping statement |
| **Same file twice:** another row in this import has the same fingerprint | Most often a genuinely repeated payment; flagged, but left ticked |
| **Probably recorded already:** a live transaction not from an import has the same amount, type and currency, within 3 days either side | Entered by hand, or recorded by a recurring rule (rent, a subscription). The review shows that transaction so the member can choose |

The member can always tick a flagged row; the flags are advice. Transfers between the member's own accounts are a separate flag, decided from the description (section 4a). The fingerprint is stored on the transaction (`import_fingerprint`), so later imports can match it. Undone imports' transactions are soft deleted, so they no longer count as duplicates.

## 4a. Transfers between your own accounts

Money moved to a savings account, a credit card payment or a top-up from another account appears on the statement but is not income or spending. Recording it would inflate both sides of the reports. These rows are recognised **from the description**:

- **Built-in patterns**, matched on the normalised description as whole words: `TRANSFER`, `TFR`, `TRF`, `FT`, `STO` when followed by "TO" or "FROM", `TO SAVINGS`, `FROM SAVINGS`, `SAVINGS POT`, `POT`, `CREDIT CARD PAYMENT`, `CARD PAYMENT TO` and `OWN ACCOUNT`. The list lives in configuration and is easy to extend per country.
- **Learned patterns:** when a member marks a row as a transfer in review (or unmarks one that was flagged), the row's match key (the same first-two-words key as category rules) is remembered for the workspace, so the next statement flags it, or stops flagging it, automatically.
- A flagged row shows **Transfer** and is unticked by default. The member can tick it to import it as a normal transaction. "Mark as transfer" is also a bulk action.
- OFX `TRNTYPE` of `XFER` is treated as a transfer too, whatever the description says.

Transfers are never recorded and leave nothing behind when the import is confirmed, apart from the learned pattern.

## 5. Suggested categories

When a member confirms an imported row with a category, `finance` remembers it as a **category rule**: a short key from the normalised description (its first two words, for example `TESCO STORES`), the category, and how often it was confirmed. During review, a row whose key matches a rule gets that category. Where several rules match, the one confirmed most often wins.

- Rules are per workspace, since categories are.
- A rule that is overridden three times in a row is replaced by the newer choice.
- Members can see and delete rules on the categories tab.
- AI suggestions can replace or back this up later, using the same review screen.

## 6. Splitting rows during review

Any expense row in a household workspace can be marked **shared**. The review screen then shows the same split controls as the transaction form (members ticked, split equally, or amounts typed in), and the split is stored on the staged row.

- The rules are the existing ones (`SplitPolicy`): every participant is an active member, and the shares add up to the amount exactly.
- They are checked when the split is saved on the row, and again at confirm, since membership may have changed in between.
- The row's payer is chosen separately (see section 2). Changing the payer of a split row keeps the split, so "Bob paid, shared between Alice and Bob" is one row with payer Bob.
- **Bulk action:** selecting several rows and choosing "Split equally between…" applies the same people to each. Each row's own amount is divided, with the extra penny going to the first person, as in the form today.
- On confirm, a split row becomes a shared expense, and its participants are notified exactly as for one entered by hand (`transaction.created` with `splits`).

## 7. Data model (new Liquibase changeset in `finance`)

```sql
statement_imports (
  id BINARY(16) PK, workspace_id BINARY(16), uploaded_by_user_id BINARY(16),
  default_payer_user_id BINARY(16)   -- whose account it is; each row starts with this payer
  format VARCHAR(10)          -- CSV, OFX
  file_name VARCHAR(200)      -- shown in the list; the file itself is not kept
  currency CHAR(3), account_hint VARCHAR(20) NULL   -- "•••• 1234"
  bank_profile_id BINARY(16) NULL, period_start DATE NULL, period_end DATE NULL,
  closing_balance DECIMAL(19,2) NULL,
  status VARCHAR(15)          -- NEEDS_MAPPING, READY, CONFIRMED, DISCARDED, UNDONE
  row_count INT, imported_count INT NULL,
  created_at, updated_at, confirmed_at NULL, expires_at   -- staged imports expire after 7 days
)

statement_import_rows (
  id BINARY(16) PK, import_id BINARY(16) FK, line_no INT,
  raw JSON                    -- the row's original cells, for re-mapping; deleted at confirm or expiry
  booked_on DATE NULL, description VARCHAR(200) NULL, amount DECIMAL(19,2) NULL, type VARCHAR(10) NULL,
  fit_id VARCHAR(255) NULL, fingerprint CHAR(64) NULL,
  error VARCHAR(200) NULL,    -- why it cannot be imported
  duplicate_of BINARY(16) NULL, duplicate_reason VARCHAR(20) NULL,
  transfer BOOLEAN            -- recognised as a transfer between own accounts (section 4a)
  payer_user_id BINARY(16)    -- who paid or received this row; starts as the import's default
  category_id BINARY(16) NULL, category_suggested BOOLEAN,
  selected BOOLEAN, splits JSON NULL,   -- [{userId, amount}]
  transaction_id BINARY(16) NULL        -- set at confirm
)

bank_profiles (
  id BINARY(16) PK, workspace_id, name VARCHAR(60), header_fingerprint CHAR(64),
  mapping JSON,               -- columns, date format, decimal separator, sign convention
  created_by_user_id, created_at, updated_at,
  UNIQUE (workspace_id, header_fingerprint)
)

category_rules (
  workspace_id, match_key VARCHAR(60), category_id BINARY(16) FK NULL, confirmations INT, overrides INT,
  transfer BOOLEAN NULL,      -- true: rows with this key are transfers; false: never flag them; null: no opinion
  updated_at,
  PRIMARY KEY (workspace_id, match_key)
)

ALTER TABLE transactions ADD
  import_id BINARY(16) NULL, import_fingerprint CHAR(64) NULL, import_fit_id VARCHAR(255) NULL,
  INDEX (workspace_id, import_fingerprint), INDEX (workspace_id, import_fit_id)
```

The `raw` cells stay only while an import is open, so the member can re-map a CSV without uploading it again. They are cleared on confirm, discard or expiry. After that, nothing from the statement remains except the rows the member chose to import.

## 8. API

All under `/api/v1/workspaces/{id}/finance/imports`, which the gateway's existing `/finance/**` route already covers.

| Method | Path | Purpose |
|---|---|---|
| POST | `/imports` (multipart: `file`, `defaultPayerUserId?`, `currency?`) | Upload and parse. 201 with the import (`NEEDS_MAPPING` or `READY`) |
| GET | `/imports` | Imports in this workspace, newest first |
| GET | `/imports/{importId}` | One import with its summary (rows, ticked, duplicates, errors, totals in and out) |
| PUT | `/imports/{importId}/mapping` | CSV: apply a column mapping (optionally saving it as a bank profile) and re-read the rows |
| GET | `/imports/{importId}/rows?filter=all\|selected\|duplicates\|transfers\|errors` | The staged rows, paged |
| PATCH | `/imports/{importId}/rows/{rowId}` | Change one row: `selected`, `categoryId`, `type`, `payerUserId`, `transfer`, `splits` |
| PATCH | `/imports/{importId}/rows` | Bulk change: `rowIds` plus the same fields (for "split equally", "set payer", "mark as transfer" or "categorise all") |
| POST | `/imports/{importId}/confirm` | Record the ticked rows; 200 with counts |
| DELETE | `/imports/{importId}` | Discard an import that is not confirmed |
| GET | `/imports/{importId}/undo-preview` | How many transactions undo would delete, and which were edited since the import (by whom, when) |
| POST | `/imports/{importId}/undo` (body: `expectedCount`) | Soft delete every transaction the import created. 409 if the count no longer matches the preview, so nothing changes unseen |
| GET, PATCH, DELETE | `/bank-profiles[/{profileId}]` | Saved CSV mappings |
| GET, DELETE | `/category-rules[/{key}]` | Learned category and transfer suggestions |

**Who can do what:** any member can upload into a workspace they belong to. An open import is visible and changeable only by its uploader, owners and admins included, since it may contain things the uploader has not decided to share yet; anyone else gets the same 404 as for one that does not exist. Once confirmed, the import is listed for everyone, like the transactions it made. Undo is for the uploader, an owner or an admin.

**Undo in detail:** it soft deletes every live transaction with this `import_id`, including ones edited since, together with their splits' effect on balances (splits stay attached to the soft-deleted transaction, as for any deleted transaction). Each deletion publishes `transaction.deleted` as today. The preview lists edited transactions so nobody's later changes disappear without warning, and the expected count guards against a transaction being edited or added between preview and undo.

**Confirm in detail:** one database transaction. It re-checks membership of every row's payer and every split participant, re-checks every split, then saves the transactions and splits and runs the budget check. Each transaction publishes `transaction.created` as today, with a new optional `importId`. Notifications only arise for split rows, so a 300-row import does not flood anyone. A budget alert fires once per threshold, as it already does.

## 9. Events

| Type | Consumers | When |
|---|---|---|
| `transaction.created` (existing, plus optional `importId`) | N, A | Each imported row |
| `statement.import.confirmed` (new) | A | An import is confirmed: counts and period, no row data |
| `statement.import.undone` (new) | A | An import is undone |

Upload, mapping and review publish nothing: nothing has been recorded yet. Statement contents never go on Kafka. Only the resulting transactions do, exactly as if typed in.

## 10. Security and privacy

- **The file is never written to disk or the database.** It is read from the multipart stream in memory (5 MB at most) and dropped once parsed.
- **Only what is needed is kept:** staged rows for at most 7 days, the raw cells only while the import is open, and the account number only as its last four digits.
- **XML:** OFX 2.x is parsed with a hardened parser (no DTDs, no external entities, no XInclude, entity expansion limits).
- **Input checks:** the content is checked, not the file name. A file that is neither a CSV nor OFX is refused with 400. Row and cell lengths are capped, and parsing stops at the row limit rather than reading everything first.
- **CSV injection:** descriptions are stored as text. The existing export already neutralises formula-like cells (`CsvUtil.cell`), so a description like `=HYPERLINK(...)` cannot fire when re-exported.
- **Access:** an open import is visible only to its uploader (see section 8). Rows are always loaded through their import, checked against the workspace and the caller, so a row ID from another import or workspace is a 404.
- **Logs:** never log row contents, descriptions or amounts. Log the import ID and counts only.
- **Rate limits:** uploads are covered by the gateway rate limiting still open as SEC-004. Until that lands, the "10 open imports" limit and the file size bound the cost of abuse.

## 11. Web app

- **Finance navigation** gets an "Import statement" link.
- **Imports page:** an upload box (drag and drop or choose a file), whose account it is (the default payer), currency for CSV, and a list of past imports with status, period, rows imported and an Undo button. Undo opens a confirmation that lists transactions edited since the import.
- **Mapping screen (CSV, first time):** the first 10 rows in a table, a dropdown above each column (date, description, amount, money in, money out, ignore), the date format and decimal separator, a live preview of three parsed rows, and "Remember this layout as…" with a name.
- **Review screen:**
  - a summary bar: rows, ticked, money in, money out, possible duplicates, errors;
  - filter tabs: All, To import, Possible duplicates, Errors;
  - filter tabs gain Transfers;
- a table: tick box, date, description, amount, type, paid by (a member dropdown), category (suggested ones marked), shared, and a Transfer tag where recognised;
  - a duplicate row opens the matching transaction inline;
  - bulk actions on selected rows: set category, set payer, split equally between…, mark as transfer, untick;
  - Confirm, showing the count ("Import 214 transactions"), and Discard.
- Split rows reuse the transaction form's split controls, moved into a shared component.
- Phones: the review table scrolls sideways like the others; the bulk bar sticks to the bottom.

## 12. Testing

- **Parser unit tests** with fixture files: CSVs in the styles of several UK and Nigerian banks (signed amount, in/out columns, semicolons with decimal commas, a Windows-1252 export, preamble lines), OFX 1.x SGML, OFX 2.x XML, QFX, an XXE attempt, a file over the row limit, and a binary file renamed `.csv`.
- **Unit tests** for the fingerprint, the duplicate rules (including a recurring-rule transaction 2 days off), transfer recognition (built-in patterns, OFX `XFER`, learned and unlearned keys, and look-alikes that are not transfers such as `TRANSFERWISE PURCHASE`), category rule learning and override, per-row payers, and splitting several rows equally.
- **Integration tests** (MySQL via Testcontainers): upload, map, review, confirm, undo (including an edited transaction, and a 409 when the count changed); confirm re-checking a payer or split member who left; one uploader's open import invisible to another member and to an admin.
- **Playwright:** the mapping screen, review with bulk split, confirm, undo.

## 13. Delivery in steps

1. **CSV end to end:** upload, mapping and profiles, review with categories and duplicates, confirm, discard, expiry.
2. **OFX and QFX**, using FITID for duplicates.
3. **Splits and per-row payers in review**, and bulk actions.
4. **Transfer recognition and category rules** (learning and management), then **undo**.

Each step is usable on its own. After step 1 a member can already import a CSV and review it.

## 14. Decisions from review (2026-11-22)

| Question | Decision |
|---|---|
| Payer per import or per row? | **Per row.** The import sets a default (whose account it is); each row's payer can be changed in review, alone or in bulk. |
| Who sees an open import? | **Only the uploader**, owners and admins included, until it is confirmed. |
| Duplicate window | **±3 days** for matching hand-entered and recurring transactions. |
| Transfers between your own accounts | **Recognised from the description** (built-in patterns plus ones learned from the member's choices, and OFX `XFER`), flagged, and unticked by default. See section 4a. |
| Undo and edited transactions | **Undo deletes them too**, after a preview that lists what was edited since the import and a confirmation. |
