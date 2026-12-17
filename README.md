# cc-khata

PenKhata v2 — the same single-shop Android till, rebuilt on the current Android toolchain
(API 37 / Android 17) and prepared for Google Play.

The billing logic, the database and the money rules are PenKhata's. What changes is the
toolchain, the app identity and the packaging.

- **Package**: `com.swamendu.cckhata`
- **Minimum Android**: 8.0 (API 26) — unchanged from PenKhata
- **Source**: one Kotlin file, `app/src/main/java/com/swamendu/cckhata/MainActivity.kt`
- **Money rules**: `money_test.py`, run before every build. A wrong number never reaches an APK.

## How builds are named

Every APK is named for the phase and stage that produced it:

```
cc-khata-v<versionName>-release.apk      e.g. cc-khata-v1.0.0-PP0.1-release.apk
```

The `PP` prefix means **Port Phase** — the work of moving PenKhata onto the new toolchain.
It is deliberately separate from PenKhata's own Phase 1–4 numbering, so "P2" always means
PenKhata's memory phase and "PP-0.2" always means a port step.

## Port plan

| Phase | Stage | What it does | Status |
|---|---|---|---|
| PP-0 Foundation | PP-0.1 | Copy the source, new package, APK naming, CI green on the **old** toolchain | done — `1.0.0-PP0.1` |
| | PP-0.2 | Toolchain lift: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.2.10, Compose BOM 2026.12.00, compileSdk 37.1 | done — `1.0.0-PP0.2` |
| | PP-0.2.1 | Release-only crash: ML Kit needs keep rules under R8 | done |
| | PP-0.2.2 | Renamed the app to cc khata; version line reads BuildConfig | done |
| | PP-0.3 | targetSdk 37, edge-to-edge insets, predictive back, storage permission out, lint in CI | done — `1.0.0-PP0.3` |
| PP-0.4 Place of supply | PP-0.4.1 | Pincode directory + resolution order + tests | done — `1.0.0-PP0.4.1` |
| | PP-0.4.2 | State box auto-fills from pincode and GSTIN, mismatch warning | done — `1.0.0-PP0.4.2` |
| | PP-0.4.3 | The pincode asset was never loading (AGP expands .gz assets) | done — `1.0.0-PP0.4.3` |
| PP-0.5 Address block | PP-0.5 | State and District boxes, filled by the pincode; an assumed State is left blank | done — `1.0.0-PP-0.5` |
| PP-0.6 The bill | PP-0.6 | District and State on the form and on the printed bill | done — `1.0.0-PP0.6` |
| PP-0.7 Stock rule | PP-0.7 | A bill may only carry what is in stock; serial must match its model; no override | done — `1.0.0-PP0.7` |
| PP-0.8 RESET | PP-0.8 | RESET and a saved bill rebuild the form from a key | done — `1.0.0-PP0.8` |
| PP-3 HSN rates | PP-3.1 | Import an HSN rate list from CSV or XLSX, preview before writing | done — `1.0.0-PP3.1` |
| | PP-3.2 | The same from a PDF (digital PDFs only) | done — `1.0.0-PP3.2` |
| PP-4 Screenshots | PP-4.1–4.2 | Roborazzi renders screens on the JVM; four screens captured with a seeded shop | done — `1.0.0-PP4.1` |
| | PP-4.3 | Duplicate place-of-supply line removed, one shared colour scheme, a filled-buyer screenshot | done — `1.0.0-PP4.3` |
| | PP-4.4 | The default tax rate is never silent | done — `1.0.0-PP4.4` |
| PP-5 Customers | PP-5.1 | Segment and sort dropdowns, Due reachable at last, Showing N of M, relative last-bill age | done — `1.0.0-PP5.1` |
| PP-6 Trade-in | PP-6.1 | The dialog says who handed the phone over, and starts from the customer | done — `1.0.0-PP6.1` |
| | PP-6.2 | Second-hand vendors as their own list, vendor and rate on the trade-in, trade-ins finally backed up | **current** |
| | PP-6.3 | The trade-ins list: cost, vendor rate, margin, and what is still in the drawer | done — `1.0.0-PP6.4` |
| | PP-6.4 | Batch settlement: several phones for one lump sum, split exactly | done — `1.0.0-PP6.4` |
| PP-7 Customers at scale | PP-7.1 | The finance record reads as a sentence; the matrix counts the people the header claims | **current** |
| | PP-7.2 | Tiles and matrix counted in SQL; the overview never loads a customer row | done — `1.0.0-PP7.2` |
| | PP-7.3 | The aggregate query bound its parameters in the wrong order; every band was wrong | done — `1.0.0-PP7.3` |
| | PP-5.2 | Matrix shows money as well as counts | **current** |
| | PP-5.3 | Search by IMEI or model finds who bought it | **current** |
| | PP-5.4 | The A–Z jump strip down the right edge | done — `1.0.0-PP5.4` |
| PP-3 HSN rates | PP-3.2.1 | The import run against a real published schedule | done — `b28` |
| PP-8 The three money screens | PP-8.1 | Margin counted GST as profit and ignored discounts | done — `b29` |
| | PP-8.2 | A trade-in no longer shrinks a sale; B2C large on the invoice value | done — `b29` |
| | PP-8.3 | A literal \u20b9 on screen | done — `b29` |
| | PP-8.4 | Credit notes netted into GSTR-1 and Reports | done — `b30` |
| | PP-8.5 | The distributor's GST taken out of the cost, so margin is real and the ITC is shown | done — `b31` |
| | PP-8.6 | Bills made before PP-8.5 recomputed once, filed months untouched | done — `b32` |
| PP-9 The audit | PP-9.1 | A collected trade-in comes out of stock, and a repair for the ones already collected | done — `b33` |
| | PP-9.2 | The stock screen's ex-GST figure is computed, not a copy of the cost | done — `b33` |
| | PP-9.3 | The sales report reads the line's taxable value | done — `b33` |
| | PP-9.4 | An IMEI search no longer matches a quotation | done — `b33` |
| | PP-9.5 | The ledger can no longer overwrite an entry in the same millisecond | done — `b33` |
| | PP-9.6 | The ledger names any bill left open, for a shop that sells for cash | done — `b34` |
| PP-10 Inside the app | PP-10 | About screen, developer options behind seven taps, crash reports you can email | done — `b35` |
| PP-11 Failed writes | PP-11.1-4 | A failed write can no longer look like a success | done — `b36` |
| PP-12 Sales report | PP-12 | The month filter compared dates as text; the report showed the wrong month | done — `b37` |
| PP-13 B2C large | PP-13 | The threshold was 2.5 lakh; the rule has said 1 lakh since August 2024 | done — `b38` |
| PP-14 From Tally | PP-14 | Average cost for accessories, and expenses shared so a brand shows what it contributes | done — `b39` |
| PP-15 Returns and settlements | PP-15 | A phone returned to the distributor, and a card day checked against the bank | done — `b40` |
| PP-16 GSTR-2B | PP-16 | What the distributors declared, against the challans in the books | done — `b41` |
| PP-17 Invoice serial | PP-17 | Past 3,573 bills in a day the serial repeated; it now refuses to bill | done — `b42` |
| PP-18.1 Atomic writes | PP-18.1 | A trade-in and a return each wrote two rows; now both or neither | done — `b43` |
| PP-18.2 Day labels | PP-18.2 | dd-MMM-yyyy was cut to ten characters: the screen read 10-Dec-202 | done — `b44` |
| PP-18.3 Financial year | PP-18.3 | The year in the number now comes from the invoice date | done — `b45` |
| PP-19 Backup coverage | PP-19 | Eight tables were missing from the backup, including credit notes | done — `b46` |
| PP-20 B2C correction and PDF | PP-20 | A list of the invoices to amend, and a PDF reader for the 2B | done — `b47` |
| PP-21 Adversarial | PP-21 | Rubbish into every function found two crashes | done — `b48` |
| PP-22 From the PC app | PP-22 | One phone number is one customer; a bill with nothing on it is refused where it is written | **current** |
| | PP-5.2 | A–Z jump strip, matrix money toggle and a due-by-age grid | pending |
| PP-1 Platform | PP-1.1 | Edge-to-edge insets on every screen | pending |
| | PP-1.2 | Predictive back | pending |
| | PP-1.3 | Large-screen resizability (tablets, foldables) | pending |
| | PP-1.4 | Permissions and storage cleanup, 16 KB page check | pending |
| PP-2 Data | PP-2.1 | Import a real PenKhata backup into a fresh install | pending |
| | PP-2.2 | `money_test.py` parity after the port | pending |
| PP-3 Play | PP-3.1 | Upload keystore in secrets, signed AAB | pending |
| | PP-3.2 | Store assets, privacy policy, Data safety form | pending |
| | PP-3.3 | Closed testing (12 testers / 14 days) then production | pending |

