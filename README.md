# Vee Intelligence preview

Native Android assistant with an animated Canvas orb, a full-screen chat view, power-button overlay and standard Gemma 3 1B INT4 on-device inference.

Open Vee and choose Install AI, review the terms and approve the ~555 MB download. No API key, subscription, manual model file import or computer needed. The download is from a public redistribution repository (MiCkSoftware/Gemma3-1B-IT-LiteRT); Vee pins its published SHA-256 and checks the file before loading. Model weights are not committed or bundled in the APK. If a download fails, reopen Vee to retry after consent. Keep Vee open while downloading. Terms: https://ai.google.dev/gemma/terms and https://ai.google.dev/gemma/prohibited_use_policy. Model notice included in assets.

Select Vee as the digital assistant through Android settings. Power button invocation depends on your ROM. The assistant role does not grant unrestricted control of apps. Model actions are allowlisted and confirmed. General answers are generated offline, without live research. Voice recognition depends on your Android recognition service, and existing neural speech is retained. Chat context is temporary and session-local.

## Validation checklist
Build CI preview artifact, verify installed-ROM signing compatibility and physical arm64 device performance, test model loading, typed and voice requests, follow-ups, model action confirmation, overlay dismissal, microphone permission, and lockscreen restrictions. Test TTS and model inference together for JNI conflicts. This branch is not a published release.
