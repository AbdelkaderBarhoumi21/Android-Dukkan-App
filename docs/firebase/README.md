# Firebase docs

Three folders, three jobs:

| Folder | What it is | Start with |
|---|---|---|
| [services/](services/00_README.md) | **How each Firebase product works inside**: core, Auth, Firestore, App Check / Play Integrity, FCM, Storage, Functions, Crashlytics, Analytics, Performance, Remote Config. Theory: instance, objects, methods, errors, where it fits our architecture | [services/00_README.md](services/00_README.md) |
| [auth/](auth/00_README.md) | **The auth feature of Dukkan**, from console setup to tested code: architecture, every screen flow (email, Google, Facebook), the step-by-step build guide with unit tests, rules and checklist | [auth/00_README.md](auth/00_README.md), then [auth/04_build_guide_tdd.md](auth/04_build_guide_tdd.md) to code |
| [backend/](backend/00_README.md) | **The data model and server side of the whole app**: collections (catalog, customers, orders, team), security rules, queries and indexes, Cloud Functions, push notifications, Storage, search | [backend/00_README.md](backend/00_README.md) |

**Order:** services 01–03 (theory) → auth (build sign-in) → backend + the other services docs as each shop feature arrives.

The auth docs use two parts of the backend: the `users/{uid}` schema ([backend/04](backend/04_customer_collections.md)) and the full rules file ([backend/07](backend/07_security_rules.md)).