## Invoice numbering

An invoice number is not a label, it is a compliance document. These are the rules it has to meet,
and what this app does about each.

**Rule 46(b) of the CGST Rules.** The serial number of a tax invoice must be consecutive, unique
for a financial year, and not exceed sixteen characters. Only letters, digits, the hyphen and the
slash may be used. A registered person may use one or more series, each approved separately.

**Rule 53(1A)(c).** A credit note or a debit note carries the same obligation: a consecutive
serial, unique for the year, no more than sixteen characters.

**The e-invoice portal adds its own refusals.** A leading zero, a leading slash or hyphen, and
lower case are all rejected when an IRN is generated. The format below avoids all three.

### The format

```
MM/2627/0912/001
 ^  ^    ^    ^
 |  |    |    three-character counter
 |  |    day and month of the invoice (ddmm)
 |  financial year, as 2627 for 2026-27
 two-letter outlet code
```

Sixteen characters exactly. The counter is three characters, never four, so the number cannot
grow a seventeenth character however many bills are made.

### The per-day ceiling: 3,573

The counter holds 999 numeric serials, then a letter and two digits: A01 to A99, B01 to B99, and so
on through Z99. That is 999 + (26 x 99) = **3,573 numbers in one day at one outlet**.

Past that, the serial cannot be extended without breaking the sixteen-character rule. The app
therefore **refuses to bill** and says so on the form. It does not wrap, does not invent a number,
and does not quietly repeat one. An earlier build clamped the letter at Z, which made the serial
begin repeating at 3,574 — two bills sharing a number in one financial year is a compliance
failure, and it was fixed.

