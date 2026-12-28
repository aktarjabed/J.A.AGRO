# Recovery status — 30 November 2026

**NOT MERGE READY / NO-GO.** This branch contains isolated core code and tests, not the restored Android project. Direct archive-to-Git transfer was blocked by DNS resolution of github.com. The Android build was blocked before Gradle initialization by services.gradle.org DNS failure. The separate recovered source candidate has local integration patches; these are not in this branch. No private business PDFs, real GSTIN, customer records, catalogues or screenshots were committed by this remediation.

## Update — 28 December 2026
- Domain core expanded with typed document policy, GSTIN format/checksum validation, integer-paise GST line/invoice calculations (exclusive and inclusive, intra-state and inter-state), HSN summary aggregation, explicit composition-dealer handling, deprecation of the legacy Double/String document-policy overload, BigDecimal price input for discount allocation, GST compensation cess support, invoice round-off handling, and InvoiceCalculator domain facade.
- Standalone recovery core verification and 33 JUnit tests passed locally on Kotlin 2.4.0/JVM. Android build source is still not imported; the Android source gate remains intentionally expected to fail.

## Evidence
- Standalone Kotlin recovery core script: exit 0; 10,000 randomized discount cases, rounding regression, nine document-policy checks.
- Recovered source domain script: exit 0; 10,000 discount cases, 2,000 inclusive GST cases, document policy, tax split, reference search and checksum checks.
- Android compilation, unit suite, lint, migration and instrumentation tests: NOT RUN. APK: NOT BUILT.
- The CI source-presence gate is intentionally expected to fail until the complete source is imported. A core-only green check is not Android release evidence.

## Required before review or merge
1. Import reviewed source including wrapper, manifest, Room schemas, resources and tests; compare files and reconcile both standalone implementations.
2. Validate the local invoice document policy, stock archival, multi-invoice payment transaction, PDF pagination, stale payment QR removal and migration/CI test gates on Android.
3. Resolve Room v20 identity compatibility, immutable HSN/UQC, persistent payment idempotency, customer identity model, non-cash accounting adjustments, batch expiry and complete PDF layout. Preserve data and verify backup/restore.
4. Run full debug/release builds, test suites, lint, device migrations, instrumentation and PDF checks, and establish release signing.
