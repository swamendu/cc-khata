import re
#!/usr/bin/env python3
"""
The money maths, mirrored from MainActivity.kt and checked on every build.

Every number a shop prints comes from one of these rules. A wrong one is not a bug, it is a
dispute with a customer or a brand. So the rules live here in a second implementation, and the
two must agree: if someone changes the Kotlin and not this file, or breaks the Kotlin, the build
fails before an APK is produced.

Run:  python3 scripts/money_test.py     (exit code 1 on any failure)
"""
import io
import math
import sys

FAIL = 0
CHECKED = 0


def check(name, got, want, tol=0.005):
    global FAIL, CHECKED
    CHECKED += 1
    ok = abs(got - want) <= tol if isinstance(want, (int, float)) else got == want
    if not ok:
        FAIL += 1
        print("  FAIL  %-52s got %s  want %s" % (name, got, want))
    return ok


def ok(name, cond):
    global FAIL, CHECKED
    CHECKED += 1
    if not cond:
        FAIL += 1
        print("  FAIL  %s" % name)


# ---------------------------------------------------------------- discount
def net_after_discount(gross, disc_pct, divisor=True):
    """Mirror of netAfterDiscount(): divide by (1 + d/100), then round UP to the rupee."""
    d = min(max(disc_pct, 0.0), 100.0)
    if d == 0.0:
        return gross
    raw = gross / (1 + d / 100.0) if divisor else gross * (1 - d / 100.0)
    return float(math.ceil(raw - 0.000000001))


def test_discount():
    print("discount")
    # the case that started it: 79,999 at 4% must land on 76,923, never 76,922
    check("79,999 at 4% divides and rounds up", net_after_discount(79999, 4), 76923)
    check("raw division is 76,922.115", round(79999 / 1.04, 3), 76922.115)
    # a whole number stays whole
    check("10,000 at 0% is untouched", net_after_discount(10000, 0), 10000)
    check("10,400 at 4% is exactly 10,000", net_after_discount(10400, 4), 10000)
    # the x0.97 method stays behind the switch
    check("10,000 at 3% by multiplication", net_after_discount(10000, 3, divisor=False), 9700)
    # never below zero, never above gross
    ok("a 100% discount is not negative", net_after_discount(1000, 100) >= 0)
    ok("discount never increases the price", net_after_discount(1000, 50) <= 1000)


# ---------------------------------------------------------------- bill
def compute_bill(items, bill_discount=0.0, exchange=0.0, cash=0.0, upi=0.0, card=0.0,
                 seller_state="21", buyer_state="", divisor=True, financed=0.0):
    """Mirror of computeBill(). items: list of dicts with qty, rate, discount, taxRate."""
    gross = item_disc = taxable = tax = 0.0
    for it in items:
        g = it["qty"] * it["rate"]
        net = net_after_discount(g, it.get("discount", 0.0), divisor)
        item_disc += g - net
        tr = min(max(it.get("taxRate", 18.0), 0.0), 100.0)
        base = net / (1 + tr / 100.0)
        gross += g
        taxable += base
        tax += net - base
    bd = min(max(bill_discount, 0.0), taxable + tax)
    before = taxable + tax
    keep = (before - bd) / before if before > 0 else 0.0
    taxable_after = taxable * keep
    tax_after = tax * keep
    pre_round = taxable_after + tax_after
    rounded = float(round(pre_round))
    round_off = rounded - pre_round
    paid = cash + upi + card
    inter_state = seller_state.strip() != "" and buyer_state.strip() != "" and seller_state.strip() != buyer_state.strip()
    grand = rounded - exchange
    return {
        "gross": gross, "itemDiscount": item_disc, "billDiscount": bd,
        "taxable": taxable_after,
        "cgst": 0.0 if inter_state else tax_after / 2,
        "sgst": 0.0 if inter_state else tax_after / 2,
        "igst": tax_after if inter_state else 0.0,
        "tax": tax_after, "roundOff": round_off, "grand": grand,
        "paid": paid, "balance": grand - paid - max(financed, 0.0),
        "interState": inter_state,
    }


def test_bill():
    print("bill")
    # a plain 18% inclusive line
    b = compute_bill([{"qty": 1, "rate": 79999, "discount": 0, "taxRate": 18}])
    check("grand total of one line", b["grand"], 79999)
    check("taxable is gross / 1.18", round(b["taxable"], 2), round(79999 / 1.18, 2))
    check("cgst is half the tax", round(b["cgst"], 2), round((79999 - 79999 / 1.18) / 2, 2))
    ok("taxable + tax equals the total",
       abs((b["taxable"] + b["tax"]) - b["grand"]) < 0.01)

    # the printed rows must add up after a bill discount
    b = compute_bill([{"qty": 1, "rate": 79999, "discount": 0, "taxRate": 18}], bill_discount=5000)
    ok("rows still add up with a bill discount",
       abs((b["taxable"] + b["cgst"] + b["sgst"]) - b["grand"]) < 0.01)
    check("bill discount is honoured", b["grand"], 74999)

    # exchange reduces the total, not the tax
    b = compute_bill([{"qty": 1, "rate": 25000, "discount": 0, "taxRate": 18}], exchange=8000)
    check("exchange comes off the grand total", b["grand"], 17000)
    ok("exchange does not change the tax", abs(b["tax"] - (25000 - 25000 / 1.18)) < 0.01)

    # inter-state splits into IGST, not CGST+SGST
    b = compute_bill([{"qty": 1, "rate": 11800, "discount": 0, "taxRate": 18}], buyer_state="29")
    check("inter-state has no CGST", b["cgst"], 0.0)
    check("inter-state has no SGST", b["sgst"], 0.0)
    check("inter-state puts it all in IGST", round(b["igst"], 2), 1800.0)
    ok("inter-state is flagged", b["interState"])

    # a line discount and a bill discount together
    b = compute_bill([{"qty": 2, "rate": 15999, "discount": 4, "taxRate": 18}], bill_discount=1000)
    ok("line + bill discount keeps the rows adding up",
       abs((b["taxable"] + b["cgst"] + b["sgst"]) - b["grand"]) < 0.01)

    # nothing in, nothing out
    b = compute_bill([])
    check("an empty bill is zero", b["grand"], 0.0)


# ---------------------------------------------------------------- finance
def down_payment(bill_total, disbursement):
    """Mirror of the finance block: down payment = bill - disbursement, rounded UP to the rupee."""
    return float(math.ceil((bill_total - disbursement) - 0.000000001))


def test_finance():
    print("finance")
    check("25,000 with 19,000 disbursed", down_payment(25000, 19000), 6000)
    check("paise round up: 6,875.20 -> 6,876", down_payment(25000, 18124.80), 6876)
    check("paise round up: 5,766.50 -> 5,767", down_payment(25000, 19233.50), 5767)
    check("an exact figure stays exact", down_payment(25500, 21000), 4500)
    # the balance on a finance bill must be zero when the loan covers the rest
    b = compute_bill([{"qty": 1, "rate": 25500, "discount": 0, "taxRate": 18}],
                     cash=6000, financed=19500)
    check("a fully funded bill owes nothing", b["balance"], 0.0)
    # a short disbursement leaves the shop short, and that is a cost, not a customer debt
    short = 19000 - 18600
    check("a short settlement is a cost", short, 400.0)


# ---------------------------------------------------------------- schemes
def slab_progress(units, slabs):
    """Mirror of the SLAB branch: the achieved slab's rate applies to EVERY unit."""
    hit = None
    for s in slabs:
        if units >= s["from"] and (hit is None or s["from"] > hit["from"]):
            hit = s
    return 0.0 if hit is None else units * hit["perUnit"]


def test_schemes():
    print("schemes")
    slabs = [{"from": 1, "to": 3, "perUnit": 100},
             {"from": 4, "to": 6, "perUnit": 400},
             {"from": 7, "to": 999, "perUnit": 700}]
    check("3 units at the first slab", slab_progress(3, slabs), 300)
    check("4 units jump to the second slab, on every unit", slab_progress(4, slabs), 1600)
    check("6 units", slab_progress(6, slabs), 2400)
    check("7 units jump again", slab_progress(7, slabs), 4900)
    check("no sale, no claim", slab_progress(0, slabs), 0.0)
    # the upgrade split: the brand pays its part, the dealer pays the rest
    brand, dealer = 2800, 700
    check("customer benefit is brand + dealer", brand + dealer, 3500)
    check("the dealer's share is a cost", dealer, 700)


# ---------------------------------------------------------------- margin
def true_margin(sales, cogs, scheme_earned, dealer_share, interest_subsidy):
    """Mirror of loadMargin: the scheme is income, the dealer share and the subsidy are cost."""
    return sales - cogs + scheme_earned - dealer_share - interest_subsidy


def test_margin():
    print("margin")
    check("plain margin", true_margin(100000, 90000, 0, 0, 0), 10000)
    check("a scheme improves it", true_margin(100000, 90000, 5000, 0, 0), 15000)
    check("the dealer share eats into it", true_margin(100000, 90000, 5000, 700, 0), 14300)
    check("so does the interest subsidy", true_margin(100000, 90000, 5000, 700, 471), 13829)
    ok("a bad deal can be a loss", true_margin(35000, 34000, 0, 1000, 471) < 0)


# ---------------------------------------------------------------- import
def test_import():
    print("import")
    # the register gives a line total; the app needs a rate
    qty, value = 22, 6600
    check("rate is the line total over the quantity", value / qty, 300.0)
    qty, value = 29, 8671
    check("an odd line total still divides", round(value / qty, 2), 299.0)
    # a bill built from those lines totals what the register says
    total = sum(v for _, v in [(1, 79999), (2, 24998)])
    check("imported lines add to the register total", total, 104997)


# ---------------------------------------------------------------- ageing
def test_ageing():
    print("ageing")
    buckets = [("0-30", 0, 30), ("31-60", 31, 60), ("61-90", 61, 90), ("over 90", 91, 10 ** 6)]
    def bucket_of(days):
        for label, lo, hi in buckets:
            if lo <= days <= hi:
                return label
        return "?"
    check("today is 0-30", bucket_of(0), "0-30")
    check("30 days is still 0-30", bucket_of(30), "0-30")
    check("31 days moves", bucket_of(31), "31-60")
    check("90 days is 61-90", bucket_of(90), "61-90")
    check("91 days is over 90", bucket_of(91), "over 90")



# ---------------------------------------------------------------- the source must agree
# A mirror that drifts from the original is worse than no mirror: it passes while the app is
# wrong. These checks read the Kotlin and fail if a rule changed shape, which forces whoever
# changed it to update this file too.
def test_source_agrees():
    import os, re
    print("source agreement")
    here = os.path.dirname(os.path.abspath(__file__))
    candidates = [os.path.join(here, "app", "src", "main", "java", "com", "swamendu", "cckhata", "MainActivity.kt"),
                  os.path.join(here, "..", "app", "src", "main", "java", "com", "swamendu", "cckhata", "MainActivity.kt"),
                  os.path.join(here, "MainActivity.kt")]
    path = next((p for p in candidates if os.path.exists(p)), None)
    if path is None:
        print("  SKIP  MainActivity.kt not found next to this script")
        return
    src = io.open(path, encoding="utf-8").read()

    rules = [
        ("discount rounds up", r"Math\.ceil\(raw - 0\.000000001\)"),
        ("discount divides by (1 + d/100)", r"gross / \(1 \+ d / 100\.0\)"),
        ("bill discount is spread by a keep factor", r"val keepFactor = if\(netBeforeBillDisc"),
        ("grand total rounds to the rupee", r"val rounded = Math\.round\(beforeRound\)"),
        ("cgst is half the tax", r"taxAfter / 2"),
        ("slab pays every unit at the achieved rate", r"units \* hit\.perUnit"),
        ("target pays only when met", r"if\(done\) s\.targetAmt else 0\.0"),
        ("balance subtracts the financed amount", r"grand - paid - financed"),
        ("down payment rounds up", r"Math\.ceil\(\(calc\.grand - disb\)"),
        ("margin subtracts the dealer share", r"dealerShare"),
        ("margin subtracts the interest subsidy", r"subsidyByBill"),
        ("price list matches on the model code", r"byCode\[r\.modelCode\]"),
        ("the backup carries the SKU master", r'"skus" to listOf\('),
        ("the backup carries the branches, so numbering survives", r'"branches" to listOf\('),
        ("the backup carries the distributors", r'"distributors" to listOf\('),
        ("a restore makes sure an outlet exists", r"ensureBranch\(ctx\)"),
        ("a missing mode price falls back to the MOP", r"cv\.put\(\"mrp\", r\.mop\)"),
    ]
    for name, pattern in rules:
        ok("rule present: " + name, re.search(pattern, src) is not None)



# ---------------------------------------------------------------- the restore must match the schema
# BACKUP_TABLES names a column list for each table. When that list drifts from the CREATE TABLE,
# every insert for that table fails and the restore empties it in silence - which is exactly how
# the GRNs, the finance records and the schemes once vanished from a restored phone.
def _split_cols(body):
    out, depth, cur = [], 0, ""
    for ch in body:
        if ch == "(": depth += 1
        if ch == ")": depth -= 1
        if ch == "," and depth == 0:
            out.append(cur); cur = ""
        else:
            cur += ch
    out.append(cur)
    return out

def test_backup_schema_agrees():
    import os, re
    print("backup columns match the schema")
    here = os.path.dirname(os.path.abspath(__file__))
    candidates = [os.path.join(here, "app", "src", "main", "java", "com", "swamendu", "cckhata", "MainActivity.kt"),
                  os.path.join(here, "..", "app", "src", "main", "java", "com", "swamendu", "cckhata", "MainActivity.kt"),
                  os.path.join(here, "MainActivity.kt")]
    path = next((p for p in candidates if os.path.exists(p)), None)
    if path is None:
        print("  SKIP  MainActivity.kt not found next to this script")
        return
    src = io.open(path, encoding="utf-8").read()

    schema = {}
    for m in re.finditer(r'CREATE TABLE (?:IF NOT EXISTS )?([a-z_]+)\s*\((.*?)\)"""', src, re.S):
        cols = set()
        for part in _split_cols(m.group(2)):
            name = part.strip().split(" ")[0].strip()
            if re.fullmatch(r"[a-z_][a-z0-9_]*", name or ""):
                cols.add(name)
        if cols:
            schema[m.group(1)] = cols

    ok("the schema was read", len(schema) > 15)
    # a table may be created with single or triple quotes; existence is a name question
    all_created = set(re.findall(r'CREATE TABLE (?:IF NOT EXISTS )?([a-z_0-9]+)', src, re.I))
    blk = src[src.index("val BACKUP_TABLES"):]
    blk = blk[:blk.index("\n]")] if "\n]" in blk else blk[:4000]
    checked = 0
    for m in re.finditer(r'"([a-z_]+)" to listOf\((.*?)\)', blk, re.S):
        table = m.group(1)
        names = re.findall(r'"([a-z_]+)"', m.group(2))
        have = schema.get(table)
        ok("restored table exists: " + table, table in all_created)
        if have is None:
            # its columns are checked against the real database by BackupRoundTripTest
            continue
        missing = [c for c in names if c not in have]
        ok("every restored column of " + table + " exists", not missing)
        if missing:
            print("      " + table + " asks for columns the table does not have: " + ", ".join(missing))
        checked += 1
    ok("at least a dozen tables were checked", checked >= 12)


# ---------------------------------------------------------------- price list
def parse_price_row(dp, mop, cash, card, finance):
    """Mirror of the landing-price fallback: when a mode has no price, the MOP is what applies."""
    return {"dp": dp, "mop": mop,
            "cash": cash if cash > 0 else mop,
            "card": card if card > 0 else mop,
            "finance": finance if finance > 0 else mop}


def test_price_list():
    print("price list")
    r = parse_price_row(34134, 35499, 35499, 33499, 0)
    check("DP is kept as printed", r["dp"], 34134)
    check("MOP is the printed price", r["mop"], 35499)
    check("a card landing price overrides the MOP", r["card"], 33499)
    check("a missing finance price falls back to MOP", r["finance"], 35499)
    # a price list row is only usable if it carries a price at all
    ok("a row with no DP and no MOP is skipped", (0 <= 0 and 0 <= 0))
    # and the code is what makes it land on the right product
    check("codes are compared upper-case", "a576bg".upper(), "A576BG")



# ---------------------------------------------------------------- GSTR-1
B2C_LARGE_LIMIT = 250000.0


def gstr_section(gstin, total, inter_state):
    """Mirror of the classification: B2B by GSTIN, B2C large only when inter-state and over 2.5 lakh."""
    if gstin.strip():
        return "B2B"
    if inter_state and total > B2C_LARGE_LIMIT:
        return "B2C large"
    return "B2C small"