The way out is to start a new series, or to open a second outlet, each of which has its own code.

### Numbers are never reused

A cancelled invoice keeps its number. It is not deleted, not renumbered, and the number is never
handed to another bill. Cancelled documents are reported in **Table 13 of GSTR-1**, which is the
only way that table can be produced honestly.

### The financial year

The rule is that the financial year comes from the invoice date, and it now does: the year in the
number is the year of the date on the bill. Back-date a bill into March after April has begun and
it carries the year that is ending, which is the year it belongs to.

The day and month in the number stay with the day of issue, and that is deliberate. The counter
resets with the day, so a number can never repeat; if the day and month followed an edited date
instead, two bills back-dated to the same day from different real days could be handed the same
serial. The day and month are a convenience — Rule 46(b) asks for a consecutive serial, not for a
date inside it.

The number follows a change of date until you type over it. Once you have edited the number by
hand, the app leaves it alone.

## Why PP-0.1 builds on the old toolchain

If the first build already moved to API 37, a red build could mean the copy is broken or the
toolchain is broken, and there would be no way to tell which. PP-0.1 proves the copy compiles
on the toolchain PenKhata already used, so every later failure belongs to the upgrade alone.

## Known debts carried in on purpose

- The release keystore is currently generated into the GitHub Actions cache with a fixed
  password, exactly as PenKhata does it. That keeps update-over-install working on the test
  phone, and it is **not acceptable for Play** — PP-3.1 replaces it with a real upload key in
  repository secrets.
- `docs/handover.md` and the emulator harness are not ported yet.
- Backup files are still written as `penkhata-backup-*.pkh` so an existing PenKhata backup
  stays recognisable at PP-2.1.
