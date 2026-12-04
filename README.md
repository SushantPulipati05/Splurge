# Splurge

**Spend freely. Know exactly where it went.**

Splurge is a money app for Android that keeps track of your spending for you. It reads the payment messages your bank and UPI apps already send, splits bills with friends, and tells you how much of your monthly budget is left. No typing in every chai and auto ride.

---

## What it does

**Tracks your spending on its own**
Every time you pay, your bank sends an SMS and your UPI app shows a notification. Splurge reads them and adds the payment to your list, with the amount, who you paid and a category like Food or Transport. If the same payment shows up in both places, it's only counted once.

**Splits bills with friends**
Had dinner with three friends? Add the bill, pick who was there, and split it equally, by exact amounts or by percentage. A friend paid instead of you? Just pick them under "Who paid?" and Splurge works out who owes who.

**Keeps track of who owes you**
The IOUs tab shows what each friend owes you and what you owe them. When someone pays you back, tap "Settle up". If they forget, send a friendly reminder. If you've added your UPI ID, the reminder includes a link they can tap to pay you straight away.

**Helps you stick to a budget**
Set a monthly budget, and limits for things like eating out if you want. The Home screen shows what you've spent and what's left. Splurge warns you when you reach 80%, and the Home screen turns coral if you go over.

---

## Getting started

1. **Create your account.** Sign up with Google, or with your email and phone number. You'll get a code by SMS to confirm your number.
2. **Let Splurge read your bank SMS.** It looks back over the last 90 days, so your history fills in straight away.
3. **Turn on UPI notifications.** On the Home screen, tap **Allow** on "Catch payments that get no SMS", then switch Splurge on. Some banks don't send an SMS for small UPI payments, so this makes sure those get counted too.
4. **Take the tour.** A quick 30-second walkthrough shows you around. You can watch it again any time from **Profile › Replay app tour**.

Just want to look around first? Pick **Explore with sample data** during setup to see the app filled with example friends and expenses.

---

## Everyday use

| You want to… | Do this |
|---|---|
| Add cash or something Splurge missed | Tap **+** on the Home screen |
| Split a payment Splurge already added | Open the payment and split it from there |
| See who owes you | Open the **IOUs** tab |
| Mark a friend as paid back | Tap their name, then **Settle up** |
| Remind a friend | Tap their name, then **Remind** |
| Change your budget | Tap the budget bar on Home |
| Check a payment Splurge wasn't sure about | Tap the "New payment" banner on Home |

---

## Your Profile tab

Everything you can change lives here:

- **Tracking:** turn bank SMS reading on or off, and check UPI notifications are on.
- **Accounts and payment sources:** see the bank accounts Splurge found. Switch one off to keep its spending out of your budget, for example a savings account.
- **Budget:** monthly budget, category limits, which day your month starts, and the 80% warning.
- **Friends and splitting:** add your UPI ID for one-tap payment links, and choose how new splits start.
- **Notifications:** choose which alerts you get.
- **Privacy:** hide the amount on your Home screen until you tap it.
- **Your data:** export all your transactions as a spreadsheet file.

---

## Your privacy

- **Your money stays on your phone.** Transactions, friends, splits and budgets are stored only on your device. They aren't uploaded anywhere.
- **Your account is the only thing online.** Your name, email and phone number are used to sign you in, and nothing else.
- **Splurge only reads payment messages.** It looks for messages from banks and the UPI apps it supports. It ignores everything else, including OTPs.
- **Signing out doesn't delete anything.** Your data is still there when you sign back in.

---

## Questions

**A payment didn't show up. Why?**
Your bank may not have sent an SMS, which some banks skip for small UPI payments. Make sure UPI notifications are turned on in **Profile › Tracking**. For anything that still slips through, tap **+** to add it.

**Which UPI apps does it work with?**
Google Pay, PhonePe, Paytm, BHIM, CRED, MobiKwik and Navi. You can see when each was last used in **Profile › Accounts and payment sources**.

**Splurge got a category wrong.**
Open the payment and change it.

**I can't switch on notification access.**
On newer Android phones, open Splurge's **App info**, tap **⋮** (top right) and choose **Allow restricted settings**. Then try again.

**Can I get my data out?**
Yes. Go to **Profile › Export transactions** to get a spreadsheet file you can open in Excel or Google Sheets.

**Is it on the Play Store?**
Not yet. For now it's installed directly from Android Studio onto your phone.

---

## For developers

Splurge is built with Kotlin and Jetpack Compose. Open this folder in Android Studio and run the `app` configuration on a phone running Android 8.0 or later. Sign-in uses Firebase, so you'll need your own `app/google-services.json` from the Firebase console. The fonts are Geist and Geist Mono, under the SIL Open Font License (see `GEIST_FONT_LICENSE.txt`).
