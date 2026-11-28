# ALONE Device Agent — File Structure Reference

```
macos/ALONEDeviceAgent/
|-- Package.swift
|-- Sources/
|   |-- ALONEDeviceAgentApp/
|   |   |-- ALONEDeviceAgentApp.swift
|   |   |-- AppDelegate.swift
|   |   |-- AppEnvironment.swift
|   |   |-- AppDependencies.swift
|   |   |-- AppLifecycle.swift
|   |   `-- Resources/
|   |       |-- Info.plist
|   |       `-- PrivacyInfo.xcprivacy
|   |-- Features/
|   |   |-- Dashboard/
|   |   |   |-- DashboardView.swift
|   |   |   |-- DashboardViewModel.swift
|   |   |   |-- DeviceStatusCard.swift
|   |   |   |-- PairingStatusCard.swift
|   |   |   |-- ConnectionSummaryView.swift
|   |   |   |-- RecentActivityView.swift
|   |   |   `-- DashboardState.swift
|   |   |-- Pairing/
|   |   |   |-- PairingView.swift
|   |   |   |-- PairingViewModel.swift
|   |   |   |-- QRCodeView.swift
|   |   |   |-- QRCodeGenerator.swift
|   |   |   |-- PairingInstructionsView.swift
|   |   |   |-- PairingStatusView.swift
|   |   |   |-- PairingErrorView.swift
|   |   |   |-- PairingCountdownView.swift
|   |   |   `-- PairingState.swift
|   |   |-- ConnectedDevices/
|   |   |   |-- ConnectedDevicesView.swift
|   |   |   |-- ConnectedDevicesViewModel.swift
|   |   |   |-- DeviceListView.swift
|   |   |   |-- DeviceRowView.swift
|   |   |   |-- DeviceDetailsView.swift
|   |   |   |-- DevicePermissionsView.swift
|   |   |   |-- DisconnectConfirmationView.swift
|   |   |   `-- RevokeDeviceConfirmationView.swift
|   |   |-- Settings/
|   |   |   |-- SettingsView.swift
|   |   |   |-- GeneralSettingsView.swift
|   |   |   |-- SecuritySettingsView.swift
|   |   |   |-- ConnectionSettingsView.swift
|   |   |   |-- PrivacySettingsView.swift
|   |   |   `-- AboutView.swift
|   |   |-- Onboarding/
|   |   |   |-- WelcomeView.swift
|   |   |   |-- SetupView.swift
|   |   |   `-- OnboardingViewModel.swift
|   |   `-- Activity/
|   |       |-- ActivityLogView.swift
|   |       |-- ActivityLogViewModel.swift
|   |       `-- ActivityRowView.swift
|   |-- Core/
|   |   |-- Models/
|   |   |   |-- DeviceIdentity.swift
|   |   |   |-- DeviceRecord.swift
|   |   |   |-- DeviceCapabilities.swift
|   |   |   |-- DevicePermission.swift
|   |   |   |-- ConnectionStatus.swift
|   |   |   |-- PairingStatus.swift
|   |   |   |-- PairingSession.swift
|   |   |   |-- TrustedDevice.swift
|   |   |   `-- ActivityEvent.swift
|   |   |-- Protocols/
|   |   |   |-- DeviceIdentityProviding.swift
|   |   |   |-- PairingManaging.swift
|   |   |   |-- ConnectionManaging.swift
|   |   |   |-- SecureStorageProviding.swift
|   |   |   |-- DeviceRegistryProviding.swift
|   |   |   |-- PermissionManaging.swift
|   |   |   `-- ActivityLogging.swift
|   |   |-- Errors/
|   |   |   |-- ALONEError.swift
|   |   |   |-- PairingError.swift
|   |   |   |-- ConnectionError.swift
|   |   |   `-- SecurityError.swift
|   |   |-- State/
|   |   |   |-- AppState.swift
|   |   |   `-- ConnectionStateStore.swift
|   |   `-- Utilities/
|   |       |-- DateProvider.swift
|   |       |-- Clock.swift
|   |       |-- IdentifierGenerator.swift
|   |       `-- MainActorHelpers.swift
|   |-- Nexus/
|   |   |-- Identity/
|   |   |   |-- DeviceIdentityManager.swift
|   |   |   |-- DeviceKeyManager.swift
|   |   |   |-- DeviceFingerprint.swift
|   |   |   `-- IdentityRegistration.swift
|   |   |-- Pairing/
|   |   |   |-- PairingCoordinator.swift
|   |   |   |-- PairingSessionManager.swift
|   |   |   |-- PairingPayload.swift
|   |   |   |-- PairingPayloadValidator.swift
|   |   |   |-- PairingExpiryManager.swift
|   |   |   |-- PairingReplayGuard.swift
|   |   |   |-- PairingRequestHandler.swift
|   |   |   `-- PairingResult.swift
|   |   |-- Discovery/
|   |   |   |-- LocalNetworkDiscovery.swift
|   |   |   |-- NetworkEndpoint.swift
|   |   |   `-- DiscoveryState.swift
|   |   |-- Transport/
|   |   |   |-- NexusTransport.swift
|   |   |   |-- TLSConnectionManager.swift
|   |   |   |-- PeerIdentityVerifier.swift
|   |   |   |-- ConnectionLifecycleManager.swift
|   |   |   |-- HeartbeatManager.swift
|   |   |   `-- NetworkReachability.swift
|   |   |-- Sessions/
|   |   |   |-- NexusSession.swift
|   |   |   |-- SessionManager.swift
|   |   |   |-- SessionAuthenticator.swift
|   |   |   `-- SessionExpiryManager.swift
|   |   |-- Authorization/
|   |   |   |-- AuthorizationManager.swift
|   |   |   |-- PermissionPolicy.swift
|   |   |   |-- CapabilityAuthorizer.swift
|   |   |   |-- RevocationManager.swift
|   |   |   `-- RequestPolicy.swift
|   |   |-- Messaging/
|   |   |   |-- NexusMessage.swift
|   |   |   |-- NexusMessageEncoder.swift
|   |   |   |-- NexusMessageDecoder.swift
|   |   |   |-- MessageValidator.swift
|   |   |   `-- RequestResponseRouter.swift
|   |   |-- Registry/
|   |   |   |-- TrustedDeviceRegistry.swift
|   |   |   |-- DeviceRegistryStore.swift
|   |   |   `-- DeviceRegistryRepository.swift
|   |   `-- Lifecycle/
|   |       |-- NexusLifecycleManager.swift
|   |       |-- NexusHealthMonitor.swift
|   |       `-- NexusConfiguration.swift
|   |-- Security/
|   |   |-- Storage/
|   |   |   |-- KeychainSecureStorage.swift
|   |   |   |-- KeychainAccessPolicy.swift
|   |   |   `-- SecureStorageModels.swift
|   |   |-- Cryptography/
|   |   |   |-- CryptoProvider.swift
|   |   |   |-- SecureRandomProvider.swift
|   |   |   `-- SignatureVerifier.swift
|   |   |-- Validation/
|   |   |   |-- InputValidator.swift
|   |   |   |-- PayloadSizeValidator.swift
|   |   |   `-- ProtocolVersionValidator.swift
|   |   `-- Privacy/
|   |       |-- SensitiveDataRedactor.swift
|   |       `-- PrivacyPolicy.swift
|   |-- DeviceCapabilities/
|   |   |-- CapabilityCatalog.swift
|   |   |-- CapabilityDefinition.swift
|   |   |-- CapabilityAvailability.swift
|   |   |-- MacCapabilityProvider.swift
|   |   |-- MacActionDispatcher.swift
|   |   |-- MacActionPolicy.swift
|   |   `-- MacActionResult.swift
|   |-- Infrastructure/
|   |   |-- Logging/
|   |   |   |-- AppLogger.swift
|   |   |   `-- LogRedaction.swift
|   |   |-- Persistence/
|   |   |   |-- DeviceRegistryPersistence.swift
|   |   |   `-- ActivityLogPersistence.swift
|   |   `-- Networking/
|   |       |-- NetworkClient.swift
|   |       `-- NetworkErrorMapper.swift
|   `-- Shared/
|       |-- Extensions/
|       |   |-- Color+ALONE.swift
|       |   |-- View+ALONE.swift
|       |   `-- Date+Formatting.swift
|       `-- Components/
|           |-- ALONEButton.swift
|           |-- StatusIndicator.swift
|           |-- EmptyStateView.swift
|           |-- LoadingStateView.swift
|           `-- ErrorStateView.swift
|-- Tests/
|   |-- ALONEDeviceAgentTests/
|   `-- ALONEDeviceAgentIntegrationTests/
`-- Documentation/
```
