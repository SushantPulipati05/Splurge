# Splurge

A personal budgeting app for Android: tracks spending from bank SMS, splits expenses with friends, and keeps a monthly budget. Built with Kotlin and Jetpack Compose.

## Run it

1. Open this folder in Android Studio (Ladybug or newer) and let Gradle sync.
2. Run the `app` configuration on a phone or emulator (Android 8.0+).
3. On first launch, pick **Explore with sample data** to see every screen filled in, or **Allow SMS access** to import your real bank messages from the last 90 days.

Run the SMS parser tests with `./gradlew test` (or right-click `SmsParserTest` > Run).

## What's inside

```
app/src/main/java/dev/sushnt/splurge/
  SplurgeApp.kt          App start-up and the AppContainer that builds everything
  MainActivity.kt       Edge-to-edge window, opens screens from notifications
  data/
    Entities.kt         Room tables: transactions, people, shares, settlements, budget, limits, pending SMS, learned SMS formats
    Database.kt         DAO and database
    SplurgeRepository.kt Every write the app makes (add, split, settle, budget, SMS import)
    Ledger.kt           Pure maths: balances, your share, spent this month, over-limit, history
    Money.kt            Paise <-> ₹ formatting with Indian digit grouping (₹1,86,000.00)
    Contacts.kt         Reads phone contacts for the people picker
    SampleData.kt       Demo data
  sms/
    SmsParser.kt        Reads Indian bank and UPI SMS; learns new formats from reviewed messages
    SmsAndroid.kt       Inbox import, live SMS receiver, notifications
  ui/
    AppNav.kt           Routes and screen transitions
    components/         Animated building blocks: press-scale, counting amounts, sliding segmented control, switch, tick, chips, sheets
    screens/            Overview, IOUs, Transactions, transaction detail, person ledger, add/split expense, people picker,
                        who paid, settle up, remind, split saved, budget, edit transaction, review SMS, onboarding
```

## How the money works

- Money is stored as whole paise in a `Long`, never `Float` or `Double`.
- A transaction with no rows in `shares` is not split. A split has one row per person, including you (`personId = null`).
- Balances are never stored. They are calculated from shares and settlements every time, so they can't drift.
- Equal splits hand leftover paise to friends first, so the shares always add up exactly.

## Animations

- Every button and row shrinks slightly on press and springs back, with a light haptic tick.
- Amounts count up when a screen opens and tick to new values when they change.
- The floating tab bar, segmented controls and switches slide with springs.
- Lists fade and slide in, staggered, and animate when items are added, removed or filtered.
- Screens slide in from the right; forms slide up from the bottom like iOS modals.
- Saving a split draws a tick; tapping a disabled Save button shakes it.

## Things to know

- **SMS on the Play Store:** Google only allows `READ_SMS` for apps that qualify for its SMS permission policy. Installing the app yourself from Android Studio works without that review.
- **Frosted tab bar:** the tab bar is a solid translucent pill. For a true blur of the content behind it, add the Haze library and wrap the tab bar with it.
- **New bank formats:** when a message lands in "Review message", fixing it once teaches the app that bank's format. Add real examples to `SmsParserTest` as you find them.
- **Font:** Geist and Geist Mono (SIL Open Font License, see `GEIST_FONT_LICENSE.txt`) are bundled in `res/font`.

## Sign-in (Firebase)

Accounts use Firebase Authentication: Google, email and password, and phone numbers by SMS code.
Only who you are (name, email, phone) goes to Firebase. Transactions, friends and budgets stay on the phone.

- `app/google-services.json` comes from the Firebase console (project settings, Android app `dev.sushnt.splurge`).
- Add both the SHA-1 and SHA-256 of your signing key in Firebase, or Google and phone sign-in fail.
- Real SMS codes need billing (Blaze plan) on the Firebase project. Without it, use test numbers
  from Authentication > Sign-in method > Phone > Phone numbers for testing.
- The round "G" on the Google button is a placeholder. Swap in the official logo from Google's
  sign-in branding guidelines before publishing.
