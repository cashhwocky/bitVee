# Vee — local AI preview

Vee retains the Android assistant role and neural voice, with a local Gemma language model via MediaPipe Tasks GenAI 0.10.27. The model is not bundled, so the ROM and APK stay smaller. No paid inference endpoint or API key is used.

## Set up
1. Open Vee. Choose Get Gemma model and accept the official Gemma license on Hugging Face if required. Download the compatible Gemma 3 1B INT4 **.task** model, not GGUF or .litertlm.
2. Choose Import local model. Vee copies the selected file to private app storage and attempts to initialize it. Keep sufficient free storage for both the download and the imported copy.
3. Choose Set Vee as my assistant and select it in Android. Power-button gestures depend on device/ROM settings.
4. Try a general question, a follow-up, or a phone command. Voice recognition depends on the device's installed speech recognizer; typed chat is available independently.

## Scope
Android 11+ arm64, subject to RAM and runtime compatibility. Local chat is not a live web search, and smaller models can be wrong. Context is bounded and kept in memory within the assistant activity. Model-proposed actions are allowlisted and require confirmation. Direct existing commands still use Android intents. No unrestricted root/shell access, background screen capture, or silent messaging. Existing voice engine and application ID retained. Model file is not included in backups.

## Test before merging
- Build the release APK through CI; verify update signing matches the installed ROM APK.
- Import official model; verify both typed and voice questions, multiple follow-ups, and no-model errors.
- Try a timer, flashlight, app launch, rejected and accepted model action, lock screen, dismissal while generating, and offline typed chat.
- Test on Pixel 10 and another arm64 phone; verify memory/thermal behavior and the existing neural TTS.
- Do not merge or ship in the ROM until verified on hardware.