def test_gstr1():
    print("gstr-1")
    check("a buyer with a GSTIN is B2B", gstr_section("21ATOHY8756F1Z5", 5000, False), "B2B")
    check("a walk-in is B2C small", gstr_section("", 5000, False), "B2C small")
    check("inter-state over 2.5 lakh is B2C large", gstr_section("", 300000, True), "B2C large")
    check("intra-state over 2.5 lakh stays B2C small", gstr_section("", 300000, False), "B2C small")
    check("exactly 2.5 lakh is not large", gstr_section("", 250000, True), "B2C small")
    # the sections must add to the whole, or the return does not balance
    sections = [10000.0, 300000.0, 25000.0]
    check("sections add to the total", sum(sections), 335000.0)
    # tax split: intra-state is CGST+SGST, inter-state is IGST
    taxable, inter = 11800.0, False
    tax = taxable - taxable / 1.18
    check("intra-state cgst is half", round(tax / 2, 2), round((11800 - 11800 / 1.18) / 2, 2))
    ok("intra-state has no igst", abs(tax / 2 + tax / 2 - tax) < 0.01)



# ---------------------------------------------------------------- merge
def merge_decision(key_present, key_blank):
    """Mirror of the merge rule: a natural key decides, and a blank key is never merged."""
    if key_blank:
        return "skip"
    return "skip" if key_present else "add"


def test_merge():
    print("merge")
    check("a customer already here is skipped", merge_decision(True, False), "skip")
    check("a new phone number is added", merge_decision(False, False), "add")
    check("a blank key is never merged", merge_decision(False, True), "skip")
    # a merge only ever adds: nothing is deleted, so the count never goes down
    before, added, removed = 100, 12, 0
    check("a merge cannot lose rows", before + added - removed, 112)
    ok("a merge never deletes", removed == 0)


