# Provider webhook contract (implementation gate)

The Android client must never be trusted to create a successful payment record.

A production provider adapter must run on a trusted server (for example a Supabase Edge Function) and:
1. Accept only provider-signed webhook requests and verify the signature against a server-side secret.
2. Resolve the provider account/order to exactly one merchant in ZM PayBox.
3. Verify final settled/captured status, amount in paise, INR currency, and provider payment identifier.
4. Enforce idempotency using the provider event/payment ID; repeated webhook deliveries must not duplicate announcements.
5. Store only provider-supplied payer fields, masked where appropriate; payer name/VPA may be absent.
6. Insert/update `payment_transactions` using server-side credentials only.
7. Trigger a push event to the merchant's registered device only after the transaction is verified.
8. Record rejected/duplicate events for audit without exposing secrets to the Android app.

Suggested normalized event fields:
- `provider`, `provider_payment_id`, `merchant_reference`
- `amount_paise`, `currency`, `status`
- `payer_name` (nullable), `payer_vpa_masked` (nullable), `upi_reference` (nullable)
- `verified_at`, `provider_payload` (sanitized)

Do not enable live announcement until a real provider account, sandbox tests, signature verification, idempotency tests, and production credentials are complete. Never treat UPI QR scans, screenshots, SMS, or third-party notification text as settlement proof.
