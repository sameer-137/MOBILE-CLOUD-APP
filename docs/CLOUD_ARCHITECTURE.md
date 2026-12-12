# PulseCloud — Mobile Cloud Architecture & Documentation

## 1. Firebase & Environment Configuration
- **Authentication**: Google Sign-In via Jetpack `CredentialManager` (`GetSignInWithGoogleOption` for interactive login, `GetGoogleIdOption` for silent startup sign-in) backed by Firebase Auth.
- **Database**: Cloud Firestore Enterprise Edition using the dedicated database ID configured in `app/src/main/res/values/firebase_applet_config.xml` (`R.string.firestore_database_id`), with offline persistence (`PersistentCacheSettings`) enabled.
- **Environment Variables**: Configured in `.env.example` / `.env` and injected into `BuildConfig` via the Secrets Gradle Plugin (`API_BASE_URL=https://jsonplaceholder.typicode.com/`).

## 2. Firestore Collection Structure

```
/users/{userId}
  └── /items/{itemId}
```

### `/users/{userId}` (`UserProfile`)
| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `userId` | `string` | Required | Immutable; must equal `request.auth.uid` |
| `displayName` | `string` | Required | 1..60 characters |
| `email` | `string` | Required | Immutable; 3..120 chars; owner-only read (PII) |
| `bio` | `string` | Optional | 0..200 characters |
| `photoUrl` | `string` | Optional | 0..500 characters |
| `savedCount` | `integer` | Optional | `>= 0` |
| `createdAt` | `timestamp` | Required | Immutable `FieldValue.serverTimestamp()` |
| `updatedAt` | `timestamp` | Required | `FieldValue.serverTimestamp()` |

### `/users/{userId}/items/{itemId}` (`SavedItem`)
| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `userId` | `string` | Required | Immutable; must equal `request.auth.uid` |
| `apiPostId` | `integer` | Required | Immutable; `>= 0` |
| `title` | `string` | Required | 1..140 characters |
| `body` | `string` | Required | 1..2000 characters |
| `authorLabel` | `string` | Required | 1..60 characters |
| `note` | `string` | Optional | 0..500 characters |
| `priority` | `string` | Required | Enum: `LOW`, `MEDIUM`, `HIGH` |
| `tags` | `list<string>` | Required | Bounded to `size() <= 5` |
| `favorite` | `boolean` | Required | Starred favorite flag |
| `createdAt` | `timestamp` | Required | Immutable `FieldValue.serverTimestamp()` |
| `updatedAt` | `timestamp` | Required | `FieldValue.serverTimestamp()` |

## 3. Indexes
- Subcollection queries at `/users/{userId}/items` currently fetch all user-owned bookmarks sorted in-memory, so **no composite indexes are required**.
- If server-side filtering + sorting is added later (e.g., `.whereEqualTo("priority", "HIGH").orderBy("updatedAt", DESCENDING)`), create a single composite index on `items` (`priority ASC, updatedAt DESC`).

## 4. Local Rules Testing (Firebase Emulator Suite)
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## 5. Suggested Future Improvements
1. **Push Notifications (FCM)**: Add `firebase-messaging` and a `POST_NOTIFICATIONS` runtime prompt to alert users when shared items or upstream feeds update.
2. **Role-Based Access Control (RBAC)**: Store trusted roles in `/admins/{uid}` and enforce `exists(/databases/$(database)/documents/admins/$(request.auth.uid))` in `firestore.rules` (never trusting client claims).
3. **Cloud Functions**: Trigger an `onDocumentWritten` function on `/users/{userId}/items/{itemId}` to maintain authoritative `savedCount` server-side and sanitize tags.
