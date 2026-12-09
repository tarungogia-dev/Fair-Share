# FairShare 💚

A tiny Android app for two people to keep "who pays for what" fair.

- Each **category** belongs to one of you (e.g. Dinner out = Tarun, Groceries = partner).
- If the *other* person pays for it, they tap **"I paid for …"** and log a claim.
- The owner gets it under **Needs your OK** and taps **Approve** (or Reject).
- Approved claims add up into one running balance: "X owes you ₹…".
- **Settle up**: if you owe, tap "I paid … back" and your partner confirms. If they paid you, tap "… paid me back" and it's done.
- **Private chat on every transaction**: tap any claim or settle-up to open its own message thread between the two of you ("which dinner was this?", "thanks!"). Cards show the message count and the latest message.

Both phones stay in sync through Firebase (free tier is plenty).

---

## Setup (about 15 minutes, once)

### 1. Make a free Firebase project (your Google account)

1. Go to <https://console.firebase.google.com> → **Create a project** → name it `FairShare` → you can turn Google Analytics **off** → Create.
2. Left menu: **Build → Firestore Database → Create database**. Pick a location near you (e.g. `asia-south1 (Mumbai)`), start in **production mode**.
3. Open the **Rules** tab, replace everything with the contents of [`firestore.rules`](firestore.rules) from this repo, and click **Publish**.
4. Click the ⚙️ gear (top left) → **Project settings** → under *Your apps* click the **Android** icon.
   - Android package name: **`com.sandt.fairshare`** (must be exactly this)
   - Click **Register app**, then **Download google-services.json**. Skip the remaining steps.
5. Put that `google-services.json` file into the **`app/`** folder of this project (next to `build.gradle.kts`).

### 2. Upload to GitHub (it builds the APK for you)

1. On GitHub create a **new private repository** (e.g. `fairshare`). Keep it private, because it holds your Firebase settings.
2. On the empty repo page click **uploading an existing file**, and drag in **everything inside** the project folder, including the hidden `.github` folder and `app/google-services.json`.
   - On a Mac, press `Cmd + Shift + .` in Finder to see the hidden `.github` folder.
3. Click **Commit changes**.
4. Open the **Actions** tab. The **Build APK** run takes about 5 minutes. Wait for the green tick.

### 3. Install on both phones

1. On each phone, open your repo on GitHub (signed in) → **Releases** → **FairShare (latest build)** → tap **FairShare.apk**.
2. Android will ask to allow installs from your browser. Allow it, then install.
3. **You**: open FairShare → *Start a new household* → enter both names. Go to **Settings → Share code** and send the code to your partner.
4. **Partner**: open FairShare → *Join with a code* → enter the code → tap their name.

Done. Anything logged on one phone appears on the other within a second or two.

### Updating later

Change any file on GitHub (or re-upload) and a new APK appears in the same release. Install it over the old one; your data stays, because it lives in Firebase and every build is signed with the same key (`app/fairshare.jks`).

---

## Notes and limits

- **Security**: there are no logins. A household is protected by its random 8-character code, and nobody can list households. Fine for a couple; don't post the code publicly.
- **No push notifications** yet. Pending approvals show on the Home tab with a count. (Adding notifications needs a small server-side function; possible later.)
- Amounts are in ₹. Works offline and syncs when back online.
- Code: Kotlin + Jetpack Compose, in `app/src/main/java/com/sandt/fairshare/`. You can also open the folder in Android Studio.
