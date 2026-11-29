# ZM PayBox implementation status

Last updated: 2026-11-29

## Implemented in the app
- Email/password registration and sign-in through Supabase Auth.
- Refresh-token renewal for existing authenticated sessions.
- Merchant onboarding and owner-scoped profile retrieval.
- Merchant profile editing (business name/type, phone, address, city, state, PIN and UPI ID).
- QR generation from the merchant's saved UPI ID.
- Verified-payment history reads from the protected database table.
- Persisted soundbox preferences: enabled, voice language, amount announcement, payer announcement and repeat preference.
- Explicit speaker test message that cannot be confused with a payment receipt.
- No client-side transaction creation or fake payment rows.

## Database and security
- RLS is enabled on all merchant and payment tables.
- Payment transaction writes are reserved for trusted server-side processing.
- Merchant creation RPC is executable by authenticated users only and now runs as SECURITY INVOKER.
- Trigger function has a fixed search_path.
- Security advisor audit returned no security lints after the hardening migration.

## Not yet live / requires adult business owner and provider onboarding
- Payment-provider account approval and merchant credentials.
- Provider-specific signed webhook verification and sandbox/live settlement tests.
- Server-side event dispatch to registered devices.
- Firebase Cloud Messaging project/configuration and Android background delivery.
- End-to-end test using a real provider test transaction, then production approval.

## Important safety and correctness rules
- A static UPI QR only starts a payment flow; it does not prove that money arrived.
- Never trust screenshots, SMS, or another UPI app's notification as payment confirmation.
- Only a provider-verified, final settled/captured event can create a verified transaction or trigger a payment announcement.
- Never put a provider secret or Supabase service-role key in the Android app or a public repository.
- The merchant account and payment-provider contract must be owned and completed by an eligible adult business owner/guardian.

## Current build
GitHub Actions builds a debug APK on pushes to main. A successful compile must be confirmed for each new commit before distributing the artifact. Debug APKs are for testing, not a production release.
