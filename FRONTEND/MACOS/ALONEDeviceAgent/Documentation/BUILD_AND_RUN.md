# Build & Run Guide — ALONE Device Agent for macOS

## System Requirements
- Apple Silicon or Intel Mac running macOS 14.0 Sonoma or later.
- Swift 5.9+ / Xcode Command Line Tools.

## Compilation Command
From the project directory:
```bash
cd macos/ALONEDeviceAgent
swiftc -target arm64-apple-macosx14.0 \
  -parse-as-library \
  $(find Sources -name "*.swift") \
  -o ALONEDeviceAgent.app/Contents/MacOS/ALONEDeviceAgent
```

## Ad-hoc Code Signing
```bash
codesign --force --deep --sign - ALONEDeviceAgent.app
```

## Running the Application
```bash
# Launch GUI:
open ALONEDeviceAgent.app

# Or run directly in terminal / background:
./ALONEDeviceAgent.app/Contents/MacOS/ALONEDeviceAgent &
```

## Running the Automated Test Suite
```bash
swiftc -target arm64-apple-macosx14.0 \
  $(find Sources -name "*.swift" ! -name "ALONEDeviceAgentApp.swift") \
  $(find Tests -name "*.swift") \
  -o /tmp/alone_test_runner && /tmp/alone_test_runner
```
