# Product scope — ZM PayBox

## Goal
Build a merchant-friendly payment announcement app with a dedicated soundbox mode and transaction history. The prototype is demo-only.

## User journey
1. Merchant opens the app and tests the announcement voice.
2. Merchant selects language and sound preferences.
3. Provider integration will later connect an authorized merchant payment account.
4. A server verifies provider event signatures and transaction status.
5. Only verified events trigger a "payment received" announcement.
6. Transaction history stores only fields returned by the provider and needed by the merchant.

## MVP safety & privacy
- No collecting OTPs, PINs, passwords, or personal bank credentials.
- No scraping other apps' screens or claiming notification text proves a transaction.
- Demo payments are visibly marked as simulated.
- Sender identity is optional and shown only when the authorized provider supplies it.
- Backend integration must use provider sandbox first, with signed webhook verification, idempotency, merchant separation, and secrets stored server-side.

## Not in this prototype
Real UPI payment verification, live bank connection, QR provisioning, cloud dashboard, merchant signup, refunds, payouts, or financial advice.