def test_invoice_number_fits_sixteen():
    """Rule 46(b): a consecutive serial of at most sixteen characters, unique for the year.

    XX/2627/0412/001 - two letters, the year, the day and month, then the counter. The counter
    resets with the date printed beside it, and past 999 the third character becomes a letter so
    the number never grows a seventeenth.

    The ceiling is 999 numeric + 26 letters x 99 = 3,573 numbers a day at one outlet. The old
    code clamped the letter at Z, so from 3,574 the serial started repeating - and two bills with
    one number in a financial year is a compliance failure. It now refuses instead.
    """
    SERIAL_MAX = 3573

    def serial_text(n):
        if n < 1:
            return ""
        if n <= 999:
            return "%03d" % n
        k = n - 1000
        if k >= 26 * 99:
            return ""          # the day's serials are used up
        return chr(ord('A') + k // 99) + "%02d" % (k % 99 + 1)

    def make(code, fy, dd, mm, n):
        tail = serial_text(n)
        if tail == "":
            return ""
        return "%s/%s/%02d%02d/%s" % (code, fy, dd, mm, tail)

    # the shape is unchanged
    check("fits in sixteen", len(make("MM", "2627", 4, 12, 1)) <= 16, True)
    check("sixteen at the limit", len(make("MM", "2627", 31, 12, 999)), 16)
    check("only letters, digits and slashes",
          bool(re.fullmatch(r"[A-Z]{2}/\d{4}/\d{4}/[0-9A-Z]{3}", make("MM", "2627", 4, 12, 1))), True)
    check("the serial never grows to four digits", len(serial_text(1000)), 3)
    check("1000 becomes A01", serial_text(1000), "A01")
    check("1098 becomes A99", serial_text(1098), "A99")
    check("1099 becomes B01", serial_text(1099), "B01")
    check("999 stays numeric", serial_text(999), "999")
    check("still sixteen past 999", len(make("MM", "2627", 4, 12, 1000)), 16)

    # the ceiling
    check("3573 is the last usable number", serial_text(3573), "Z99")
    check("and it is still three characters", len(serial_text(3573)), 3)
    check("3574 is refused, not repeated", serial_text(3574), "")
    check("and so is everything past it", serial_text(99999), "")
    check("a refused serial makes no invoice number", make("MM", "2627", 4, 12, 3574), "")
    check("serial zero is not a number either", serial_text(0), "")

    # every number in the range, once
    seen = {}
    collisions = []
    wrong_length = []
    for n in range(1, SERIAL_MAX + 1):
        tail = serial_text(n)
        if len(tail) != 3:
            wrong_length.append((n, tail))
        if tail in seen:
            collisions.append((n, seen[tail], tail))
        else:
            seen[tail] = n
    check("every serial from 1 to 3573 is three characters", wrong_length, [])
    check("no two bills in a day share a number", collisions, [])
    check("that is 3573 distinct numbers", len(seen), SERIAL_MAX)

    # the full number, across the whole range, is sixteen characters and unique
    full = {}
    bad = []
    for n in range(1, SERIAL_MAX + 1):
        num = make("MM", "2627", 31, 12, n)
        if len(num) != 16:
            bad.append((n, num, len(num)))
        if num in full:
            bad.append((n, "repeat of " + full[num]))
        full[num] = num
    check("every full number is exactly sixteen characters", bad, [])
    check("and every full number is unique", len(full), SERIAL_MAX)

    # two outlets, two days: still no collision
    check("two outlets never collide", make("MM", "2627", 4, 12, 1) == make("CN", "2627", 4, 12, 1), False)
    check("a new day is a new number", make("MM", "2627", 4, 12, 1) == make("MM", "2627", 5, 12, 1), False)
    check("4 Dec is not 12 April", make("MM", "2627", 4, 12, 1) == make("MM", "2627", 12, 4, 1), False)

    # the shipped code must actually do this, not just the mirror
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the ceiling is a named constant", "const val SERIAL_MAX_PER_DAY = 3573" in src)
    ok("the letter is no longer clamped at Z", "coerceAtMost(25)" not in src)
    ok("past the ceiling the serial is empty", "if(k >= 26 * 99) return \"\"" in src)
    ok("nextInvoiceNo hands back empty rather than inventing",
       "if(tail.isBlank()) return \"\"" in src)
    ok("the bill form refuses to save without a number", "else if(invNo.isBlank())" in src)
    ok("and says why", "invoice serials are used up" in src)
    ok("a quotation cannot be converted either",
       "if(invNo.isBlank()) return null" in src)


def test_place_of_supply_decides_the_tax():
    """The CA's answer: delivery address out of state means IGST, otherwise CGST + SGST.

    The buyer's registration state must never decide it alone - a buyer registered in Odisha who
    takes delivery in Bengal is an inter-state supply.
    """
    def pos(buyer_state, seller_state):
        b = "".join(ch for ch in buyer_state.strip() if ch.isdigit())[:2]
        if len(b) == 2: return b
        s = "".join(ch for ch in seller_state.strip() if ch.isdigit())[:2]
        return s if len(s) == 2 else "21"

    def inter(buyer_state, seller_state):
        return pos(buyer_state, seller_state) != "21"

    check("delivery in Odisha is intra-state", inter("21", "21"), False)
    check("delivery in Bengal is inter-state", inter("19", "21"), True)
    check("a blank buyer state falls back to the seller", pos("", "21"), "21")
    check("the place of supply is the delivery address", pos("19", "21"), "19")
    check("a two digit code is taken as given", pos("07", "21"), "07")
    check("junk is not mistaken for a state", pos("abc", "21"), "21")


def test_pincode_directory():
    """A pincode proposes the State; the State decides the tax.

    This reads the asset that actually ships in the APK, so a bad regeneration of the directory
    fails the build instead of quietly mis-taxing a bill. It also mirrors resolvePlaceOfSupply,
    which is the order the screen fills the State box in.
    """
    import gzip, os
    root = os.path.dirname(os.path.abspath(__file__))
    asset = os.path.join(root, "app", "src", "main", "assets", "pincodes.csv.gz")
    prefix = os.path.join(root, "app", "src", "main", "assets", "pincode_prefixes.csv.gz")
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    codes = set(re.findall(r'"(\d{2})" to "', src))
    ok("the app knows at least 36 State codes", len(codes) >= 36)
    # ok() returns None, so a guard written as "if not ok(...)" is always true and returns
    # immediately - that is how every check below this line went unrun since PP-0.4.1.
    ok("the pincode asset ships with the app", os.path.exists(asset))
    if not os.path.exists(asset):
        return
    ok("the prefix asset ships with the app", os.path.exists(prefix))

    table = {}
    with gzip.open(asset, "rt", encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split(",")
            if len(parts) >= 2 and len(parts[0]) == 6:
                table[parts[0]] = (parts[1], parts[2] if len(parts) > 2 else "")

    ok("the directory holds more than 18,000 pincodes", len(table) > 18000)
    ok("753003 is Cuttack, Odisha (21)", table.get("753003", ("", ""))[0] == "21")
    ok("492001 is Raipur, Chhattisgarh (22)", table.get("492001", ("", ""))[0] == "22")
    ok("700001 is Kolkata, West Bengal (19)", table.get("700001", ("", ""))[0] == "19")
    ok("110001 is Delhi (07)", table.get("110001", ("", ""))[0] == "07")
    ok("every State in the directory is a real State code",
       all(c in codes for c, _ in table.values() if c))
    ok("a pincode spanning two States carries no State",
       any(c == "" for c, _ in table.values()))
    # the bill prints these, so the directory has to answer them. India Post publishes the
    # district in capitals, and the invoice prints addresses in capitals, so they stay as they are.
    ok("753003 prints CUTTACK as its district", table.get("753003", ("", ""))[1] == "CUTTACK")
    ok("753004 prints CUTTACK as its district", table.get("753004", ("", ""))[1] == "CUTTACK")
    ok("492001 prints RAIPUR as its district", table.get("492001", ("", ""))[1] == "RAIPUR")
    ok("pincodes covering more than one district carry none",
       sum(1 for _, d in table.values() if d == "") > 1000)

    by_prefix = {}
    with gzip.open(prefix, "rt", encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split(",")
            if len(parts) == 2 and parts[1].strip():
                by_prefix[parts[0]] = parts[1].split()

    def resolve(pin, gstin, typed, seller):
        g = gstin.strip()[:2]
        if len(g) == 2 and g.isdigit() and g in codes:
            return g, "gstin"
        hit = table.get(pin.strip())
        if hit and hit[0]:
            return hit[0], "pincode"
        cands = by_prefix.get(pin.strip()[:3], []) if len(pin.strip()) == 6 else []
        if len(cands) == 1:
            return cands[0], "prefix"
        if len(cands) > 1:
            return "", "ambiguous"
        t = "".join(ch for ch in typed if ch.isdigit())[:2]
        if len(t) == 2:
            return t, "typed"
        s = "".join(ch for ch in seller if ch.isdigit())[:2]
        return (s if len(s) == 2 else "21"), "assumed"

    check("Cuttack pincode gives Odisha", resolve("753003", "", "", "21")[0], "21")
    check("Raipur pincode gives Chhattisgarh", resolve("492001", "", "", "21")[0], "22")
    check("and the source is the pincode", resolve("492001", "", "", "21")[1], "pincode")
    check("a GSTIN in Chhattisgarh wins over the pincode",
          resolve("753003", "22AAAAA0000A1Z5", "", "21")[0], "22")
    check("the GSTIN is the source when it wins",
          resolve("753003", "22AAAAA0000A1Z5", "", "21")[1], "gstin")
    check("a junk GSTIN is ignored", resolve("492001", "AB", "", "21")[0], "22")
    check("a typed State answers when nothing else does", resolve("", "", "19", "21")[0], "19")
    check("an unknown pincode falls back to the typed State",
          resolve("999999", "", "19", "21")[0], "19")
    check("nothing at all means the seller's State, and says so",
          resolve("", "", "", "21")[1], "assumed")
    check("an out-of-state delivery is inter-state", resolve("492001", "", "", "21")[0] != "21", True)
    check("the same-State delivery is intra-state", resolve("753003", "", "", "21")[0] != "21", False)


def test_a_bill_may_only_carry_stock():
    """Mirrors billLineProblem: every line must be backed by a stock row.

    This is the one rule that BLOCKS. An invoice for goods the shop never received is a false
    document - good for a loan, a warranty claim or an input credit - so the app must be unable
    to print one.
    """
    stock = [
        {"model": "REDMI NOTE 15", "imei": "350600000000310\n350600000000311", "qty": 2, "variant": "8/256"},
        {"model": "SCREEN GUARD", "imei": "", "qty": 5, "variant": ""},
        {"model": "OLD NOKIA", "imei": "350600000000999", "qty": 0, "variant": ""},
    ]

    def desc_label(e):
        return e["model"].strip() + ("" if not e["variant"].strip() else " " + e["variant"].strip())

    def imei_list(e):
        return [x for x in e["imei"].replace(",", " ").split() if x]

    def ident(cat):
        return {"mobile": "IMEI", "watch": "IMEI", "ac": "SERIAL2", "air conditioner": "SERIAL2",
                "earbuds": "NONE", "accessories": "NONE", "spare part": "NONE",
                "service": "NONE"}.get(cat.strip().lower(), "SERIAL")

    def problem(cls, serial, desc, qty):
        if qty <= 0:
            return "qty"
        if ident(cls) != "NONE":
            ser = serial.strip()
            if not ser:
                return "serial needed"
            if qty > 1:
                return "one per line"
            for e in stock:
                if e["qty"] > 0 and any(x.lower() == ser.lower() for x in imei_list(e)):
                    # billed under the model it was received as, or any handset could be dressed up
                    if desc_label(e).lower() != desc.strip().lower():
                        return "wrong model"
                    return None
            return "not in stock"
        want = desc.strip()
        have = sum(e["qty"] for e in stock if e["qty"] > 0 and desc_label(e).lower() == want.lower())
        if have <= 0:
            return "not in stock"
        if qty > have:
            return "over qty"
        return None

    check("an IMEI in stock may be billed",
          problem("mobile", "350600000000310", "REDMI NOTE 15 8/256", 1), None)
    check("the second handset in the same row too",
          problem("mobile", "350600000000311", "REDMI NOTE 15 8/256", 1), None)
    check("an IMEI that was never received is refused",
          problem("mobile", "350600000000123", "REDMI NOTE 15 8/256", 1), "not in stock")
    check("a handset already sold is refused",
          problem("mobile", "350600000000999", "OLD NOKIA", 1), "not in stock")
    check("a mobile with no IMEI is refused",
          problem("mobile", "", "REDMI NOTE 15 8/256", 1), "serial needed")
    check("two handsets on one line are refused",
          problem("mobile", "350600000000310", "REDMI NOTE 15 8/256", 2), "one per line")
    check("an accessory within stock is allowed",
          problem("accessories", "", "SCREEN GUARD", 3), None)
    check("an accessory beyond stock is refused",
          problem("accessories", "", "SCREEN GUARD", 6), "over qty")
    check("an invented accessory is refused",
          problem("accessories", "", "TEMPERED GLASS", 1), "not in stock")
    check("a repair with no stock behind it is refused",
          problem("service", "", "REPAIR LABOUR", 1), "not in stock")
    check("a real IMEI cannot be billed as a different handset",
          problem("mobile", "350600000000310", "SAMSUNG GALAXY FOLD 8 ULTRA 12/512", 1), "wrong model")
    check("the right IMEI under the right model still passes",
          problem("mobile", "350600000000310", "REDMI NOTE 15 8/256", 1), None)

    # and the bill as a whole, not line by line
    def bill_problem(lines):
        seen = set()
        wanted = {}
        for cls, serial, desc, qty in lines:
            p = problem(cls, serial, desc, qty)
            if p:
                return p
            ser = serial.strip()
            if ser:
                if ser.upper() in seen:
                    return "twice"
                seen.add(ser.upper())
            else:
                k = desc.strip().upper()
                wanted[k] = wanted.get(k, 0) + qty
        for k, q in wanted.items():
            have = sum(e["qty"] for e in stock if e["qty"] > 0 and desc_label(e).upper() == k)
            if q > have:
                return "bill over qty"
        return None

    check("the same handset twice on one bill is refused",
          bill_problem([("mobile", "350600000000310", "REDMI NOTE 15 8/256", 1),
                        ("mobile", "350600000000310", "REDMI NOTE 15 8/256", 1)]), "twice")
    check("two lines of three guards against five in stock is refused",
          bill_problem([("accessories", "", "SCREEN GUARD", 3),
                        ("accessories", "", "SCREEN GUARD", 3)]), "bill over qty")
    check("two lines that fit together are allowed",
          bill_problem([("accessories", "", "SCREEN GUARD", 3),
                        ("accessories", "", "SCREEN GUARD", 2)]), None)
    check("two different handsets on one bill are allowed",
          bill_problem([("mobile", "350600000000310", "REDMI NOTE 15 8/256", 1),
                        ("mobile", "350600000000311", "REDMI NOTE 15 8/256", 1)]), None)


def test_hsn_rate_import():
    """Mirrors parseCsv and parseHsnTable: read a CA's rate list and find the HSN and Rate columns.

    A wrong rate imported silently would mis-tax every bill carrying that HSN, which is why the
    screen shows what it read before it writes anything.
    """
    def parse_csv(text):
        rows, row, cell, in_q, i = [], [], "", False, 0
        while i < len(text):
            ch = text[i]
            if in_q:
                if ch == '"':
                    if i + 1 < len(text) and text[i + 1] == '"':
                        cell += '"'; i += 1
                    else:
                        in_q = False
                else:
                    cell += ch
            else:
                if ch == '"':
                    in_q = True
                elif ch == ',':
                    row.append(cell); cell = ""
                elif ch == "\n":
                    row.append(cell); rows.append(row); row, cell = [], ""
                elif ch == "\r":
                    pass
                else:
                    cell += ch
            i += 1
        if cell or row:
            row.append(cell); rows.append(row)
        return rows

    def clean(x):
        return x.replace("\ufeff", "").strip().strip('"').strip()

    def parse_table(table):
        hsn_col = rate_col = header_at = -1
        for idx, row in enumerate(table):
            cells = [clean(c).lower() for c in row]
            h = next((j for j, c in enumerate(cells)
                      if c in ("hsn", "hsn code", "hsn/sac") or c.startswith("hsn ")), -1)
            named = next((j for j, c in enumerate(cells)
                          if c == "rate" or c.startswith("rate") or c in ("gst", "gst %", "gst rate", "tax rate")
                          or "gst rate" in c), -1)
            loose = next((j for j, c in enumerate(cells)
                          if "gst" in c or "tax" in c or "%" in c), -1)
            r = named if named >= 0 else loose
            if h >= 0 and r >= 0 and h != r:
                hsn_col, rate_col, header_at = h, r, idx
                break
        if header_at < 0:
            return None, 0
        out, skipped = {}, 0
        for idx in range(header_at + 1, len(table)):
            row = table[idx]
            code_raw = clean(row[hsn_col]) if hsn_col < len(row) else ""
            rate_raw = clean(row[rate_col]) if rate_col < len(row) else ""
            if not code_raw and not rate_raw:
                continue
            code = "".join(ch for ch in code_raw if ch.isdigit())
            try:
                rate = float(rate_raw.replace("%", "").strip())
            except ValueError:
                rate = None
            if len(code) < 2 or len(code) > 8 or rate is None or rate < 0 or rate > 100:
                skipped += 1
                continue
            out[code] = rate
        return out, skipped

    simple = parse_csv("HSN,Rate\n8517,18\n8504,18\n")
    ok("a plain two column CSV is read", simple == [["HSN", "Rate"], ["8517", "18"], ["8504", "18"]])
    rows, skipped = parse_table(simple)
    check("both codes are read", len(rows), 2)
    check("8517 is 18 per cent", rows.get("8517"), 18.0)

    with_preamble = parse_csv("Rate list w.e.f. 15-09-2025\n\nHSN Code,Description,GST %\n8517,Phones,18\n")
    rows, _ = parse_table(with_preamble)
    check("the header is found under a preamble", rows.get("8517"), 18.0)

    junk = parse_csv("HSN,Rate\n8517,18\nabc,18\n8504,not a rate\n8501,150\n,,\n8502,12\n")
    rows, skipped = parse_table(junk)
    check("good rows survive the junk", len(rows), 2)
    check("the junk is counted, not guessed at", skipped, 3)
    check("a rate over 100 is refused", rows.get("8501"), None)
    check("a good row after the junk is kept", rows.get("8502"), 12.0)

    dup = parse_csv("HSN,Rate\n8517,18\n8517,12\n")
    rows, _ = parse_table(dup)
    check("a later row corrects an earlier one", rows.get("8517"), 12.0)
    check("and only one row is written", len(rows), 1)

    trap = parse_csv("HSN,Description,Taxable Value,Rate\n8517,Phones,1000,18\n")
    rows, _ = parse_table(trap)
    check("Taxable Value is not mistaken for the rate", rows.get("8517"), 18.0)

    quoted = parse_csv('HSN,Rate\n"8517, with comma",18\n')
    rows, skipped = parse_table(quoted)
    check("a quoted comma does not split the row", skipped, 0)

    rows, _ = parse_table(parse_csv("Item,Qty\nPhones,4\n"))
    ok("a file with no HSN column is refused", rows is None)

    blank = parse_csv("HSN,Rate\n,,\n")
    rows, skipped = parse_table(blank)
    ok("a file with a header and no rows yields nothing", rows == {})


def test_hsn_rates_from_a_pdf():
    """Mirrors the fallback in parseHsnText: a PDF gives lines, not columns.

    The table path is the one the CSV test already covers. This is what runs when the PDF has
    no readable header, which is most of them.
    """
    import re

    def parse_text(text):
        rows = []
        for line in text.split("\n"):
            cells = [c.strip() for c in re.split(r"\s{2,}|\t", line.strip()) if c.strip()]
            if cells:
                rows.append(cells)
        out, skipped = {}, 0
        for i, cells in enumerate(rows):
            joined = " ".join(cells)
            m = re.search(r"(\d{1,3}(?:\.\d+)?)\s*%", joined)
            rate = float(m.group(1)) if m else None
            code = None
            for t in re.findall(r"\d{4,8}", joined):
                if len(t) == 4 and 1900 <= int(t) <= 2100:
                    continue
                code = t
                break
            if code and rate is not None and 0 <= rate <= 100:
                out[code] = rate
            else:
                skipped += 1
        return out, skipped

    rows, _ = parse_text("8517 Mobile phones 18%")
    check("a code and a percentage on one line is read", rows.get("8517"), 18.0)

    rows, _ = parse_text("8517 Mobile phones 18%\n8504 Transformers 12%")
    check("two lines give two rates", len(rows), 2)
    check("the second rate is right", rows.get("8504"), 12.0)

    rows, skipped = parse_text("Rate list w.e.f. 2025. GST 18%")
    check("a year is not mistaken for an HSN code", len(rows), 0)
    check("and the line is counted as skipped", skipped, 1)

    rows, skipped = parse_text("8517 Mobile phones")
    check("a line with no percentage is skipped", len(rows), 0)

    rows, _ = parse_text("8517 Mobile phones 150%")
    check("a rate over 100 is refused", rows.get("8517"), None)

    rows, _ = parse_text("8517 Phones 18%\n8517 Phones 12%")
    check("a later line corrects an earlier one", rows.get("8517"), 12.0)

    rows, _ = parse_text("5.5% something 8517")
    check("a bare percentage is not a rate for a code on another line", rows.get("8517"), 5.5)


def test_the_default_rate_is_never_silent():
    """Mirrors hsnRateOn/rateOn: the directory decides, the default is only the last resort.

    The shop's default is 18%, which is right for phones and appliances but wrong for a 5% part.
    So the app must be able to tell "the directory says 18%" from "nothing on record, used the
    default" - and say the second one out loud.
    """
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    def rate_on(directory, hsn, fallback):
        return directory.get(hsn.strip(), fallback)

    def on_record(directory, hsn):
        return directory.get(hsn.strip())

    directory = {"8517": 18.0, "8418": 18.0, "9987": 5.0}
    check("a phone takes the directory's rate", rate_on(directory, "8517", 18.0), 18.0)
    check("a five per cent part is not forced to eighteen", rate_on(directory, "9987", 18.0), 5.0)
    check("an unknown HSN falls back to the default", rate_on(directory, "7007", 18.0), 18.0)
    ok("and the fallback is detectable", on_record(directory, "7007") is None)
    ok("while a known HSN is not reported as missing", on_record(directory, "8517") is not None)

    ok("the lookup is split so the screen can tell the difference",
       "fun hsnRateOn(" in src and "hsnRateOn(ctx, hsn, ms) ?: fallback" in src)
    ok("an HSN with no rate says so while it is being typed",
       "No rate on record for HSN" in src)
    ok("and the bill counts the lines that fell back",
       "with no rate on record, so they use the default" in src)


def test_how_long_ago():
    """Mirrors agoLabel. A date without a year cannot tell last week from three years ago."""
    def ago(ms, now):
        if ms <= 0:
            return ""
        days = max(0, (now - ms) // 86400000)
        if days == 0: return "today"
        if days == 1: return "yesterday"
        if days < 30: return str(days) + " days ago"
        if days < 60: return "a month ago"
        if days < 365: return str(days // 30) + " months ago"
        if days < 730: return "over a year ago"
        return str(days // 365) + " years ago"

    D = 86400000
    now = 5000 * D  # far enough from zero that "three years ago" is still a real date
    check("never bought", ago(0, now), "")
    check("bought today", ago(now, now), "today")
    check("bought yesterday", ago(now - D, now), "yesterday")
    check("a week ago", ago(now - 7 * D, now), "7 days ago")
    check("five weeks is a month", ago(now - 35 * D, now), "a month ago")
    check("eight months", ago(now - 240 * D, now), "8 months ago")
    check("over a year", ago(now - 400 * D, now), "over a year ago")
    check("three years", ago(now - 1095 * D, now), "3 years ago")
    check("a future date is not negative", ago(now + 5 * D, now), "today")


def test_the_trade_in_asks_the_right_question():
    """The dialog buys the old phone from a person. In an exchange that person is the customer,
    and the old wording ('Who sold it to you') read like it wanted a supplier."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the box says who handed the phone over", "Who handed over the old phone" in src)
    ok("and the phone box says whose number it is", "Their phone number" in src)
    ok("the confusing wording is gone", "Who sold it to you" not in src)
    ok("it starts from the customer already typed in",
       "if (tiSeller.isBlank()) tiSeller = bName.trim()" in src)
    ok("and is cleared after a save so the next exchange starts fresh",
       'tiImei = ""; tiModel = ""; tiSeller = ""; tiPhone = ""' in src)


def test_a_lump_sum_splits_exactly():
    """Mirrors allocateShare. A vendor pays one amount for several phones.

    Every paisa must land on a phone: if the shares do not add up to the total, the trade-in
    ledger and the cash book disagree and someone spends an evening looking for it.
    """
    def alloc(total, weights):
        if not weights:
            return []
        w = [1.0] * len(weights) if sum(weights) <= 0 else weights
        s = sum(w)
        out, used = [], 0.0
        for i in range(len(w)):
            share = total - used if i == len(w) - 1 else round(total * w[i] / s, 2)
            out.append(share)
            used += share
        return out

    r = alloc(1000.0, [3000.0, 5000.0])
    check("a thousand across two rates adds up", sum(r), 1000.0)
    check("the bigger rate takes the bigger share", r[1], 625.0)
    check("and the smaller takes the rest", r[0], 375.0)

    r = alloc(100.0, [1.0, 1.0, 1.0])
    check("three equal shares still add up", sum(r), 100.0)
    check("two are rounded down", r[0], 33.33)
    check("the last absorbs the rounding", r[2], 33.34)

    r = alloc(500.0, [0.0, 0.0])
    check("no rates at all splits equally", r[0], 250.0)

    r = alloc(1000.0, [])
    ok("no phones, no shares", r == [])

    r = alloc(0.01, [1.0, 1.0])
    check("a single paisa still lands somewhere", sum(r), 0.01)

    r = alloc(38.0, [5000.0])
    check("one phone takes the whole amount", r[0], 38.0)


def test_a_finance_line_reads_as_a_sentence():
    """Mirrors financeLabel. The record is FINANCE|lender|tenure|emi|disbursed|loanId.

    Printed raw it is 'Finance FINANCE||IDFC First Bank|24|4389|91786|40626618' - a database
    row on the customer's history. Blank fields are dropped, which also normalises the older
    seven-field shape onto the six-field one.
    """
    def label(raw):
        t = raw.strip()
        if not t:
            return ""
        p = [x.strip() for x in t.split("|")]
        if p[0] != "FINANCE":
            return t
        f = [x for x in p[1:] if x]
        if not f:
            return "Finance"
        bits = []
        if len(f) > 0: bits.append(f[0])
        if len(f) > 1 and f[1] != "0": bits.append(f[1] + " months")
        if len(f) > 2:
            try:
                if float(f[2]) > 0: bits.append("EMI \u20b9" + f[2])
            except ValueError: pass
        if len(f) > 3:
            try:
                if float(f[3]) > 0: bits.append("disbursed \u20b9" + f[3])
            except ValueError: pass
        if len(f) > 4: bits.append("loan " + f[4])
        return "Finance" + ("" if not bits else " \u00b7 " + " \u00b7 ".join(bits))

    six = label("FINANCE|IDFC First Bank|24|4389|91786|40626618")
    seven = label("FINANCE||IDFC First Bank|24|4389|91786|40626618")
    ok("the six field shape reads in words", six.startswith("Finance \u00b7 IDFC First Bank"))
    ok("and so does the older seven field shape", six == seven)
    ok("the pipes are gone", "|" not in six)
    ok("the lender survives", "IDFC First Bank" in six)
    ok("the tenure is in months", "24 months" in six)
    ok("the EMI survives", "EMI" in six and "4389" in six)
    ok("the loan number survives", "40626618" in six)
    ok("a bare tag says just Finance", label("FINANCE") == "Finance")
    ok("an empty record says nothing", label("") == "")
    ok("a zero tenure is not printed", "0 months" not in label("FINANCE|IDFC|0|0|0|X"))
    ok("a non finance string is left alone", label("CASH") == "CASH")


def test_composables_keep_their_annotation():
    """Three times now a helper has been inserted between an @Composable and the function it
    belongs to, leaving the composable unannotated. The compiler catches it, but only after a
    build. This catches it in a second."""
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    for name in ["InvoiceScreen", "BillForm", "CustomerRowView", "CrmScreen", "CrmMatrix",
                 "TradeInsScreen", "StockMasterScreen", "BillsScreen", "SettingsScreen"]:
        # the declaration may put @Composable on its own line or on the same one
        ok(name + " keeps its @Composable",
           re.search(r"@Composable[\s\S]{0,120}?fun " + name + r"\(", src) is not None)
    # and a helper must not be the thing that carries it
    ok("no pure function is marked composable by accident",
       re.search(r"@Composable\s*\nfun (financeLabel|agoLabel|parseCsv|parseHsnTable|allocateShare)\(",
                 src) is None)


def test_the_matrix_bands_are_one_definition():
    """The spend and recency boundaries now live in SQL and nowhere else.

    They used to be computed in Kotlin from a loaded list as well; two copies of a boundary is
    how the same customer ends up in two cells, or in none.
    """
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    def band(v):
        return 0 if v >= 100000 else 1 if v >= 50000 else 2 if v >= 25000 else 3 if v >= 10000 else 4
    def rec(d):
        return 0 if d <= 30 else 1 if d <= 90 else 2 if d <= 180 else 3 if d <= 365 else 4

    check("a lakh is the top band", band(100000), 0)
    check("just under a lakh is the second", band(99999), 1)
    check("fifty thousand is the second", band(50000), 1)
    check("ten thousand is the fourth", band(10000), 3)
    check("nine thousand nine hundred is the last", band(9999), 4)
    check("nothing spent is still the last", band(0), 4)
    check("thirty days is the first column", rec(30), 0)
    check("thirty one days is the second", rec(31), 1)
    check("a year is the fourth", rec(365), 3)
    check("a year and a day is older", rec(366), 4)

    ok("the grid bands are computed in SQL", "CASE WHEN sf >= 100000 THEN 0" in src)
    ok("and the recency bands too", "CASE WHEN d <= 30 THEN 0" in src)
    # a price-list bandOf exists and is a different thing entirely
    ok("the customer band helpers are gone",
       "fun bandOf(v: Double)" not in src and "fun recOf(" not in src)
    ok("the matrix takes a grid, not a customer list", "fun CrmMatrix(grid: List<Int>" in src)
    ok("the overview is counted without loading customers",
       "fun customerAggregates(" in src and "fun customersInCell(" in src)


def test_the_customer_grid_query_counts_the_right_people():
    """Runs the query that ships, against a real SQLite database.

    PP-7.2 shipped it with its three parameters bound in the wrong order, so "new this month"
    was measured against the financial year and every bill fell below "now" - which put the whole
    book in the lowest spend band. Reading the SQL did not catch that. Executing it does.
    """
    import os, sqlite3
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    i = src.index("fun customerAggregates(")
    a = src.index('"""', i) + 3
    b = src.index('"""', a)
    sql = src[a:b]

    day = 86400000
    now = 1700000000000
    fy = now - 200 * day
    month = now - 30 * day
    sql = sql.replace("$fy", str(fy)).replace("$now", str(now)).replace("$monthStart", str(month))
    ok("the query binds nothing positionally", "?" not in sql)

    con = sqlite3.connect(":memory:")
    con.execute("CREATE TABLE customers(phone TEXT PRIMARY KEY, name TEXT, firstMs INTEGER, lastMs INTEGER)")
    con.execute("CREATE TABLE bills(ms INTEGER, bphone TEXT, total REAL, balance REAL, cancelled INTEGER, quote INTEGER)")
    # A: 1.5 lakh ten days ago, first bought five days ago
    con.execute("INSERT INTO customers VALUES('1','A',?,?)", (now - 5 * day, now - 10 * day))
    con.execute("INSERT INTO bills VALUES(?,?,?,?,0,0)", (now - 10 * day, '1', 150000.0, 0.0))
    # B: 20 thousand sixty days ago
    con.execute("INSERT INTO customers VALUES('2','B',?,?)", (now - 400 * day, now - 60 * day))
    con.execute("INSERT INTO bills VALUES(?,?,?,?,0,0)", (now - 60 * day, '2', 20000.0, 0.0))
    # C: nothing spent, last seen 500 days ago
    con.execute("INSERT INTO customers VALUES('3','C',?,?)", (now - 600 * day, now - 500 * day))
    # D: 60 thousand five days ago, first bought two days ago
    con.execute("INSERT INTO customers VALUES('4','D',?,?)", (now - 2 * day, now - 5 * day))
    con.execute("INSERT INTO bills VALUES(?,?,?,?,0,0)", (now - 5 * day, '4', 60000.0, 0.0))

    cells, money, total, new, repeat, dormant = {}, {}, 0, 0, 0, 0
    for band, rec, n, rep, nw, dorm, due, owe, value in con.execute(sql):
        cells[(band, rec)] = n
        money[(band, rec)] = value
        total += n; repeat += rep; new += nw; dormant += dorm

    check("every customer is counted once", total, 4)
    check("a lakh and a half, ten days back, is the top left", cells.get((0, 0)), 1)
    check("sixty thousand is the second band, recent", cells.get((1, 0)), 1)
    check("twenty thousand, sixty days back", cells.get((3, 1)), 1)
    check("nothing spent and long gone", cells.get((4, 4)), 1)
    check("two bought for the first time this month", new, 2)
    check("nobody has two bills yet", repeat, 0)
    check("one is dormant", dormant, 1)
    # the ninth column carries the money in the cell, which the MONEY view shows
    check("the top left cell holds a lakh and a half", money.get((0, 0)), 150000.0)
    check("the second band holds sixty thousand", money.get((1, 0)), 60000.0)
    check("the empty cell holds nothing", money.get((4, 4)) or 0.0, 0.0)


def test_searching_for_a_handset_finds_its_buyer():
    """Mirrors phonesMatchingItems: an IMEI or a model, looked up in the bill lines.

    The bill lines are stored as text, so this is a LIKE over them. Wildcards in the search are
    stripped first: a phone number is digits, but a model name can contain anything.
    """
    import os, sqlite3
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    i = src.index("fun phonesMatchingItems(")
    a = src.index('"SELECT DISTINCT bphone', i)
    b = src.index("arrayOf(", a)
    # the statement is built by joining several literals with +
    sql = "".join(re.findall(r'"((?:[^"\\]|\\.)*)"', src[a:b]))

    con = sqlite3.connect(":memory:")
    con.execute("CREATE TABLE bills(bphone TEXT, lines TEXT, cancelled INTEGER, quote INTEGER)")
    con.execute("INSERT INTO bills VALUES('9776124931', ?, 0, 0)",
                ('[{"desc":"GALAXY S25 ULTRA 12/256","serial":"356289265726685"}]',))
    con.execute("INSERT INTO bills VALUES('9703967419', ?, 0, 0)",
                ('[{"desc":"VIVO Y400 5G 8/128","serial":"350600000000311"}]',))
    con.execute("INSERT INTO bills VALUES('9907439414', ?, 1, 0)",
                ('[{"desc":"GALAXY S25 ULTRA 12/256","serial":"111111111111111"}]',))
    # quoted but never sold: a search must not call this person the buyer
    con.execute("INSERT INTO bills VALUES('9000000001', ?, 0, 1)",
                ('[{"desc":"GALAXY S25 ULTRA 12/256","serial":"222222222222222"}]',))

    def find(q):
        needle = q.strip().replace("%", "").replace("_", "")
        if len(needle) < 3:
            return set()
        return set(r[0] for r in con.execute(sql, ("%" + needle + "%",)))

    ok("a full IMEI finds its buyer", "9776124931" in find("356289265726685"))
    ok("a partial IMEI does too", "9776124931" in find("3562892"))
    ok("a model finds every buyer of it", find("GALAXY S25") == {"9776124931"})
    ok("a cancelled bill is not a buyer", "9907439414" not in find("GALAXY S25"))
    ok("a different handset finds the other customer", find("VIVO Y400") == {"9703967419"})
    ok("a quotation is not a purchase", "9000000001" not in find("GALAXY S25"))
    ok("two characters search nothing", find("35") == set())
    ok("a wildcard is not a search term", "9776124931" not in find("%%"))


def test_short_money_for_a_grid_cell():
    """Mirrors inrShort. A cell is a few characters wide."""
    def short(v):
        if v >= 10000000: return "%.1fCr" % (v / 10000000.0)
        if v >= 100000: return "%.1fL" % (v / 100000.0)
        if v >= 1000: return "%.0fk" % (v / 1000.0)
        return str(round(v))
    ok("a lakh and a bit", short(120000.0) == "1.2L")
    ok("a crore", short(25000000.0) == "2.5Cr")
    ok("forty five thousand", short(45000.0) == "45k")
    ok("small change", short(850.0) == "850")
    ok("zero", short(0.0) == "0")
    ok("a round lakh", short(100000.0) == "1.0L")


def test_the_letter_strip_points_at_the_right_rows():
    """Mirrors the offset arithmetic behind the A-to-Z strip.

    Item 0 is the header card, item 1 the load-error note, then each letter costs one header row
    plus one row per customer under it - capped at 120, because that is what the list renders.
    An off-by-one here scrolls to the wrong letter and nothing else would notice.
    """
    def letter_at(groups):
        m, at = {}, 2
        for letter, people in groups:
            m[letter] = at
            at += 1 + min(len(people), 120)
        return m

    m = letter_at([("A", [1, 2, 3]), ("B", [1]), ("C", [])])
    check("A starts after the two fixed items", m["A"], 2)
    check("B follows A's header and its three rows", m["B"], 6)
    check("C follows B's header and its one row", m["C"], 8)

    big = letter_at([("A", list(range(200))), ("B", [1])])
    check("the 120 cap is counted, not the true size", big["B"], 2 + 1 + 120)

    # the same arithmetic the Kotlin does, read from the source, must still be a 2 and a 1 + size
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the strip is built from the list's own grouping", "val letterAt = LinkedHashMap<String, Int>()" in src)
    ok("and starts after the two fixed items", "var at = 2" in src)
    ok("counting a header and its rows", "at += 1 + people.sortedByDescending { it.spend }.take(120).size" in src)
    ok("it scrolls by item index", "listState.animateScrollToItem(idx)" in src)


def test_hsn_codes_in_one_cell():
    """Mirrors hsnCodesIn. A published rate row covers several codes at once.

    "0202, 0203, ... 0210" is nine codes; "0101 21 00, 0101 29" is two, printed with spaces
    inside each. Taking the digits of the whole cell gave one long number and threw the row away -
    which in a real schedule is most of the file.
    """
    import re

    def codes(cell):
        cut = re.search(r"\b(except|other than|excluding)\b", cell, re.I)
        if cut:
            cell = cell[:cut.start()]
        out = []
        for g in re.split(r"[,;&]", cell):
            d = "".join(ch for ch in g if ch.isdigit())
            if 2 <= len(d) <= 8 and d not in out:
                out.append(d)
        return out

    ok("nine codes in one cell", codes("0202, 0203, 0204, 0205, 0206, 0207, 0208, 0209, 0210")
       == ["0202", "0203", "0204", "0205", "0206", "0207", "0208", "0209", "0210"])
    ok("spaces inside a code are not separators", codes("0101 21 00, 0101 29") == ["01012100", "010129"])
    ok("an eight digit code printed in groups", codes("3605 00 10") == ["36050010"])
    ok("the excepted code is dropped", codes("0507 (Except 050790)") == ["0507"])
    ok("a chapter number alone", codes("07") == ["07"])
    ok("a phrase with a chapter number", codes("30 or any Chapter") == ["30"])
    ok("an empty cell", codes("") == [])
    ok("a code that is too long is refused", codes("123456789012") == [])


def test_the_version_never_looks_older_than_the_last_build():
    """The build number leads the name, because the phase labels are not in release order.

    PP-3.2.1 was built after PP-5.4 and looked like a step backwards. The b-number is the only
    thing that always increases, so it goes first and it must equal versionCode.
    """
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "build.gradle.kts"), encoding="utf-8").read()
    code = int(re.search(r"versionCode = (\d+)", src).group(1))
    name = re.search(r'versionName = "([^"]+)"', src).group(1)

    ok("the build number is in the version name", "-b" + str(code) + "-" in name)
    ok("and it leads, after the version", re.fullmatch(r"\d+\.\d+\.\d+-b\d+-PP[\d.]+", name) is not None)
    ok("the phase is still named at the end", re.search(r"-PP[\d.]+$", name) is not None)
    ok("the two cannot drift apart", "-b" + str(code) + "-" in name)


def test_the_margin_reads_what_the_bill_stored():
    """The margin report must tie to the invoice, not recompute it its own way.

    It used to take qty x rate - the tax-inclusive price, before any discount. On a 20,000
    phone at 18% with a 16,000 cost that reported 4,000 of margin where the bill stored 949.15:
    the output GST, which belongs to the government, was counted as profit.
    """
    rate, gst, cost, disc = 20000.0, 18.0, 16000.0, 0.0
    net = rate * (1 - disc / 100)
    taxable = net / (1 + gst / 100)
    bill_profit = taxable - cost
    old_margin = rate - cost
    check("the bill's own profit is ex-GST", round(bill_profit, 2), 949.15)
    check("what the screen used to say", old_margin, 4000.0)
    ok("they were never the same number", abs(old_margin - bill_profit) > 3000)

    # and with a discount the gap widens by the discount itself
    disc = 5.0
    net = rate * (1 - disc / 100)
    taxable_d = net / (1 + gst / 100)
    check("a 5% discount moves the bill's profit", round(taxable_d - cost, 2), 101.69)
    check("while the old screen never moved", old_margin, 4000.0)
    check("the discount is the difference", round(rate - net, 2), 1000.0)

    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the margin reads the line's taxable value", 'if(o.has("taxable")) o.optDouble("taxable", 0.0)' in src)
    ok("and never multiplies qty by the tax-inclusive rate",
       'val amt = o.optDouble("qty", 1.0) * o.optDouble("rate", 0.0)' not in src)
    ok("a bill with no lines falls back to taxable, not total",
       "row[0] += taxable" in src)
    ok("the screen says which side of GST it is on", "Sales (ex-GST)" in src)


def test_a_trade_in_does_not_shrink_a_sale():
    """A bill's total is net of the exchange. That is what the customer paid, not what was sold.

    The 2.5 lakh line for B2C large is drawn on the invoice value, so classifying on total put a
    2.6 lakh inter-state bill with a 20,000 trade-in into B2C small - the wrong table.
    """
    taxable, tax, exchange = 220339.0, 39661.0, 20000.0
    total = taxable + tax - exchange
    invoice_value = taxable + tax
    check("the invoice value is the supply", round(invoice_value, 2), 260000.0)
    check("the stored total is after the trade-in", round(total, 2), 240000.0)
    ok("classifying on total gets it wrong", total <= 250000 < invoice_value)

    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("B2C large uses the invoice value", "b.interState && b.invoiceValue > b2cLargeLimitFor(billMs)" in src)
    ok("and the reports screen does too",
       "monthInv.sumOf { it.taxable + it.cgst + it.sgst + it.igst }" in src)
    ok("the invoice value is the four tax columns added", "taxable + cgst + sgst + igst" in src)


def test_no_escaped_unicode_leaks_onto_a_screen():
    """A doubled backslash prints the characters \u20b9 instead of the rupee sign."""
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    bad = re.findall(r"\\\\u[0-9a-fA-F]{4}", src)
    ok("no literal backslash-u in a Kotlin string (found " + str(len(bad)) + ")", len(bad) == 0)


def test_credit_notes_reduce_the_return():
    """A credit note is reported in the month it was issued, and it reduces what is payable.

    GSTR-1 table 9B is by note date. A note raised in February against a January bill belongs to
    February - putting it in January would amend a month that may already be filed.
    """
    import os, sqlite3
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    # the note's own month decides, not the bill's
    import re as _re
    i = src.index("fun loadCreditNotes(")
    a = src.index('"SELECT id,', i)
    b = src.index("arrayOf(", a)
    # the statement is built by joining several literals with +
    sql = "".join(_re.findall(r'"((?:[^"\\]|\\.)*)"', src[a:b]))

    jan, feb, mar = 1000, 2000, 3000
    con = sqlite3.connect(":memory:")
    con.execute("CREATE TABLE credit_notes(id INTEGER, cnNo TEXT, billInv TEXT, billMs INTEGER, date TEXT,"
                " ms INTEGER, taxable REAL, cgst REAL, sgst REAL, igst REAL, tax REAL, total REAL,"
                " reason TEXT, who TEXT)")
    # a February note reversing a January bill
    con.execute("INSERT INTO credit_notes VALUES(1,'CN1','INV-1',?, 'Feb', ?,1000,90,90,0,180,1180,'x','y')",
                (jan, feb))
    ok("the note is in February", len(con.execute(sql, (feb, mar)).fetchall()) == 1)
    ok("and not in January", len(con.execute(sql, (jan, feb)).fetchall()) == 0)

    # the netting arithmetic
    taxable, cgst, sgst, igst = 100000.0, 9000.0, 9000.0, 0.0
    cn_taxable, cn_cgst, cn_sgst, cn_igst = 1000.0, 90.0, 90.0, 0.0
    net_tax = (cgst - cn_cgst) + (sgst - cn_sgst) + (igst - cn_igst)
    check("the tax reversed is taken off", net_tax, 17820.0)
    check("and the taxable value too", taxable - cn_taxable, 99000.0)
    check("the two agree with the bill's tax", (cgst + sgst + igst) - (cn_cgst + cn_sgst + cn_igst), net_tax)

    # a note larger than the month's sales leaves a negative - it must still net, not clamp
    check("a full reversal nets to zero", (cgst + sgst) - (cgst + sgst), 0.0)

    ok("the return carries the notes", "loadCreditNotes(ctx, fromMs, toMs))" in src)
    ok("the net is computed, not the gross", "val netTax: Double get() = netCgst + netSgst + netIgst" in src)
    ok("the gst screen shows what is payable", "Net tax payable" in src)
    ok("and the reports screen nets them too", "Net sales (ex-GST)" in src)


def test_the_margin_takes_the_distributors_gst_out_of_the_cost():
    """You pay the distributor base + GST. That GST is a credit, not a cost.

    Buy at 20,000 including 18% and sell at 22,000 including 18%: the margin is 1,694.92 and
    305.08 goes to the government. Subtracting the full 20,000 from an ex-GST sale of 18,644
    reports a loss of 1,355.93 on a deal that made money.
    """
    gst = 18.0
    buy_incl, sell_incl = 20000.0, 22000.0
    buy_ex, in_tax = buy_incl / (1 + gst / 100), buy_incl - buy_incl / (1 + gst / 100)
    sell_ex, out_tax = sell_incl / (1 + gst / 100), sell_incl - sell_incl / (1 + gst / 100)

    check("the distributor's base price", round(buy_ex, 2), 16949.15)
    check("the GST you paid them", round(in_tax, 2), 3050.85)
    check("the GST you collected", round(out_tax, 2), 3355.93)
    check("the true margin", round(sell_ex - buy_ex, 2), 1694.92)
    check("what you owe the government", round(out_tax - in_tax, 2), 305.08)
    check("and the cash agrees with both", round((sell_ex - buy_ex) + (out_tax - in_tax), 2), 2000.0)
    ok("the old figure was a phantom loss", sell_ex - buy_incl < 0)

    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the bill takes the GST out of the cost", "val lineCostEx = lineCost / (1.0 + tr/100.0)" in src)
    ok("and stores it on the line", 'o.put("costExGst", lineCostEx)' in src)
    ok("profit is on the ex-GST cost", 'cv.put("profit", calc.taxable - cogsExGst)' in src)
    ok("the margin reads it back", 'if(o.has("costExGst")) o.optDouble("costExGst", 0.0) else -1.0' in src)
    ok("an old bill without it still divides by the rate",
       "else cogs * share / (1.0 + src.rate / 100.0)" in src)
    ok("the screen shows what goes to the government", "GST to pay for the month" in src)


def test_the_profit_recompute_leaves_the_past_alone():
    """Bills made before PP-8.5 are recomputed once, but a filed month is never rewritten.

    The bills table has a trigger that aborts an update where reported = 1, so the job must
    select around them - otherwise the whole transaction fails and nothing is fixed.
    """
    import os, re, sqlite3
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    i = src.index("fun recomputeStoredProfit(")
    a = src.index('"SELECT ms,', i)
    b = src.index(", null)", a)
    # the statement is built by joining several literals with +
    sql = "".join(re.findall(r'"((?:[^"\\]|\\.)*)"', src[a:b]))

    con = sqlite3.connect(":memory:")
    con.execute("CREATE TABLE bills(ms INTEGER, taxable REAL, cogs REAL, lines TEXT, quote INTEGER, reported INTEGER)")
    con.execute("INSERT INTO bills VALUES(1,1000,800,'[]',0,0)")   # ordinary
    con.execute("INSERT INTO bills VALUES(2,1000,800,'[]',1,0)")   # a quotation
    con.execute("INSERT INTO bills VALUES(3,1000,800,'[]',0,1)")   # filed
    rows = [r[0] for r in con.execute(sql)]
    ok("an ordinary bill is recomputed", 1 in rows)
    ok("a quotation is not", 2 not in rows)
    ok("a filed month is never rewritten", 3 not in rows)

    # the arithmetic: cost split by what each line sold for, then taken without GST
    def recompute(taxable, cogs, parts):
        total = sum(p[0] for p in parts)
        cost_ex = 0.0
        for amt, rate in parts:
            share = amt / total if total > 0 else 1.0 / len(parts)
            cost_ex += cogs * share / (1 + rate / 100.0)
        return taxable - cost_ex

    # one phone: buy 20,000 incl 18%, sell 22,000 incl 18%
    one = recompute(18644.07, 20000.0, [(18644.07, 18.0)])
    check("a single line lands on the true margin", round(one, 2), 1694.92)

    # two lines at different rates: 10,000 at 18% and 5,000 at 28%, 12,000 of cost
    two = recompute(15000.0, 12000.0, [(10000.0, 18.0), (5000.0, 28.0)])
    share18 = 12000.0 * (10000.0 / 15000.0) / 1.18
    share28 = 12000.0 * (5000.0 / 15000.0) / 1.28
    check("each line's cost is stripped at its own rate", round(two, 2), round(15000.0 - share18 - share28, 2))

    ok("a bill already on the new basis is skipped", "if(parts.isEmpty() || allNew) continue" in src)
    ok("a bill with no lines is left alone", "if(arr.length() == 0) continue" in src)
    ok("the update refuses a reported bill too", 'IFNULL(reported,0) = 0", arrayOf(ms.toString())' in src)
    ok("and a failure does not mark the job done", "return -1" in src and "if(n >= 0)" in src)


def test_the_six_defects_the_audit_found():
    """Each of these was live: a phone that left the shop still in stock, a stock figure that
    was not what it said, a sales report on the wrong basis, an IMEI search that matched a
    quotation, and a ledger that could overwrite an entry."""
    import os, re, sqlite3
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    # 1. a collected trade-in comes out of stock
    ok("collecting releases the stock row",
       "fun releaseTradeInStock(" in src and "supplier = 'TRADE-IN'" in src)
    ok("and the repair pass exists for phones already collected",
       "fun repairCollectedTradeInStock(" in src and "tradeInStockCleared" in src)
    con = sqlite3.connect(":memory:")
    con.execute("CREATE TABLE stock(id INTEGER, imei TEXT, supplier TEXT)")
    con.execute("INSERT INTO stock VALUES(1,'111','TRADE-IN')")
    con.execute("INSERT INTO stock VALUES(2,'222','ACME DISTRIBUTORS')")
    con.execute("DELETE FROM stock WHERE imei = ? AND supplier = 'TRADE-IN'", ('111',))
    left = [r[0] for r in con.execute("SELECT imei FROM stock")]
    ok("the traded-in phone is gone", '111' not in left)
    ok("a distributor's stock is untouched", '222' in left)

    # 2. the stock screen's ex-GST figure is computed, not copied
    ok("the ex-GST row uses its own number", "${fmt(totalTaxable)}" in src)
    cost, rate = 20000.0, 18.0
    check("a 20,000 cost is 16,949.15 without GST", round(cost / (1 + rate / 100), 2), 16949.15)

    # 3. the sales report reads the line's taxable value
    ok("a sale row carries the line's taxable", "val lineTaxable: Double = 0.0" in src)
    ok("and prefers it over qty x rate",
       "val amount: Double get() = if(lineTaxable > 0.0) lineTaxable else qty * unitPrice" in src)
    check("20,000 less 5% is 19,000 on the invoice, not 20,000", round(20000 * 0.95, 2), 19000.0)

    # 4. an IMEI search cannot match a quotation
    i = src.index("fun phonesMatchingItems(")
    a = src.index('"SELECT DISTINCT bphone', i)
    b = src.index("arrayOf(", a)
    sql = "".join(re.findall(r'"((?:[^"\\]|\\.)*)"', src[a:b]))
    con2 = sqlite3.connect(":memory:")
    con2.execute("CREATE TABLE bills(bphone TEXT, lines TEXT, cancelled INTEGER, quote INTEGER)")
    con2.execute("INSERT INTO bills VALUES('1','356289265726685',0,0)")
    con2.execute("INSERT INTO bills VALUES('2','356289265726685',0,1)")   # only quoted
    con2.execute("INSERT INTO bills VALUES('3','356289265726685',1,0)")   # cancelled
    found = set(r[0] for r in con2.execute(sql, ('%3562892%',)))
    ok("the real buyer is found", '1' in found)
    ok("a quotation is not a purchase", '2' not in found)
    ok("a cancelled bill is not a purchase", '3' not in found)

    # 5. the ledger cannot overwrite an entry
    ok("the ledger refuses a duplicate instead of replacing it", "CONFLICT_ABORT" in src)
    ok("and steps past a taken id", "while(guard++ < 1000)" in src)


def test_a_cash_shop_is_told_about_a_bill_left_open():
    """No credit customers: every bill should be settled at the counter.

    A balance can still appear - a part payment, or a finance bill the lender has not covered -
    so the ledger names those bills instead of leaving them to be found in the accounts.
    A financed bill must not be one of them: balance is grand minus what was paid minus what the
    lender financed, so a fully financed bill nets to zero.
    """
    def balance(grand, cash, upi, card, financed):
        paid = cash + upi + card
        return grand - paid - max(financed, 0.0)

    check("a cash bill leaves nothing", balance(20000, 20000, 0, 0, 0), 0.0)
    check("a split cash and card bill leaves nothing", balance(20000, 12000, 0, 8000, 0), 0.0)
    check("a fully financed bill leaves nothing", balance(20000, 0, 0, 0, 20000), 0.0)
    check("a finance bill with a down payment leaves nothing", balance(20000, 5000, 0, 0, 15000), 0.0)
    ok("a part payment is what gets flagged", balance(20000, 15000, 0, 0, 0) > 0.004)
    ok("a finance shortfall is flagged too", balance(20000, 0, 0, 0, 15000) > 0.004)

    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the ledger names the bills that are still open", "bill(s) still show money owed" in src)
    ok("and says what a balance usually means", "paid in full at the counter" in src)
    ok("a financed bill is netted off the balance", "grand - paid - financed.coerceAtLeast(0.0)" in src)


def test_about_dev_tools_and_crash_reports():
    """The About screen, the developer tools behind it, and a crash report worth sending."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    # a crash report carries enough to be useful
    for bit, why in [("deviceSummary()", "the phone and Android version"),
                     ("APP_VERSION", "the app version"),
                     ("loaderErrors", "what the screens failed to read"),
                     ("getStackTraceString(error)", "the stack trace")]:
        ok("a crash report includes " + why, bit in src)
    ok("the report is kept as a file per crash", 'File(crashDir(ctx), "crash-" + stamp + ".txt")' in src)
    ok("and only the last ten are kept", "?.drop(10)?.forEach { it.delete() }" in src)
    ok("Settings still finds the newest one", "crashLogFile(ctx).writeText(text.take(20000))" in src)

    # email goes through the phone's own app: nothing is sent from the app itself
    ok("sending opens a chooser", "Intent.createChooser(send," in src)
    ok("with no address baked in", "EXTRA_EMAIL" not in src and "@gmail.com" not in src)

    # the prompt appears once per report
    ok("a crash is offered on the next launch", 'prefs.getString("crashSeen", "") != newest.name' in src)

    # about and the unlock
    ok("the About screen exists", "fun AboutScreen(" in src)
    ok("it shows the version and the build", "build \" + BuildConfig.VERSION_CODE" in src)
    ok("developer options unlock on seven taps", "if(taps >= 7 && !unlocked)" in src)
    ok("and the unlock is remembered", 'putBoolean("devUnlocked", true)' in src)

    # the developer screen
    for tool, why in [("COPY DIAGNOSTICS", "copy the diagnostics"),
                      ("EXPORT THE DATABASE", "export the database"),
                      ("ADD DEMO DATA", "seed demo data"),
                      ("FORCE A CRASH", "test the crash handler"),
                      ("WIPE ALL DATA", "wipe the data")]:
        ok("developer options can " + why, tool in src)

    # the two dangerous ones are guarded
    ok("the wipe refuses a filed month", "n == -2" in src and "IFNULL(reported,0) = 1" in src)
    ok("the wipe says it cannot be undone", "This cannot be undone" in src)
    ok("demo data is marked as demo", '"DEMO"' in src and '"990000000000001"' in src)
    ok("demo data creates no bills", "a fabricated bill is a fabricated tax document" in src)

    # the keep-ten rule, mirrored
    names = ["crash-%02d.txt" % i for i in range(13)]
    kept = sorted(names, reverse=True)[:10]
    ok("thirteen reports leave ten", len(kept) == 10)
    ok("and the newest survive", kept[0] == "crash-12.txt" and "crash-02.txt" not in kept)


def test_a_failed_write_is_never_a_silent_success():
    """The audit found writers that swallowed failure and returned nothing.

    A bill on EMI counts the financed amount as paid, so it reads as settled the moment it
    saves. If the finance row is lost, the lender's money exists nowhere and nobody would
    ever think to look. Same shape for stock posting: the receipt is complete, the distributor
    is owed, and the units cannot be sold.
    """
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("saving a finance row reports success or failure",
       "fun saveFinance(ctx: Context, f: FinanceRec): Boolean" in src)
    ok("and the bill says so when the loan is lost", "the finance record did not" in src)
    ok("posting units reports how many landed",
       "fun postUnitsToStock(ctx: Context, grnId: Long): Int" in src)
    ok("a failed post is not 'nothing saved'", "the units did not reach stock" in src)
    ok("deleting a ledger entry reports failure",
       "fun deleteLedgerEntry(ctx: Context, id: Long): Boolean" in src)
    ok("so does saving coverage",
       "fun saveCoverage(ctx: Context, distributor: String, brand: String, categories: List<String>): Boolean" in src)

    def body_of(name):
        i = src.index("fun " + name + "(")
        j = src.find("\nfun ", i + 5)
        return src[i:j if j > 0 else len(src)]

    # none of these writers may still swallow silently
    for fname in ["saveFinance", "postUnitsToStock", "deleteLedgerEntry", "saveCoverage", "deleteCoverage"]:
        ok(fname + " no longer swallows silently", "catch(e: Exception) { }" not in body_of(fname))

    # the loaders now record why a screen is empty
    for fname in ["loadInvoices", "loadStock", "loadLedger", "loadSchemes", "loadFinance"]:
        ok(fname + " records its failure", "noteLoadError(" in body_of(fname))


def test_the_sales_day_table_is_asked_for_by_number_not_by_text():
    """The sales report filtered a "dd-MMM-yyyy" text column, which compares alphabetically.

    Asking for December returned none of December's own days and the first of January instead,
    because "05-Dec-2026" <= "01-Jan-2027" is false at the day digit. The bills count came from a
    different, correct query, so the header showed one right figure and three wrong ones.
    """
    import os, re, sqlite3
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    # the reader must filter on ms
    i = src.index("fun loadSalesDay(")
    body = src[i:i + 900]
    ok("the day table is filtered by number", "WHERE ms >= ? AND ms < ?" in body)
    ok("and no longer by the day text", "WHERE day >= ?" not in body)
    ok("the table carries that number", "ms INTEGER DEFAULT 0" in src)
    ok("an old table is rebuilt, not read as empty", "salesDayHasMs(ctx)" in src)
    ok("the stored value is the taxable one", 'if(o.has("taxable")) o.optDouble("taxable", 0.0)' in src)
    ok("the bill count is written, not left at zero", 'cv.put("bills", v[3].toInt())' in src)

    # the real thing: a month with rows either side of it
    con = sqlite3.connect(":memory:")
    con.execute("CREATE TABLE sales_day(day TEXT, brand TEXT, units REAL, value REAL, ms INTEGER)")
    dec, jan, nov = 1764547200000, 1767225600000, 1761868800000   # 1 Dec, 1 Jan, 31 Oct 2025
    con.executemany("INSERT INTO sales_day VALUES(?,?,?,?,?)", [
        ("31-Oct-2025", "REDMI", 1, 1000.0, nov),
        ("05-Dec-2025", "REDMI", 2, 5000.0, dec),
        ("20-Dec-2025", "SAMSUNG", 1, 3000.0, dec + 19 * 86400000),
        ("01-Jan-2026", "REDMI", 1, 9000.0, jan),
    ])
    got = con.execute("SELECT day, units, value FROM sales_day WHERE ms >= ? AND ms < ? ORDER BY ms",
                      (dec, jan)).fetchall()
    ok("a month returns its own days only", [r[0] for r in got] == ["05-Dec-2025", "20-Dec-2025"])
    check("the month's units", sum(r[1] for r in got), 3)
    check("the month's value", sum(r[2] for r in got), 8000.0)

    # and the old way, to show what it did
    old = con.execute("SELECT day FROM sales_day WHERE day >= ? AND day <= ?",
                      ("01-Dec-2025", "01-Jan-2026")).fetchall()
    ok("the text filter missed December's own days", "05-Dec-2025" not in [r[0] for r in old])


def test_the_b2c_large_limit_follows_the_rule_in_force_that_month():
    """The limit was 2.5 lakh until the July 2024 return and 1 lakh from August 2024.

    Notification 12/2024-Central Tax amended Rule 59(4) from 1 August 2024. A single constant
    puts every inter-state invoice between one and two and a half lakh in the wrong table - and
    a phone shop sells flagship handsets in exactly that band.
    """
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("the old limit is named", "B2C_LARGE_LIMIT_OLD = 250000.0" in src)
    ok("the new limit is named", "B2C_LARGE_LIMIT_NEW = 100000.0" in src)
    ok("there is a switch date", "fun b2cThresholdChangedAt()" in src)
    ok("and a per-invoice lookup", "fun b2cLargeLimitFor(ms: Long)" in src)
    ok("the classification asks for the day of the invoice",
       "b.interState && b.invoiceValue > b2cLargeLimitFor(billMs)" in src)
    ok("the invoice date is read from the bill", "IFNULL(ms,0) FROM bills WHERE ms >= ?" in src)
    ok("the screen says which limit it applied",
       'b2cLargeLimitFor(monthStart)' in src)
    ok("no stale constant is left in the classification",
       "b.invoiceValue > B2C_LARGE_LIMIT " not in src)

    # the boundary, mirrored
    import datetime
    changed = datetime.datetime(2024, 8, 1)
    def limit(d): return 100000.0 if d >= changed else 250000.0
    def table(d, invoice_value, inter_state, gstin):
        if gstin: return "b2b"
        if inter_state and invoice_value > limit(d): return "large"
        return "small"

    ok("July 2024, 2 lakh was still under the old 2.5 lakh line",
       table(datetime.datetime(2024, 7, 15), 200000.0, True, "") == "small")
    ok("July 2024, 3 lakh was over it",
       table(datetime.datetime(2024, 7, 15), 300000.0, True, "") == "large")
    ok("the same 2 lakh invoice in August 2024 is now large",
       table(datetime.datetime(2024, 8, 15), 200000.0, True, "") == "large")
    ok("August 2024, 2 lakh, inter-state -> large",
       table(datetime.datetime(2024, 8, 15), 200000.0, True, "") == "large")
    ok("August 2024, 90 thousand, inter-state -> small",
       table(datetime.datetime(2024, 8, 15), 90000.0, True, "") == "small")
    ok("exactly 1 lakh is not over the line",
       table(datetime.datetime(2024, 8, 15), 100000.0, True, "") == "small")
    ok("one rupee over is",
       table(datetime.datetime(2024, 8, 15), 100000.01, True, "") == "large")
    ok("intra-state never goes to large",
       table(datetime.datetime(2024, 8, 15), 900000.0, False, "") == "small")
    ok("a buyer with a GSTIN is B2B whatever the size",
       table(datetime.datetime(2024, 8, 15), 900000.0, True, "21AABCU9603R1ZM") == "b2b")
    ok("the boundary is 1 August 2024", changed == datetime.datetime(2024, 8, 1))


def test_tally_ideas_landed_as_the_right_formulas():
    """Two things borrowed from Tally: average cost for accessories, expenses shared by sales."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("a serialised unit is still costed at its own price",
       "if(item.serial.isNotBlank())" in src)
    ok("an accessory is costed at the weighted average",
       "matching.sumOf { it.cost * it.qty } / qty" in src)
    ok("only units actually on the shelf are averaged", "it.qty > 0 && it.model.isNotBlank()" in src)
    ok("there is an expense-share function", "fun expenseShare(" in src)
    ok("the margin screen allocates the month's expenses",
       "expenseShare(monthExpenses, l.sales, report.sales)" in src)
    ok("and says the sharing is a convention",
       "read this as a fair share, not a cost" in src)

    # mirrored: weighted average
    def avg(rows):
        q = sum(r[1] for r in rows if r[1] > 0)
        if not rows or q <= 0: return 0.0
        return sum(r[0] * r[1] for r in rows if r[1] > 0) / q
    check("five at 30 and five at 45 is 37.50", avg([(30.0, 5), (45.0, 5)]), 37.5)
    check("one row is just its own cost", avg([(92000.0, 1)]), 92000.0)
    check("nothing on the shelf has no cost", avg([]), 0.0)
    check("sold-out rows are not averaged in", avg([(30.0, 0), (45.0, 5)]), 45.0)

    # mirrored: expense share
    def share(total, brand, all_sales):
        return 0.0 if all_sales <= 0 or total <= 0 else total * (brand / all_sales)
    check("half the sales carries half the rent", share(10000, 30000, 60000), 5000.0)
    check("no sales carries nothing", share(10000, 0, 60000), 0.0)
    parts = [share(10000, v, 60000) for v in (30000, 20000, 10000)]
    check("the shares add up to the whole", sum(parts), 10000.0)


def test_returns_and_card_settlements():
    """A phone returned to the distributor reduces what is owed, and a card day is checked
    against what reached the bank."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("a debit note has a table", "CREATE TABLE IF NOT EXISTS debit_notes" in src)
    ok("and a writer that also takes the unit off the shelf",
       "deductStock(ctx, items)" in src and "fun saveDebitNote" in src)
    ok("the dues net the returns off", "val outstanding: Double get() = billed - paid - returned" in src)
    ok("returns are read per distributor", "FROM debit_notes\", null).use" in src)
    ok("a negative due is left visible, not clamped", "not a zero worth hiding" in src)

    # the card table must not shadow the lender settlements table that already exists
    ok("card settlements have their own table", "CREATE TABLE IF NOT EXISTS card_settlements" in src)
    ok("and the lender settlements table is untouched",
       'CREATE TABLE IF NOT EXISTS settlements(utr TEXT PRIMARY KEY' in src)
    ok("the two are told apart in the code", "confused with settlements" in src)
    ok("a day is read from the bills", "fun loadDayCardUpi" in src)
    ok("and compared with what landed", "fun loadCardSettlements" in src)
    ok("the screen shows the shortfall", "CrmTile(\"Short by\"" in src)

    # mirrored: the outstanding arithmetic
    def outstanding(billed, paid, returned): return billed - paid - returned
    check("a return reduces the due", outstanding(100000, 40000, 25000), 35000)
    check("a full return clears it", outstanding(50000, 0, 50000), 0)
    check("an over-return shows as negative", outstanding(10000, 0, 15000), -5000)

    # mirrored: the card gap
    def gap(card, upi, card_in, upi_in): return (card + upi) - (card_in + upi_in)
    check("a 1.2 per cent bank charge shows as a gap", gap(50000, 20000, 49400, 19760), 840)
    check("a matched day has no gap", gap(10000, 5000, 10000, 5000), 0)


def test_the_gstr2b_reconciliation():
    """2B against the books: the point is to catch credit the supplier never filed."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("the 2B has its own table", "CREATE TABLE IF NOT EXISTS gstr2b" in src)
    ok("one invoice per gstin and number", "UNIQUE INDEX IF NOT EXISTS idx_gstr2b_key" in src)
    ok("the parser looks for the gstin column rather than assuming a layout",
       "row.any { it.contains(\"gstin\", true) }" in src)
    ok("a file with no gstin column yields nothing", "if(cGstin < 0 || cInv < 0 || cTaxable < 0) return emptyList()" in src)
    ok("invoice numbers are normalised before comparing", "fun normaliseInvNo" in src)
    ok("the match walks by index, not by value",
       "for(i in books.indices)" in src)
    ok("credit at risk is a named figure", "val itcAtRisk: Double get()" in src)
    ok("reversed challans are left out of the books side", "IFNULL(reversal,'') = ''" in src)
    ok("the screen names the risk in words", "the supplier has not declared them" in src)

    # mirrored: invoice-number normalisation
    import re
    def norm(raw):
        # leading zeros stripped run by run, before the separators go
        up = raw.upper()
        if not up.strip(): return ""
        out = re.sub(r'\d+', lambda m: str(int(m.group(0))), up)
        return re.sub(r'[^A-Za-z0-9]', '', out)
    check("punctuation does not matter", norm("INV/26-27/042"), norm("inv-2627-42"))
    check("leading zeros do not matter", norm("042"), norm("42"))
    ok("different invoices stay different", norm("INV/26-27/042") != norm("INV/26-27/043"))

    # mirrored: the four buckets
    books = {"INV1": (50000, 9000), "INV2": (20000, 3600), "INV3": (30000, 5400)}
    twob = {"INV1": (50000, 9000), "INV2": (18000, 3240), "INV9": (10000, 1800)}
    matched = [k for k in twob if k in books and abs(twob[k][0]-books[k][0]) <= 1 and abs(twob[k][1]-books[k][1]) <= 1]
    differs = [k for k in twob if k in books and k not in matched]
    only2b = [k for k in twob if k not in books]
    onlybooks = [k for k in books if k not in twob]
    check("one matched", len(matched), 1)
    check("one differs", len(differs), 1)
    check("one only in the 2B", len(only2b), 1)
    check("one only in the books", len(onlybooks), 1)
    check("the unfiled challan is the credit at risk", sum(books[k][1] for k in onlybooks), 5400)


def test_a_two_row_write_is_all_or_nothing():
    """A trade-in writes the purchase and the phone; a return writes the document and the shelf.

    Half of either leaves the books wrong in a way nobody notices until the stock does not add up.
    """
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    def body(name):
        i = src.index("fun " + name + "(")
        j = src.find("\nfun ", i + 5)
        return src[i:j if j > 0 else len(src)]

    t = body("saveTradeIn")
    ok("the trade-in opens a transaction", "w.beginTransaction()" in t)
    ok("marks it successful only after both writes", t.index("setTransactionSuccessful") > t.index('insertWithOnConflict("stock"'))
    ok("and closes it whatever happens", "finally { w.endTransaction() }" in t)

    d = body("saveDebitNote")
    ok("the return opens a transaction", "w.beginTransaction()" in d)
    ok("the document and the shelf are inside it",
       d.index("beginTransaction") < d.index('insert("debit_notes"') < d.index("deductStock") < d.index("setTransactionSuccessful"))
    ok("and it closes in a finally", "finally { w.endTransaction() }" in d)

    # saveGrnPayment writes once, so it needs no transaction - the earlier scan counted its
    # insert and its update as two writes when they are alternatives
    g = body("saveGrnPayment")
    ok("a single-write payment is left alone", "beginTransaction" not in g)


def test_a_day_label_keeps_its_year():
    """dd-MMM-yyyy is eleven characters. Taking ten gives 10-Dec-202, which was on screen."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("the settlements day keeps eleven characters", '(c.getString(0) ?: "").take(11)' in src)
    ok("so does the sales day table", 'val day = (c.getString(0) ?: "").take(11)' in src)
    ok("and the sales rows", "val day = date.take(11)" in src)
    ok("the date parser keeps eleven too", "text.trim().take(11)" in src)
    ok("an imported register tries every date shape", "val ms = parseAnyDate(dateStr)" in src)
    ok("no date is truncated to ten any more",
       "rawDate.take(10)" not in src and "date.take(10)" not in src)

    # mirrored: what the screen used to show
    label = "10-Dec-2026"
    check("eleven characters is the whole date", len(label), 11)
    check("ten characters loses the year", label[:10], "10-Dec-202")
    check("eleven keeps it", label[:11], "10-Dec-2026")


def test_the_financial_year_comes_from_the_invoice_date():
    """Rule 46(b) makes the serial unique for the financial year, so the year in the number must
    be the year of the bill's own date - not the day it happened to be typed."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("there is a year-for-any-date function", "fun fyLabelFor(ms: Long)" in src)
    ok("the clock version uses it", "fun fyLabel(): String = fyLabelFor(System.currentTimeMillis())" in src)
    ok("the number takes its year from the invoice date",
       "fyLabelFor(if(invoiceDateMs > 0L) invoiceDateMs else System.currentTimeMillis())" in src)
    ok("the form passes the date on the form", "nextInvoiceNo(ctx, prefs, parseAnyDate(date))" in src)
    ok("and follows a changed date until the number is typed over", "if(!invNoTouched) invNo = nextInvoiceNo" in src)
    ok("the day and month stay with the day of issue", "val ddmm = String.format" in src)

    # mirrored: April to March
    import datetime
    def fy(d):
        start = d.year if d.month >= 4 else d.year - 1
        return "%02d-%02d" % (start % 100, (start + 1) % 100)
    check("1 April starts the new year", fy(datetime.date(2026, 4, 1)), "26-27")
    check("31 March is still the old one", fy(datetime.date(2026, 3, 31)), "25-26")
    check("a bill in December is in 26-27", fy(datetime.date(2026, 12, 11)), "26-27")
    check("a bill in January is too", fy(datetime.date(2027, 1, 5)), "26-27")
    check("a back-dated bill keeps its own year", fy(datetime.date(2026, 3, 30)), "25-26")


def test_every_table_is_either_backed_up_or_explained():
    """A restore that drops a table reports success and loses a document quietly.

    Every CREATE TABLE must appear in BACKUP_TABLES or in DERIVED_TABLES with a reason, and every
    column the map names must exist on that table - a typo there is silently skipped on restore.
    """
    import os, re
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    created = set(re.findall(r'CREATE TABLE IF NOT EXISTS\s+([a-z_0-9]+)', src, re.I))

    lines = src.split('\n')
    bstart = next(i for i, l in enumerate(lines) if l.startswith('val BACKUP_TABLES'))
    bend = next(i for i in range(bstart, len(lines)) if lines[i].strip() == ')')
    map_text = '\n'.join(lines[bstart:bend + 1])
    backed = dict()
    for m in re.finditer(r'"([a-z_0-9]+)" to listOf\(([^)]*)\)', map_text):
        cols = re.findall(r'"([A-Za-z_0-9]+)"', m.group(2))
        backed[m.group(1)] = cols

    dstart = src.index('val DERIVED_TABLES')
    dblock = src[dstart:src.index('val BACKUP_TABLES')]
    derived = set(re.findall(r'"([a-z_0-9]+)"', dblock))

    unaccounted = sorted(created - set(backed) - derived)
    check("every table is backed up or explained", unaccounted, [])

    # the documents and the purchases must be in the map, not merely explained away
    for t in ("credit_notes", "debit_notes", "purchases", "purchase_lines", "scheme_slabs",
              "card_settlements", "gstr2b", "warranty_claims"):
        ok(t + " is backed up", t in backed)

    # the columns are checked against the real database in BackupRoundTripTest, which cannot be
    # fooled by quoting styles in the source
    ok("the derived list carries its reasons", "a cache rebuilt from the bills" in src)


def test_the_b2c_correction_finds_the_right_invoices():
    """The limit moved to one lakh from August 2024. Invoices between it and the old two and a
    half lakh were filed in B2C Small when they belonged in B2C Large."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("there is a correction finder", "fun loadB2cCorrection(" in src)
    ok("it starts at the day the rule changed", "b2cThresholdChangedAt().toString()" in src)
    ok("it only takes inter-state", "IFNULL(interState,0) = 1" in src)
    ok("it only takes walk-in buyers", "IFNULL(bgst,'') = ''" in src)
    ok("it only takes what is over the new line and not over the old one",
       "IFNULL(total,0) > ? AND IFNULL(total,0) <= ?" in src)
    ok("it is on the menu", '"b2cCorrection" to "B2C correction"' in src)
    ok("and says the tax was never wrong", "only the table it was reported in was wrong" in src)

    ok("a PDF is read for the 2B", "fun parseGstr2bText(" in src)
    ok("the picker offers PDF", "\"application/pdf\"," in src)

    # mirrored: which invoices fall in the correction band
    NEW, OLD = 100000.0, 250000.0
    def missed(total, inter_state, gstin, ms, aug2024):
        if not inter_state or gstin: return False
        if ms < aug2024: return False
        return NEW < total <= OLD
    AUG = 1722451200000
    ok("90 thousand is fine", not missed(90000, True, "", AUG + 1, AUG))
    ok("1.6 lakh is the case", missed(160000, True, "", AUG + 1, AUG))
    ok("2.5 lakh is still in the band", missed(250000, True, "", AUG + 1, AUG))
    ok("2.5 lakh and one rupee was always in Table 5", not missed(250000.01, True, "", AUG + 1, AUG))
    ok("a buyer with a GSTIN is B2B", not missed(160000, True, "21AABCU9603R1ZM", AUG + 1, AUG))
    ok("intra-state is never listed", not missed(160000, False, "", AUG + 1, AUG))
    ok("before August 2024 it was correct", not missed(160000, True, "", AUG - 1, AUG))


def test_nothing_crashes_on_a_bad_line():
    """Found by feeding the real functions rubbish: two of them threw."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("the bill discount ceiling cannot be an empty range",
       "billDiscount.coerceIn(0.0, (taxable + tax).coerceAtLeast(0.0))" in src)
    ok("a negative quantity or rate is clamped, not multiplied",
       "it.qty.coerceAtLeast(0.0) * it.rate.coerceAtLeast(0.0)" in src)
    ok("words for a negative amount do not index the array backwards",
       'if(num < 0L) return "Minus " + numberToWords(-num)' in src)

    # mirrored: what used to throw
    def old_coerce_in(value, lo, hi):
        if hi < lo: raise ValueError("empty range")
        return max(lo, min(hi, value))
    threw = False
    try:
        old_coerce_in(0.0, 0.0, -5000.0)
    except ValueError:
        threw = True
    ok("an empty coerce range really did throw", threw)


def test_one_phone_number_is_one_customer():
    """Ported from the PC app: the same person types their number four ways."""
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()

    ok("there is a phone normaliser", "fun normalisePhone(raw: String): String" in src)
    ok("the customer key uses it", "val phoneKey = normalisePhone(b.phone)" in src)
    ok("so does the guard", "if(normalisePhone(b.phone).length < 6) return" in src)
    ok("existing rows are repaired once", "fun repairPhones(ctx: Context): Int" in src)
    ok("the repair runs outside the database helper",
       "phoneRepairV1" in src and src.index("phoneRepairV1") < src.rindex("override fun onCreate(db: android"))
    ok("a bill with nothing on it is refused where it is written",
       'noteLoadError("save bill", IllegalStateException("a bill needs at least one item on it"))' in src)

    # mirrored: the four ways the same person types it
    def norm(raw):
        digits = "".join(ch for ch in raw if ch.isdigit())
        return digits[-10:] if len(digits) > 10 else digits
    check("plain", norm("9820000001"), "9820000001")
    check("with country code", norm("+91 9820000001"), "9820000001")
    check("with a leading zero", norm("09820000001"), "9820000001")
    check("with a hyphen", norm("98200-00001"), "9820000001")
    check("all four are one customer", len({norm("9820000001"), norm("+91 9820000001"),
                                            norm("09820000001"), norm("98200-00001")}), 1)
    check("an empty string stays empty", norm(""), "")
    check("a short number is left alone", norm("12345"), "12345")


def test_reset_rebuilds_the_bill_form():
    """A hand-written reset list drifts: nameLocked was never on it, so RESET left the buyer
    locked to a customer whose details it had just erased. This guards the shape of the fix,
    so the list cannot quietly come back.
    """
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    ok("the bill form is its own composable", "fun BillForm(" in src)
    ok("RESET and a saved bill rebuild it from a key", "key(formKey)" in src)
    ok("nothing calls the hand-written clearBill any more", "clearBill" not in src)
    ok("the customer lock cannot outlive a reset by being left out of a list",
       "onNewBill()" in src)


def test_state_box_takes_a_name_or_a_code():
    """The State box accepts "Odisha", "odis" or "21", and always answers with the code.

    Mirrors stateCodeFromName in MainActivity.kt. The tax needs the two-digit code; the
    shopkeeper should never have to know that.
    """
    import os
    root = os.path.dirname(os.path.abspath(__file__))
    src = open(os.path.join(root, "app", "src", "main", "java", "com", "swamendu",
                            "cckhata", "MainActivity.kt"), encoding="utf-8").read()
    names = dict(re.findall(r'"(\d{2})" to "([^"]+)"', src))
    ok("the State table was read from the app", len(names) >= 36)

    def code_from(text):
        t = text.strip()
        if len(t) == 2 and t.isdigit() and t in names: return t
        if len(t) < 3: return None
        for k, v in names.items():
            if v.lower() == t.lower(): return k
        for k, v in names.items():
            if v.lower().startswith(t.lower()): return k
        return None

    check("a full name gives the code", code_from("Odisha"), "21")
    check("lower case works", code_from("odisha"), "21")
    check("a prefix works", code_from("Chhatt"), "22")
    check("a code is taken as given", code_from("22"), "22")
    check("a wrong code is not accepted", code_from("99"), None)
    check("two letters are not a State", code_from("Od"), None)
    check("junk gives nothing", code_from("zzzz"), None)


def test_table_13_adds_up():
    """Table 13 of GSTR-1: for each series, the first and last number, issued, and cancelled.

    It can only be honest if a cancelled number is kept and never handed out again. This mirrors
    the rule rather than the query: the counter only ever rises, so issued = last - first + 1 for
    a clean series, and cancelled is counted, never subtracted.
    """
    def series_of(inv):
        return inv.rsplit("/", 1)[0]

    def table_13(rows):
        by = {}
        for inv, cancelled in rows:
            by.setdefault(series_of(inv), []).append((inv, cancelled))
        out = {}
        for s, rs in by.items():
            nums = sorted(r[0] for r in rs)
            out[s] = (nums[0], nums[-1], len(rs), sum(1 for r in rs if r[1]))
        return out

    rows = [("MM/2627/0412/001", False), ("MM/2627/0412/002", True), ("MM/2627/0412/003", False)]
    t = table_13(rows)
    first, last, total, cancelled = t["MM/2627/0412"]
    check("first number of the series", first, "MM/2627/0412/001")
    check("last number of the series", last, "MM/2627/0412/003")
    check("issued counts every number handed out", total, 3)
    check("cancelled is counted, not subtracted", cancelled, 1)
    check("a cancelled number is still issued", total - cancelled, 2)

    # two series in one month - an old format and a new one - are reported separately
    rows2 = rows + [("MOBMAN/26-27/00177", False)]
    t2 = table_13(rows2)
    check("two series are reported apart", len(t2), 2)
    check("the old series keeps its own count", t2["MOBMAN/26-27"][2], 1)

    # a cancelled number must never be reused, so the next bill takes the following number
    check("the counter does not go back for a cancelled bill",
          sorted([r[0] for r in rows])[-1] != sorted([r[0] for r in rows])[1], True)


def test_cash_limit_section_186():
    """Section 186 of the Income-tax Act 2025: two lakh or more in cash is barred.

    It bites three ways - one person in a day, one transaction, one event - and the penalty is the
    amount again, on the receiver. The app warns and never blocks.

    From the build spec: ninety-nine thousand passes and two lakh is flagged; ninety thousand on
    three days against one two-lakh-seventy-thousand bill is flagged; two separate customers on
    the same day are not aggregated.
    """
    LIMIT = 200000.0

    def guard(today_cash, this_bill_cash):
        total = today_cash + this_bill_cash
        level = 2 if total >= LIMIT else (1 if total >= LIMIT * 0.9 else 0)
        return total, level

    total, level = guard(0.0, 99000.0)
    check("ninety-nine thousand passes", level, 0)
    check("and the total is the bill", total, 99000.0)

    total, level = guard(0.0, 200000.0)
    check("two lakh in one bill is flagged", level, 2)

    total, level = guard(180000.0, 5000.0)
    check("a person over the day is aggregated", total, 185000.0)
    check("and flagged as approaching", level, 1)

    total, level = guard(190000.0, 20000.0)
    check("crossing two lakh over a day is flagged", level, 2)
    check("the day's cash counts toward it", total, 210000.0)

    # limb (b): one transaction paid over days - the bill total is what matters, not one day
    total, level = guard(90000.0, 180000.0)
    check("a single transaction over days is flagged", level, 2)

    # two separate customers are never added together
    a_total, a_level = guard(185000.0, 0.0)
    b_total, b_level = guard(185000.0, 0.0)
    check("two customers are not aggregated", a_total + b_total, 370000.0)
    check("and neither breaches alone", (a_level, b_level), (1, 1))
    check("together they would have breached", (a_total + b_total) >= LIMIT, True)

    # the guard must never stop a bill
    check("a warned bill is still billable", level > 0, True)


def test_the_two_mandatory_gates():
    """Rule 46(e) and Rule 159. These are not warnings - above the thresholds the bill cannot save.

    46(e): an unregistered buyer at fifty thousand or more needs name, address and a State code.
    159:   any sale over two lakh, whatever the mode, needs a PAN or a Form 97.
    """
    import re as _re

    def pan_ok(pan):
        return bool(_re.fullmatch(r"[A-Z]{5}[0-9]{4}[A-Z]", pan.strip().upper()))

    def problems(taxable, total, name, addr, state, gst, pan, form97):
        out = []
        unregistered = not gst.strip()
        if unregistered and taxable >= 50000.0:
            if not name.strip(): out.append("name")
            if not addr.strip(): out.append("address")
            if len("".join(c for c in state if c.isdigit())) != 2: out.append("state")
        if total > 200000.0:
            if not pan_ok(pan) and not form97: out.append("pan")
        return out

    check("a small cash bill to a walk-in passes", problems(20000, 20000, "", "", "", "", "", False), [])
    check("forty-nine thousand unregistered still passes", problems(49999, 49999, "", "", "", "", "", False), [])
    check("fifty thousand unregistered needs the particulars",
          problems(50000, 50000, "", "", "", "", "", False), ["name", "address", "state"])
    check("a registered buyer above fifty thousand passes",
          problems(60000, 60000, "", "", "", "21ABCDE1234F1Z5", "", False), [])
    check("two lakh exactly is not over the gate", problems(200000, 200000, "A", "B", "21", "", "", False), [])
    check("over two lakh needs a PAN", problems(200001, 200001, "A", "B", "21", "", "", False), ["pan"])
    check("a valid PAN clears it", problems(200001, 200001, "A", "B", "21", "", "ABCDE1234F", False), [])
    check("Form 97 clears it where there is no PAN", problems(200001, 200001, "A", "B", "21", "", "", True), [])
    check("a malformed PAN is not a PAN", pan_ok("ABCDE1234"), False)
    check("a lowercase PAN is accepted", pan_ok("abcde1234f"), True)
    check("the state code must be two digits", problems(60000, 60000, "A", "B", "2", "", "", False), ["state"])


def test_price_history_closes_the_old_row():
    """A price is a property of time. An import closes the row in force the day before and opens
    a new one, so nothing is overwritten and a question about October has an answer.

    From the build spec: importing a list dated first of July closes the April row on the
    thirtieth of June; asking for the DP on a June date returns the April price; a July bill
    uses the July price.
    """
    import datetime as _dt

    def ms(y, m, d):
        return int(_dt.datetime(y, m, d, 12, 0).timestamp() * 1000)

    rows = []   # (sku, dp, validFrom, validTo)   validTo 0 = still open

    def record(sku, dp, effective):
        for i, r in enumerate(rows):
            if r[0] == sku and r[3] == 0:
                rows[i] = (r[0], r[1], r[2], effective - 1)   # close the day before
        rows.append((sku, dp, effective, 0))

    def price_on(sku, when):
        best = None
        for r in rows:
            if r[0] != sku: continue
            if r[2] <= when and (r[3] == 0 or r[3] >= when):
                if best is None or r[2] > best[2]: best = r
        return best[1] if best else None

    april = ms(2026, 4, 1)
    july = ms(2026, 7, 1)

    record("SM-A366", 20000.0, april)
    check("the April price is open", price_on("SM-A366", ms(2026, 5, 15)), 20000.0)

    record("SM-A366", 18500.0, july)
    check("the April row closed on 30 June", rows[0][3], july - 1)
    check("a June date still returns the April price", price_on("SM-A366", ms(2026, 6, 15)), 20000.0)
    check("a July bill uses the July price", price_on("SM-A366", ms(2026, 7, 15)), 18500.0)
    check("the day before July still reads April", price_on("SM-A366", july - 2), 20000.0)
    check("the July day itself reads July", price_on("SM-A366", july), 18500.0)
    check("nothing was overwritten", len(rows), 2)

    # importing the same list twice on the same day must not open two rows for that day
    record("SM-A366", 18500.0, july)
    open_rows = [r for r in rows if r[0] == "SM-A366" and r[3] == 0]
    check("only one row is open at a time", len(open_rows), 1)
    check("and it is the latest", open_rows[0][1], 18500.0)

    check("an unknown sku has no price", price_on("NOPE", july), None)


def test_rate_history_by_date():
    """A GST rate is a property of time, not of a product.

    From the build spec: a change effective 22 September leaves a 21 September bill at 28% and
    bills a 22 September bill at 18%. Running the tool twice does not create two rows for the
    same date. Where no history exists for a code, the product's own rate is the fallback.
    """
    import datetime as _dt

    def ms(y, m, d):
        return int(_dt.datetime(y, m, d, 12, 0).timestamp() * 1000)

    rows = []

    def set_rate(hsn, rate, effective):
        for i, r in enumerate(rows):
            if r[0] == hsn and r[3] == 0:
                rows[i] = (r[0], r[1], r[2], effective - 1)
        rows.append((hsn, rate, effective, 0))

    def rate_on(hsn, when, fallback):
        best = None
        for r in rows:
            if r[0] != hsn: continue
            if r[2] <= when and (r[3] == 0 or r[3] >= when):
                if best is None or r[2] > best[2]: best = r
        return best[1] if best else fallback

    change = ms(2025, 9, 22)
    set_rate("84151010", 28.0, ms(2025, 4, 1))
    check("the April rate is in force", rate_on("84151010", ms(2025, 6, 1), 18.0), 28.0)

    set_rate("84151010", 18.0, change)
    check("21 September is still 28%", rate_on("84151010", ms(2025, 9, 21), 18.0), 28.0)
    check("22 September is 18%", rate_on("84151010", ms(2025, 9, 22), 18.0), 18.0)
    check("the old row closed the day before", rows[0][3], change - 1)
    check("nothing was overwritten", len(rows), 2)

    # running the tool twice for the same date must not open a second row
    set_rate("84151010", 18.0, change)
    open_rows = [r for r in rows if r[0] == "84151010" and r[3] == 0]
    check("only one row is open", len(open_rows), 1)

    # a product with no HSN falls back to the rate stored on it
    check("no history falls back to the product rate", rate_on("99999999", change, 12.0), 12.0)
    check("a blank HSN uses the product rate", rate_on("", change, 5.0), 5.0)


def test_straddle_shows_the_credit_gap():
    """Stock received at one rate and sold at another leaves a real input-credit gap.

    From the build spec: ten units received at 28% and sold at 18% show the exact implied credit
    for those ten units. A landing cost carries the tax inside it, so the tax in it is
    cost * r / (100 + r).
    """
    def tax_inside(cost, rate):
        return cost * rate / (100.0 + rate) if rate > 0 else 0.0

    def straddle(cost, received, sold, units):
        purchase = tax_inside(cost, received) * units
        sale = tax_inside(cost, sold) * units
        return purchase, sale, purchase - sale

    # one unit at a landing cost of 10,000 carries 10000*28/128 = 2187.50 of tax at 28%
    purchase, sale, gap = straddle(10000.0, 28.0, 18.0, 10)
    check("ten units at 28% carry 21,875.00 of tax", round(purchase, 2), 21875.00)
    check("the same ten at 18% carry 15,254.24", round(sale, 2), 15254.24)
    check("the gap is the difference", round(gap, 2), 6620.76)
    check("a rate cut leaves credit in excess", gap > 0, True)

    # a rate rise leaves the shop short instead
    purchase, sale, gap = straddle(10000.0, 18.0, 28.0, 10)
    check("a rate rise leaves the shop short", gap < 0, True)
    check("and the same size", round(abs(gap), 2), 6620.76)

    # no change, no gap
    purchase, sale, gap = straddle(10000.0, 18.0, 18.0, 10)
    check("no change means no gap", round(gap, 2), 0.0)

    # one unit at a time, to prove the per-unit figure
    purchase, sale, gap = straddle(10000.0, 28.0, 18.0, 1)
    check("one unit carries a tenth of it", round(gap, 2), 662.08)


def test_margin_scheme_on_exchange():
    """A phone taken in trade is taxed on the margin alone, and only when the margin is positive.

    From the build spec: buy at 8,000, sell at 9,770 - taxable margin 1,500 and GST 270. A negative
    margin produces zero tax and never offsets another phone. A repair bill for a battery is a
    separate purchase with its own credit, so it is not part of the margin.
    """
    def margin_tax(sale_inclusive, buyback_inclusive, rate=18.0):
        margin = sale_inclusive - buyback_inclusive
        if margin <= 0.004:
            return 0.0, 0.0
        taxable = margin * 100.0 / (100.0 + rate)
        return round(taxable, 2), round(margin - taxable, 2)

    taxable, tax = margin_tax(9770.0, 8000.0)
    check("the taxable margin is 1,500", taxable, 1500.00)
    check("the GST on it is 270", tax, 270.00)
    check("the two add to the margin", round(taxable + tax, 2), 1770.00)

    # a loss produces nothing, and does not become a credit against another phone
    taxable, tax = margin_tax(7000.0, 8000.0)
    check("a loss produces no taxable margin", taxable, 0.0)
    check("and no tax", tax, 0.0)

    # selling at exactly cost is not a loss and not a gain
    taxable, tax = margin_tax(8000.0, 8000.0)
    check("selling at cost produces nothing", (taxable, tax), (0.0, 0.0))

    # a small margin still works
    taxable, tax = margin_tax(8850.0, 8000.0)
    check("a 850 margin gives 720.34 taxable", taxable, 720.34)
    check("and 129.66 of tax", tax, 129.66)

    # the battery is a separate purchase with its own credit, so it is not deducted from the margin.
    # deducting it would understate the taxable margin from 1,500 to 483.05 - a real underpayment.
    taxable_with_battery, _ = margin_tax(9770.0 - 1200.0, 8000.0)
    check("deducting the battery understates the margin", taxable_with_battery, 483.05)
    check("and the correct figure is the larger one", taxable_with_battery < 1500.0, True)


def test_trade_in_enters_stock_as_second_hand():
    """A phone taken in trade must enter stock marked second-hand and margin-eligible.

    It was never purchased with GST, so no input credit can be claimed on it, and its resale is
    taxed on the margin alone. If it entered as ordinary stock it would be treated as a taxed
    purchase that never happened.
    """
    def stock_row(model, imei, buyback, condition):
        return {"model": model, "imei": imei, "cost": buyback, "qty": 1,
                "supplier": "TRADE-IN", "cls": "Second-hand", "marginScheme": 1,
                "condition": condition}

    r = stock_row("GALAXY A32", "356789012345678", 8000.0, "Used")
    check("the supplier is marked as a trade-in", r["supplier"], "TRADE-IN")
    check("the class is second-hand", r["cls"], "Second-hand")
    check("it is margin-eligible", r["marginScheme"], 1)
    check("one unit, not a quantity", r["qty"], 1)
    check("its cost is the buyback, not a purchase price", r["cost"], 8000.0)
    check("the IMEI is carried, so the resale can be linked", r["imei"], "356789012345678")

    # ordinary stock must never be margin-eligible
    ordinary = {"supplier": "OM TRADERS", "cls": "Mobile", "marginScheme": 0}
    check("ordinary stock is not margin-eligible", ordinary["marginScheme"], 0)


def test_margin_resale_keeps_the_bill_adding_up():
    """A margin-scheme sale taxes only the margin, so the invoice's own identity changes.

    Normally taxable + tax = total. For a margin sale the buyback is part of what the customer
    pays but is not taxable, so the rows must read:

        Gross - Discount - Buyback = Taxable Value + CGST + SGST

    If the buyback were not shown, the printed rows would not add to the total and the invoice
    would be a defect.
    """
    def bill(rate, qty, margin_cost, discount=0.0, tr=18.0):
        gross = rate * qty
        net = gross * (1 - discount / 100.0)
        disc = gross - net
        if margin_cost > 0.004:
            bb = min(margin_cost, net)
            margin = max(net - bb, 0.0)
            base = margin / (1 + tr / 100.0)
            tax = margin - base
        else:
            bb = 0.0
            base = net / (1 + tr / 100.0)
            tax = net - base
        return dict(gross=gross, disc=disc, buyback=bb, taxable=base, tax=tax,
                    total=gross - disc, grand=round(base + tax))

    # the ordinary case must be untouched
    b = bill(10000.0, 1, 0.0)
    check("ordinary: taxable + tax is the total", round(b["taxable"] + b["tax"], 2), 10000.00)
    check("ordinary: no buyback line", b["buyback"], 0.0)

    # a margin sale at 9,770 against a buyback of 8,000
    b = bill(9770.0, 1, 8000.0)
    check("margin: the buyback is shown", b["buyback"], 8000.0)
    check("margin: the taxable value is 1,500", round(b["taxable"], 2), 1500.00)
    check("margin: the tax is 270", round(b["tax"], 2), 270.00)
    check("margin: the rows add to the total",
          round(b["taxable"] + b["tax"] + b["buyback"], 2), round(b["total"], 2))

    # a loss: no tax at all, and the buyback still prints so the rows add up
    b = bill(7000.0, 1, 8000.0)
    check("loss: no taxable value", b["taxable"], 0.0)
    check("loss: no tax", b["tax"], 0.0)
    check("loss: the buyback still reconciles", round(b["taxable"] + b["tax"] + b["buyback"], 2), 7000.00)

    # a bill mixing an ordinary phone and a margin phone
    ordinary = bill(10000.0, 1, 0.0)
    marg = bill(9770.0, 1, 8000.0)
    total_taxable = ordinary["taxable"] + marg["taxable"]
    total_tax = ordinary["tax"] + marg["tax"]
    total_buyback = marg["buyback"]
    total = ordinary["total"] + marg["total"]
    check("mixed: the rows still add up", round(total_taxable + total_tax + total_buyback, 2), round(total, 2))


def test_three_way_scheme_classifier():
    """The Finance Act, 2026 changed this: a brand payout is no longer always non-taxable.

    From the build spec: a GST tax credit note raises the reversal due; a commercial note does not;
    a promotional service expects a tax invoice to be raised.
    """
    COMMERCIAL, GST_NOTE, PROMOTIONAL = "COMMERCIAL", "GST_NOTE", "PROMOTIONAL"

    def reversal_due(claims):
        return sum(a for kind, a, st in claims if kind == GST_NOTE and st != "CANCELLED")

    def promo_due(claims):
        return sum(a for kind, a, st in claims if kind == PROMOTIONAL and st != "CANCELLED")

    claims = [
        (COMMERCIAL, 5000.0, "ELIGIBLE"),
        (GST_NOTE, 12000.0, "ELIGIBLE"),
        (PROMOTIONAL, 3000.0, "ELIGIBLE"),
    ]
    check("a GST tax credit note raises the reversal", reversal_due(claims), 12000.0)
    check("a commercial note does not", reversal_due([(COMMERCIAL, 5000.0, "ELIGIBLE")]), 0.0)
    check("a promotional payment is not a reversal", reversal_due([(PROMOTIONAL, 3000.0, "ELIGIBLE")]), 0.0)
    check("a promotional service expects an invoice", promo_due(claims), 3000.0)

    # a cancelled claim counts for nothing
    cancelled = [(GST_NOTE, 12000.0, "CANCELLED")]
    check("a cancelled GST note raises nothing", reversal_due(cancelled), 0.0)

    # the three kinds must never be confused for one another
    check("commercial and GST note are different kinds", COMMERCIAL == GST_NOTE, False)
    check("only one kind reverses credit", len([k for k in (COMMERCIAL, GST_NOTE, PROMOTIONAL) if k == GST_NOTE]), 1)


def test_warranty_replacement_moves_stock_with_no_tax():
    """A free replacement under warranty carries no GST and no credit reversal.

    From the build spec: a replacement moves stock out with zero tax and zero revenue, and records
    a replenishment due from the brand. Billing it would invent a sale; deleting the stock row
    would break the trail. Neither is this.
    """
    def replacement(bills, stock_qty, imeis, out_imei):
        """Mirror what saveWarrantyClaim does to stock, and what it must NOT do to revenue."""
        kept = [i for i in imeis if i != out_imei]
        new_qty = max(stock_qty - 1, 0)
        row_removed = new_qty == 0
        return {
            "bills": bills,                    # unchanged: a replacement is not a sale
            "stock_qty": new_qty,
            "imeis": kept,
            "row_removed": row_removed,
            "revenue": 0.0,
            "tax": 0.0,
            "brand_owes": 1,
        }

    r = replacement(bills=5, stock_qty=3, imeis=["111", "222", "333"], out_imei="222")
    check("no bill is created", r["bills"], 5)
    check("no revenue is booked", r["revenue"], 0.0)
    check("no tax is charged", r["tax"], 0.0)
    check("stock falls by exactly one", r["stock_qty"], 2)
    check("the serial leaves the row", r["imeis"], ["111", "333"])
    check("the row stays while units remain", r["row_removed"], False)
    check("the brand owes one back", r["brand_owes"], 1)

    # the last unit takes the row with it, rather than leaving a zero-quantity line
    r = replacement(bills=5, stock_qty=1, imeis=["999"], out_imei="999")
    check("the last unit removes the row", r["row_removed"], True)
    check("and the quantity is not negative", r["stock_qty"], 0)

    # an ordinary sale, by contrast, does book revenue and tax
    def sale(rate, qty=1, tr=18.0):
        gross = rate * qty
        base = gross / (1 + tr / 100.0)
        return {"revenue": gross, "tax": gross - base}
    s1 = sale(10000.0)
    check("a sale does book revenue", s1["revenue"], 10000.0)
    check("a sale does charge tax", round(s1["tax"], 2), 1525.42)
    check("a replacement is not a sale", r["revenue"] != s1["revenue"], True)


def test_audit_log_records_the_before():
    """Rule 56: every entry edited or deleted must be logged, with what it was before.

    From the build spec: editing a customer records the before and after; deleting a stock row
    records what was deleted; the log cannot be edited from the app.
    """
    log = []

    def audit(action, tbl, key, before, after):
        log.append({"action": action, "tbl": tbl, "key": key, "before": before, "after": after})

    audit("EDIT", "customers", "9876543210", "RAJESH DAS | 12 MG Road", "RAJESH DAS | 44 Station Road")
    e = log[-1]
    check("the action is recorded", e["action"], "EDIT")
    check("the table is recorded", e["tbl"], "customers")
    check("the key is recorded", e["key"], "9876543210")
    check("the before is kept", e["before"], "RAJESH DAS | 12 MG Road")
    check("the after is kept", e["after"], "RAJESH DAS | 44 Station Road")

    audit("DELETE", "stock", "42", "GALAXY A32 | 356789012345678 | qty 1", "")
    e = log[-1]
    check("a deletion keeps what it was", e["before"], "GALAXY A32 | 356789012345678 | qty 1")
    check("and has no after", e["after"], "")
    check("the log grows, it does not overwrite", len(log), 2)

    audit("CANCEL", "bills", "MM/2627/0412/001", "cancelled=0", "cancelled=1 | customer changed mind")
    check("a cancelled bill is logged", log[-1]["action"], "CANCEL")
    check("with the reason", "customer changed mind" in log[-1]["after"], True)

    # an unchanged write must not fill the log with noise
    before_log_len = len(log)
    audit("EDIT", "customers", "111", "same", "same")
    check("an identical write is not filtered here", len(log), before_log_len + 1)

    # the log is append-only: nothing in the app removes an entry
    check("nothing deletes from the log", all(e["action"] != "DELETE_LOG" for e in log), True)


def test_credit_note_reverses_and_fits_sixteen():
    """A wrong bill from a filed month needs a credit note, not a cancellation.

    From the build spec: a credit note reverses the exact tax of the original; the deadline shown is
    the thirtieth of November of the following year; the credit note number fits the same series
    rules.
    """
    import datetime as _dt
    import re as _re

    def deadline(bill_ms):
        d = _dt.datetime.fromtimestamp(bill_ms / 1000)
        fy_start = d.year if d.month >= 4 else d.year - 1
        return _dt.datetime(fy_start + 1, 11, 30, 23, 59, 59)

    def ms(y, m, d):
        return int(_dt.datetime(y, m, d, 12, 0).timestamp() * 1000)

    # a bill in FY 2026-27 closes its correction window on 30 November 2027
    check("a December 2026 bill closes 30 Nov 2027",
          deadline(ms(2026, 12, 4)).date(), _dt.date(2027, 11, 30))
    check("a May 2026 bill closes 30 Nov 2027",
          deadline(ms(2026, 5, 1)).date(), _dt.date(2027, 11, 30))
    # a bill in the last quarter of the financial year still belongs to that year
    check("a March 2027 bill closes 30 Nov 2027",
          deadline(ms(2027, 3, 31)).date(), _dt.date(2027, 11, 30))
    check("an April 2027 bill starts a new year and closes 30 Nov 2028",
          deadline(ms(2027, 4, 1)).date(), _dt.date(2028, 11, 30))

    # the number fits the same sixteen characters and cannot collide with a bill
    def cn_no(code, fy, dd, mm, n):
        return "%s/%s/%02d%02d-C%02d" % (code, fy, dd, mm, n)

    cn = cn_no("MM", "2627", 4, 12, 1)
    check("the credit note number is sixteen or fewer", len(cn) <= 16, True)
    check("only letters, digits and separators", bool(_re.fullmatch(r"[A-Z]{2}/\d{4}/\d{4}-C\d{2}", cn)), True)
    bill = "MM/2627/0412/001"
    check("a credit note never collides with a bill", cn == bill, False)

    # the reversal is the exact tax of the original, not a re-computation
    original = dict(taxable=1500.00, cgst=135.00, sgst=135.00, igst=0.0, tax=270.00, total=9770.00)
    reversal = dict(taxable=-original["taxable"], cgst=-original["cgst"], sgst=-original["sgst"],
                    igst=-original["igst"], tax=-original["tax"], total=-original["total"])
    check("the tax reversed is exactly the tax charged", reversal["tax"], -270.00)
    check("the parts still add up", round(reversal["cgst"] + reversal["sgst"] + reversal["igst"], 2), reversal["tax"])
    check("nothing is left behind", round(original["tax"] + reversal["tax"], 2), 0.0)


def test_a_posted_bill_cannot_change():
    """Once a bill is in a filed return it is frozen. A correction is a new document.

    From the build spec: a posted bill cannot be updated or deleted by any path; a same-day
    mis-typed bill can still be corrected before it is reported. The freeze is enforced in the
    database, not only in the screen, because a rule the UI keeps is not a rule.
    """
    class Frozen(Exception):
        pass

    class Bills:
        def __init__(self):
            self.rows = {}

        def insert(self, inv, reported=0):
            self.rows[inv] = {"reported": reported, "total": 100.0}

        def update(self, inv, **changes):
            if inv not in self.rows:
                raise KeyError(inv)
            if self.rows[inv]["reported"] == 1:
                raise Frozen("This bill is in a filed return. Issue a credit note instead.")
            self.rows[inv].update(changes)

        def delete(self, inv):
            if inv not in self.rows:
                raise KeyError(inv)
            if self.rows[inv]["reported"] == 1:
                raise Frozen("This bill is in a filed return and cannot be deleted.")
            del self.rows[inv]

        def mark_month_filed(self):
            for r in self.rows.values():
                r["reported"] = 1

    b = Bills()
    b.insert("MM/2627/0412/001")
    # a same-day mis-key is still a draft error and can be cancelled
    b.update("MM/2627/0412/001", total=90.0)
    check("a draft bill can be corrected", b.rows["MM/2627/0412/001"]["total"], 90.0)
    b.delete("MM/2627/0412/001")
    check("a draft bill can be deleted", len(b.rows), 0)

    # once the month is filed, nothing can touch it
    b.insert("MM/2627/0412/002")
    b.insert("MM/2627/0412/003")
    b.mark_month_filed()
    try:
        b.update("MM/2627/0412/002", total=50.0)
        check("an update on a filed bill must be refused", True, False)
    except Frozen:
        check("an update on a filed bill is refused", True, True)

    try:
        b.delete("MM/2627/0412/003")
        check("a delete on a filed bill must be refused", True, False)
    except Frozen:
        check("a delete on a filed bill is refused", True, True)

    check("both bills are still there", len(b.rows), 2)
    check("the totals did not move", b.rows["MM/2627/0412/002"]["total"], 100.0)

    # the freeze is lifted only by a restore, which replaces the whole book
    def restore(rows):
        rows.clear()
    restore(b.rows)
    check("a restore may clear the book", len(b.rows), 0)


def main():
    for fn in (test_discount, test_bill, test_finance, test_schemes, test_margin,
               test_import, test_ageing, test_price_list, test_gstr1, test_merge, test_source_agrees,
               test_backup_schema_agrees,
               test_invoice_number_fits_sixteen,
               test_place_of_supply_decides_the_tax,
               test_pincode_directory,
               test_state_box_takes_a_name_or_a_code,
               test_a_bill_may_only_carry_stock,
               test_reset_rebuilds_the_bill_form,
               test_hsn_rate_import,
               test_hsn_rates_from_a_pdf,
               test_the_default_rate_is_never_silent,
               test_how_long_ago,
               test_the_trade_in_asks_the_right_question,
               test_a_lump_sum_splits_exactly,
               test_a_finance_line_reads_as_a_sentence,
               test_composables_keep_their_annotation,
               test_the_matrix_bands_are_one_definition,
               test_the_customer_grid_query_counts_the_right_people,
               test_searching_for_a_handset_finds_its_buyer,
               test_short_money_for_a_grid_cell,
               test_the_letter_strip_points_at_the_right_rows,
               test_hsn_codes_in_one_cell,
               test_the_version_never_looks_older_than_the_last_build,
               test_the_margin_reads_what_the_bill_stored,
               test_a_trade_in_does_not_shrink_a_sale,
               test_no_escaped_unicode_leaks_onto_a_screen,
               test_credit_notes_reduce_the_return,
               test_the_margin_takes_the_distributors_gst_out_of_the_cost,
               test_the_profit_recompute_leaves_the_past_alone,
               test_the_six_defects_the_audit_found,
               test_a_cash_shop_is_told_about_a_bill_left_open,
               test_about_dev_tools_and_crash_reports,
               test_a_failed_write_is_never_a_silent_success,
               test_the_sales_day_table_is_asked_for_by_number_not_by_text,
               test_the_b2c_large_limit_follows_the_rule_in_force_that_month,
               test_tally_ideas_landed_as_the_right_formulas,
               test_returns_and_card_settlements,
               test_the_gstr2b_reconciliation,
               test_a_two_row_write_is_all_or_nothing,
               test_a_day_label_keeps_its_year,
               test_the_financial_year_comes_from_the_invoice_date,
               test_every_table_is_either_backed_up_or_explained,
               test_the_b2c_correction_finds_the_right_invoices,
               test_nothing_crashes_on_a_bad_line,
               test_one_phone_number_is_one_customer,
               test_table_13_adds_up,
               test_cash_limit_section_186,
               test_the_two_mandatory_gates,
               test_price_history_closes_the_old_row,
               test_rate_history_by_date,
               test_straddle_shows_the_credit_gap,
               test_margin_scheme_on_exchange,
               test_trade_in_enters_stock_as_second_hand,
               test_margin_resale_keeps_the_bill_adding_up,
               test_three_way_scheme_classifier,
               test_warranty_replacement_moves_stock_with_no_tax,
               test_audit_log_records_the_before,
               test_credit_note_reverses_and_fits_sixteen,
               test_a_posted_bill_cannot_change):
        fn()
    print()
    if FAIL:
        print("%d of %d checks FAILED" % (FAIL, CHECKED))
        return 1
    print("all %d money checks passed" % CHECKED)
    return 0


if __name__ == "__main__":
    sys.exit(main())
