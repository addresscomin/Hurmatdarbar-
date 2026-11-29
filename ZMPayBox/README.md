# ZM PayBox

A merchant-focused Android payment-announcement prototype.

> **Prototype status:** This repository currently contains a demo-only Android app scaffold. It does not connect to banks, UPI apps, payment gateways, or verify real payments. Demo transactions are clearly marked as simulated.

## MVP
- Soundbox-style merchant dashboard
- Text-to-speech demo announcement
- Demo payment history (in-memory only)
- Notification-access setup shortcut (permission is optional and not used to claim payment verification)
- Explicit verified-vs-demo status labels

## Build
Open the `ZMPayBox` folder in Android Studio, use JDK 17, and let Gradle sync. Build the debug APK from **Build > Build APK(s)**.

## Roadmap
1. Android demo shell and sound test
2. Merchant onboarding and settings
3. Local history and privacy controls
4. Provider sandbox integration with signed webhook verification
5. Real payment announcements only after authorized provider confirmation
6. Reliability testing and release hardening

Never treat a screenshot or unverified notification as proof of payment.
