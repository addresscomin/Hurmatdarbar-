# ZM PayBox

Android merchant app foundation for a UPI payment soundbox workflow.

## Current implementation (v0.2.0)
- Supabase email/password sign-up and sign-in.
- Merchant onboarding saved to the dedicated ZM PayBox Supabase project.
- Merchant dashboard and server-backed recent verified-transaction list.
- Speaker test using Android TextToSpeech (explicitly labelled as a test, never as a payment).
- No simulated payment records and no client-side ability to mark a payment verified.
- Publishable Supabase key only; no service-role key or payment-provider secret is embedded in the APK.

## Supabase
Project ref: `mijtttzxhguxyjaulekd` (Mumbai region).

Tables: `merchants`, `merchant_members`, `soundbox_devices`, `payment_transactions`, `soundbox_preferences`.
All application tables have RLS enabled. Merchant creation is performed through the authenticated `create_merchant_account` RPC. Payment transaction writes are intentionally reserved for trusted server-side provider integration.

If email confirmation is enabled, users must verify their email and then sign in before completing merchant onboarding. Configure a production SMTP provider in Supabase Auth before public launch.

## Build
Open the `ZMPayBox` folder in Android Studio with JDK 17, or run `gradle assembleDebug` using Gradle 8.9. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Important production blocker: payment provider
**Live UPI payment verification is not connected yet.** A QR code or a customer's payment screenshot/notification is not proof of settlement. Before live announcements, onboard an authorised payment gateway/acquirer and implement its signed webhook or trusted transaction API on a server. Verify signatures, merchant mapping, amount, currency, event idempotency and final payment status server-side. Only that trusted backend may insert/update `payment_transactions` as verified.

Payer name/VPA may not be supplied by the provider; show only fields legitimately returned by the provider. Do not scrape other UPI apps, read SMS as proof, or announce unverified payments.

## Roadmap
1. Merchant authentication, onboarding and dashboard (implemented foundation).
2. Background foreground-service announcements for backend-verified events.
3. Provider sandbox integration and signed webhook verification.
4. End-to-end testing, device reliability, security review and release build.
