# Deterministic Local Redaction

On the `redact_then_cloud` route, each client replaces supported sensitive entities with placeholders using deterministic local matching before requesting cloud inference. The client restores placeholders that appear in the reply. Matching is limited to the supported forms below.

## Placeholder Format

Placeholders use uppercase category names with 1-based sequential indices per category:

| Category | Placeholder | Examples |
| --- | --- | --- |
| Email address | `[EMAIL_1]` | `maya.chen@example.com` |
| Numeric access code | `[CODE_1]` | `garage code is 4821`, `door code: 0421`, `PIN 5728` (the number is replaced) |
| Phone number | `[PHONE_1]` | `(415) 555-0199`, `415-555-0199`, `+1 415 555 0199` |
| Street address | `[ADDRESS_1]` | `742 Evergreen Terrace`, `1205 Oak Ave` |
| Money amount | `[MONEY_1]` | `$1,250.00`, `$45`, `USD 300` |
| Health term | `[HEALTH_1]` | `asthma`, `albuterol`, `insulin`, `amoxicillin`, `ADHD`, `peanut allergy` |
| Person name | `[PERSON_1]` | `Dr. Sarah Lin`, `Maya Chen`, `Liam` (after cue words like `Dr.`, `Mrs.`, `Mr.`, `Ms.`, `for`, `with`, `from`, `call`, `email`, or full `First Last` pairs) |

## Deterministic Matching Rules

1. **Order of passes (longest / most structured first)** to avoid partial overlap:
   1. `EMAIL`: `\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b`
   2. `CODE` replaces a 3–12 digit value following a garage, garage door, door, alarm, gate, access, or PIN code label. The matcher is case-insensitive and also accepts the label `PIN`. The same matcher marks the prompt sensitive even if the on-device classifier misses the code. Standalone repeats of a recognized code use the same placeholder.
   3. `PHONE`: `(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b`
   4. `ADDRESS`: `\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b`
   5. `MONEY`: `(?:(?:\$|USD\s*)\d{1,3}(?:,\d{3})*(?:\.\d{2})?|\b\d{1,3}(?:,\d{3})*(?:\.\d{2})?\s*(?:dollars|USD)\b)`
   6. `HEALTH`: case-insensitive word-boundary match against a built-in household health lexicon (conditions, allergies, common prescriptions, medical visits):
      - Conditions/allergies: `asthma`, `diabetes`, `adhd`, `eczema`, `migraine`, `anxiety`, `depression`, `peanut allergy`, `shellfish allergy`, `gluten intolerance`, `lactose intolerance`, `high blood pressure`, `hypertension`
      - Medications/treatments: `albuterol`, `insulin`, `amoxicillin`, `ibuprofen`, `epipen`, `inhaler`, `zoloft`, `adderall`, `ritalin`, `metformin`, `lisinopril`, `prescription`, `biopsy`, `mri`, `therapy`
   7. `PERSON`:
      - Title + Name: `\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+(?:\s+[A-Z][a-z]+)?\b`
      - Capitalized `First Last` pairs not starting a sentence with a stopword (`Monday`, `Tuesday`, ..., `January`, ..., `Please`, `Remind`, `Plan`, `Create`, `Schedule`, `Check`, `Draft`, `Help`, `The`, `This`, `That`, `Our`, `My`).
      - Already-replaced `[CATEGORY_N]` tokens are never matched again.

2. **Stable deduplication**:
   - Within a single message, identical matched strings (case-sensitive for names/emails/addresses/money/phones, case-insensitive for health terms) map to the **same** placeholder (e.g., a second mention of `Maya Chen` also becomes `[PERSON_1]`).
   - Indices increment independently per category starting at `1`.

3. **Restoration (re-insertion)**:
   - Keep a local map `{ placeholder -> original_value }` in memory only (never sent to the Sprite or cloud).
   - After receiving the cloud response, replace every placeholder key with its original value.
   - Unknown placeholders are left untouched.

## Test Vectors

See `shared/redaction-test-vectors.json` for canonical input/output/mapping cases that all three clients should pass.
