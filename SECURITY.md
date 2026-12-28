# Security

HilariOS has access to notifications, contacts and protected settings. A fault that lets another app or a person use that access matters.

Please do not open a public issue for it. Use "Report a vulnerability" on the Security page of this repository. Say which phone, which version of Android and of HilariOS, and how it can be seen. You get an answer as soon as somebody has looked at it; this is a hobby project, so that can take some days.

Only the newest version gets fixes.

What is already guarded, and must stay so:

- No internet permission in either app.
- The helper (`radio/`) answers only an app with the same signature, and `adb`.
- Services that Android has to reach are protected by permissions only Android has.
- The accessibility service cannot read the screen.
- Message texts, search words and names are never written down, neither to files nor to the log.
