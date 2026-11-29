# ZM PayBox

**ZM PayBox is a one-time-sale shopkeeper product**, not a subscription service. The platform owner issues one account per shopkeeper; public self-registration is disabled. Each account owns one independent shop profile and sees only its own shop data. There are no plans, monthly fees, renewals or recurring billing.

## Shopkeeper app
- Supabase email/password sign-in only; public self-registration is disabled.
- Admin-only account issuance through the `platform-accounts` Edge Function.
- Temporary password is generated once and must be changed on first login.
- Shopkeeper can request a secure email password reset.
- One independent merchant profile per registered shopkeeper account.
- Shop verification submission and status tracking.
- Per-shop payment-provider connection request (Razorpay, Cashfree, PhonePe, Paytm).
- Merchant profile editing and UPI QR generation.
- Shop-scoped verified transaction history and soundbox preferences.
- No simulated payment records and no client-side ability to mark a payment verified.

## Platform admin
Admin console: [admin/index.html](admin/index.html)

The console is intended for authorised platform administrators. It provides:
- Pending shop verification queue with approve / reject / request-more-info actions.
- Provider connection request queue. The console cannot mark a provider connected; only a verified provider onboarding callback/backend process may do that.
- Create shopkeeper accounts and issue a one-time temporary password.
- Suspend/reactivate shopkeeper accounts without deleting their shop data.
- Admin access is protected by Supabase RLS and the `platform_admins` table.

### Bootstrap the first platform admin
1. Have the eligible adult business owner create and verify their own admin login account.
2. In Supabase SQL Editor, run the following after replacing the email with that account's email:

```sql
insert into public.platform_admins(user_id)
select id from auth.users where lower(email) = lower('ADMIN_EMAIL_HERE')
on conflict (user_id) do nothing;
```

Do not grant admin access to shopkeeper accounts. In Supabase Authentication settings, disable public user sign-ups; admin-created users are still provisioned through the server-side function. Turn on leaked-password protection as well. Never put a service-role key in the admin HTML or Android app.

## Supabase
Project ref: `mijtttzxhguxyjaulekd` (Mumbai region).

Core tables: `merchants`, `merchant_members`, `soundbox_devices`, `payment_transactions`, `soundbox_preferences`.

Platform tables: `platform_admins`, `platform_issued_accounts`, `merchant_verification_requests`, `merchant_provider_connections`. The legacy `merchant_subscriptions` table is unused; no subscription or billing feature is enabled.

RLS isolates each shopkeeper's records. Shop owners cannot self-approve verification or change admin-controlled account status. Payment transaction writes remain reserved for trusted server-side provider integration.

### Account provisioning function
The `platform-accounts` Edge Function is deployed (version 3). The `platform_issued_accounts` table records issued IDs and account status with admin-only RLS. It validates the signed-in platform admin against `platform_admins` before creating a shopkeeper Auth user. It uses the server-side `SUPABASE_SERVICE_ROLE_KEY`; this key must never be placed in the app or admin page. The function returns the temporary password once and marks the user for mandatory first-login password change.

## Payment-provider connection
The app currently records a shopkeeper's request to connect a provider. It does **not** collect API secrets or mark a provider connected. A production integration must use an authorised provider's supported merchant onboarding / connected-account flow, or another approved provider model, and store credentials only in a secure server-side secret store.

Provider account approval and contracts must be completed by an eligible adult business owner. A merchant's static UPI QR only starts a payment flow; it does not prove money arrived. Never trust screenshots, SMS, or another UPI app's notification as payment confirmation.

Only a provider-verified final payment event may be written to `payment_transactions` or trigger a soundbox announcement. Verify webhook signatures, merchant mapping, amount, currency, final status and idempotency on the server. Payer name/VPA may not be supplied by the provider.

## Build
Open the `ZMPayBox` folder in Android Studio with JDK 17, or use the GitHub Actions workflow at `.github/workflows/zmpaybox-android.yml`. The debug APK is for testing, not a production release.

## Remaining production work
- Provider-specific OAuth/connected-merchant onboarding and server-side credential vault.
- Signed webhook verification and sandbox/live payment tests.
- Firebase Cloud Messaging project/configuration and secure background delivery.
- Admin production hosting, immutable admin audit log, business document upload to a private bucket (only if needed), and release QA.
- End-to-end verification with an eligible adult-owned merchant/provider account.

Do not describe ZM PayBox as a live payment soundbox until provider verification and device delivery have passed end-to-end tests.
