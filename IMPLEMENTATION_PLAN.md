# JA Agro Android — implementation plan

Status: source restoration pending; no production release approved.

## Objective
Maintain an offline-first Kotlin/Compose Android app (minSdk 31) for customizable GST tax invoices, cash memos and bills of supply. Use business identity entered locally, a reference product catalogue, manual price/HSN/tax verification and PDF preview/export. Keep source PDFs, tax identifiers and customer/business records out of this public repository.

## Execution order
1. Restore the latest authorized source archive, retaining its package name, Room schema history, Gradle wrapper and CI. Verify source history and exclude credentials, private records and real invoices.
2. Implement memo-first navigation and business-profile setup; editable customer, date, document type, product, quantity, unit, rate, discount, HSN, place of supply and payment fields. Do not create fictitious sales or stock records.
3. Separate product references from actual stock. Search and select reference names; require user-confirmed pack/unit, price and tax classification. Do not infer authorization from a catalogue or create opening stock from a template. Preserve existing inventory during upgrades.
4. Correct integer-paise discount allocation, finite monetary inputs and tax bounds. Ensure exclusive/inclusive totals, HSN aggregation and PDF agree. Explicitly handle taxable vs exempt documents and intrastate/interstate tax.
5. Resolve atomic payments, idempotency, deployed Room identity compatibility, migration validation and encrypted backups. Preserve historical invoice snapshots and avoid destructive migrations.
6. Test debug/release, unit, lint, all supported migration paths, instrumentation, device PDF/printing, duplicate submissions, offline recovery and backup/restore. Record exact commit and actual test outcomes.
7. Publish only after review, passing release gates and user approval. Do not commit personal documents or identifiers to a public remote.

## Acceptance gates
- User-selected reference products do not change stock or silently set unverified prices/taxes.
- A confirmed memo has exact line/summary totals; no rounding drift, negative amounts or duplicate submissions.
- Historical data survives schema upgrades; secure backup/restore validated on device.
- All tests are independently run or linked to matching CI evidence; blocked checks are reported, not called passes.
