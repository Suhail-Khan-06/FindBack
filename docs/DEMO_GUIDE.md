# Demo guide

FindBack ships a **deterministic, fictional** demo data set. Every person, item and conversation in it is
invented. It is created through the real services (the same code paths as the UI), so the matches, claims,
notifications and statistics you see are computed, not hand-inserted.

## Starting the demo

```bash
docker compose up --build          # http://localhost:8088, demo data included
```

The seeder runs only when `FINDBACK_DEMO_SEED=true` and the database has no users, so restarting never duplicates
it. To start over, run `docker compose down -v` (or `scripts/local-postgres.ps1 reset` without Docker).

**Public, shared demo:** set `FINDBACK_DEMO_READ_ONLY=true`. Visitors can sign in with the demo accounts and
explore every page, but every write is refused with a friendly message (`DEMO_READ_ONLY`). A banner explains
this, and nobody can deface the demo or post real personal data. Run it locally to try the full workflow.

## Accounts

All passwords: `findback-demo`. The login page has one-click buttons for the main accounts.

| Account | Role in the story |
|---|---|
| `asha@findback.demo` | Lost a black wallet at the library; found a student ID card |
| `ravi@findback.demo` | Found the wallet; lost his ID card (handover half-confirmed) |
| `meera@findback.demo` | Lost a blue Wildcraft backpack; returned Fatima's keys |
| `karthik@findback.demo` | Lost AirPods Pro; has a pending claim on an earbuds case |
| `neha@findback.demo` | Found the earbuds case; declined a wrong claim |
| `vikram@findback.demo` | Made the wrong earbuds claim; posted a flagged "selling phones" listing |
| `fatima@findback.demo` | Got her hostel keys back (completed recovery) |
| `arjun@findback.demo` | Found a backpack and earbuds |
| `admin@findback.demo` | Campus moderator |

## Scenarios in the data

| # | Scenario | What it demonstrates |
|---|---|---|
| 1 | **Lost wallet ↔ found wallet.** Asha's lost "Black leather wallet" (Woodland, library) and Ravi's found black wallet on a library reading table. | A strong match with reasons (same category, same location, found within hours, shared words). The finder left the brand empty, which counts as *unknown*, not *different*. |
| 2 | **Two similar backpacks.** Meera lost a blue Wildcraft backpack in the canteen. Arjun found a blue Wildcraft one in the canteen; Fatima found a navy Skybags one near the library. | Ranking between near-duplicates: the correct bag ranks first. The decoy is shown lower, with "Different brand" and the distance listed as conflicts. |
| 3 | **Earbuds with several candidates.** Karthik lost white AirPods Pro in the lab complex. Found: a white earbuds case in the lab (Neha), Realme earbuds in the auditorium (Arjun), an AirPods case in the canteen (Ravi). | Multiple plausible suggestions with different evidence. Synonyms ("earbuds" ≈ "AirPods") at work. |
| 4 | **An incorrect claim.** Vikram claimed Neha's earbuds case with a vague answer; Neha declined with a reason. Karthik's correct, detailed claim is pending. | Verification by a private question; decline notes; competing claims; nothing is auto-approved. |
| 5 | **Returned keys.** Fatima's lost hostel keys were found by Meera at the football ground. Claim approved, a short chat, both confirmed: RETURNED about 26 hours after the find was reported. | The full workflow end to end, the recovery history, and the "average time to return" statistic. |
| 6 | **Handover in progress.** Asha found Ravi's ID card and approved his claim. She confirmed the handover; Ravi has not yet. | Two-sided confirmation: the item shows "Handover pending" and is not RETURNED until both sides confirm. |
| 7 | **A flagged listing.** Vikram's "Phones available cheap" post, flagged by two users. | The moderation queue, removing a listing, the audit trail. |
| – | Background items (textbook, charger, hoodie, calculator, watch, umbrella, spectacles, water bottle) | Realistic browse and search results. |

## Guided walkthrough (about 5 minutes)

**In the app:** open **`/demo`** (linked from the demo banner and the login page). Each of its six stops signs you in
as the right fictional person and opens the right page. It works in read-only mode too, since sign-in is
allowed there. The steps below are the same tour, done by hand.


1. **Landing → Browse** (signed out). Search "wildcraft", filter to *Found*, open an item. Private details (the
   verification question, contacts) are not shown publicly.
2. **Sign in as Asha** → *Dashboard*. Her active reports show match counts. Open **Black leather wallet → See
   suggested matches**. Ravi's found wallet is a *Strong match*. Read the reasons, the conflicts and the
   "unknown" list. The score is labelled as a ranking signal, not a probability.
3. Click **This is mine**. The claim page shows Ravi's private question; answer it. (In read-only mode the
   submit is refused; locally it goes through.)
4. **Sign in as Neha** → *Notifications* → open the earbuds case. Compare Vikram's declined answer with
   Karthik's pending one. Approving requires an explicit confirmation step.
5. **Sign in as Fatima** → *History*: the returned keys with the timeline and time to recovery. Open the claim
   to see the conversation and both confirmations.
6. **Sign in as Ravi** → *Claims* → the ID card claim: "Waiting for you to confirm the handover".
7. **Sign in as admin** → *Moderation*: weekly reports vs recoveries chart, the flag queue (remove the
   "Phones" listing), users (suspend or reinstate), claims, and the audit log.
8. Resize the browser to phone width: bottom navigation and compact cards.

## Recording a demo

`frontend/scripts/screenshots.mjs` signs in as the demo users and captures every main page at desktop
(1440×900) and mobile (390×844) sizes:

```bash
cd frontend && node scripts/screenshots.mjs ../docs/screenshots http://localhost:8088
```
