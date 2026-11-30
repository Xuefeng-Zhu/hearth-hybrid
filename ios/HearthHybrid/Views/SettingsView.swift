import SwiftUI

/// Hearth workspace Settings screen matching `web/index.html` (`#settings-view`)
/// and Android's `SettingsScreen.kt`.
struct SettingsView: View {
    @Bindable var viewModel: HearthViewModel
    var onBack: (() -> Void)? = nil

    @AppStorage(HearthSettingsKeys.keepOnDevice) private var storedKeepOnDevice: Bool = false
    @AppStorage(HearthSettingsKeys.showEmail) private var storedShowEmail: Bool = true
    @AppStorage(HearthSettingsKeys.weatherMode) private var storedWeatherMode: String = WeatherLocationMode.location.rawValue
    @AppStorage(HearthSettingsKeys.weatherCity) private var storedWeatherCity: String = ""

    @State private var cityInput: String = ""

    private var keepOnDeviceBinding: Binding<Bool> {
        Binding(
            get: { viewModel.keepOnDevice },
            set: { enabled in
                storedKeepOnDevice = enabled
                viewModel.setKeepOnDevice(enabled)
            }
        )
    }

    private var showEmailBinding: Binding<Bool> {
        Binding(
            get: { viewModel.showEmail },
            set: { enabled in
                storedShowEmail = enabled
                viewModel.setShowEmail(enabled)
            }
        )
    }

    var body: some View {
        VStack(spacing: 0) {
            HearthTopBar(title: "Settings", viewModel: viewModel, onBack: onBack)

            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    introSection
                    routingCard
                    RoutingLogView(viewModel: viewModel)
                    onDeviceAICard
                    spriteSyncCard
                    weatherLocationCard
                    emailCard
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 20)
            }
            .refreshable {
                await viewModel.refreshSprite()
            }
        }
        .background(EmberTheme.canvas)
        .onAppear {
            if cityInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                cityInput = viewModel.weatherCityLabel.isEmpty ? storedWeatherCity : viewModel.weatherCityLabel
            }
        }
        .onChange(of: storedKeepOnDevice) { _, updated in
            if viewModel.keepOnDevice != updated {
                viewModel.setKeepOnDevice(updated)
            }
        }
        .onChange(of: viewModel.keepOnDevice) { _, updated in
            if storedKeepOnDevice != updated {
                storedKeepOnDevice = updated
            }
        }
        .onChange(of: viewModel.weatherCityLabel) { _, updated in
            if !updated.isEmpty {
                cityInput = updated
                storedWeatherCity = updated
            }
        }
    }

    // MARK: - Intro

    private var introSection: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("Settings")
                .font(.system(size: 26, weight: .medium, design: .serif))
                .tracking(-0.5)
                .foregroundStyle(EmberTheme.text)

            Text("Configure hybrid routing, weather location, and workspace preferences on this device.")
                .font(.subheadline)
                .foregroundStyle(EmberTheme.muted)
        }
        .padding(.bottom, 2)
    }

    // MARK: - 1. Routing

    private var routingCard: some View {
        settingsCard(systemImage: "arrow.triangle.branch", title: "Routing") {
            VStack(alignment: .leading, spacing: 8) {
                optionRow(
                    label: "Smart hybrid",
                    selected: !keepOnDeviceBinding.wrappedValue,
                    action: { keepOnDeviceBinding.wrappedValue = false }
                )

                divider

                optionRow(
                    label: "Keep on device",
                    selected: keepOnDeviceBinding.wrappedValue,
                    action: { keepOnDeviceBinding.wrappedValue = true }
                )

                Text(
                    keepOnDeviceBinding.wrappedValue
                        ? "Runs every prompt strictly on this device and disables cloud tools."
                        : "Private low-complexity notes stay on device; complex private prompts are redacted locally before cloud inference."
                )
                .font(.footnote)
                .foregroundStyle(EmberTheme.muted)
                .padding(.top, 2)
            }
        }
    }

    // MARK: - 2. On-device AI

    private var onDeviceAICard: some View {
        let dotColor: Color = {
            switch viewModel.onDeviceAvailability {
            case .available:
                return EmberTheme.badgeDeviceFG
            case .modelNotReady:
                return EmberTheme.badgeCloudFG
            case .appleIntelligenceNotEnabled, .deviceNotEligible, .unavailable:
                return EmberTheme.badgeRedactedFG
            }
        }()

        return settingsCard(systemImage: "sparkles", title: "On-device AI") {
            VStack(alignment: .leading, spacing: 8) {
                readOnlyRow(
                    label: "Apple Intelligence",
                    value: viewModel.onDeviceAvailability.chipLabel,
                    dotColor: dotColor
                )

                Text(viewModel.onDeviceAvailability.hintMessage)
                    .font(.footnote)
                    .foregroundStyle(EmberTheme.secondaryText)

                Text("Without an on-device model, Hearth uses the cloud and redacts private details first.")
                    .font(.footnote)
                    .foregroundStyle(EmberTheme.muted)
            }
        }
    }

    // MARK: - 3. Sprite Sync

    private var spriteSyncCard: some View {
        let connected = viewModel.isOnline && viewModel.spriteOnline
        let statusLabel = connected ? "Connected" : "Offline / Local"
        let dotColor = connected ? EmberTheme.badgeDeviceFG : EmberTheme.muted

        return settingsCard(systemImage: "cloud", title: "Sprite sync") {
            VStack(alignment: .leading, spacing: 8) {
                readOnlyRow(
                    label: "Backend connection",
                    value: statusLabel,
                    dotColor: dotColor
                )

                if let deviceLabel = viewModel.registeredDeviceLabel, !deviceLabel.isEmpty {
                    divider
                    readOnlyRow(
                        label: "Registered device",
                        value: deviceLabel,
                        dotColor: nil
                    )
                }
            }
        }
    }

    // MARK: - 4. Weather Location

    private var weatherLocationCard: some View {
        settingsCard(systemImage: "sun.max", title: "Weather location") {
            VStack(alignment: .leading, spacing: 8) {
                optionRow(
                    label: "Use my location",
                    selected: viewModel.weatherMode == .location,
                    action: {
                        storedWeatherMode = WeatherLocationMode.location.rawValue
                        viewModel.setWeatherMode(.location)
                    }
                )

                divider

                optionRow(
                    label: "City",
                    selected: viewModel.weatherMode == .city,
                    action: {
                        if viewModel.weatherCityLat != nil && viewModel.weatherCityLon != nil {
                            storedWeatherMode = WeatherLocationMode.city.rawValue
                        }
                        viewModel.setWeatherMode(.city)
                    }
                )

                HStack(spacing: 8) {
                    TextField("e.g. Seattle or London", text: $cityInput)
                        .textInputAutocapitalization(.words)
                        .autocorrectionDisabled()
                        .submitLabel(.done)
                        .onSubmit {
                            Task { await viewModel.saveWeatherCity(cityInput) }
                        }
                        .font(.subheadline)
                        .foregroundStyle(EmberTheme.text)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(EmberTheme.fieldSurface, in: RoundedRectangle(cornerRadius: 10))
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(EmberTheme.fieldBorder, lineWidth: 1)
                        )

                    Button {
                        Task { await viewModel.saveWeatherCity(cityInput) }
                    } label: {
                        HStack(spacing: 6) {
                            if viewModel.isGeocodingCity {
                                ProgressView()
                                    .controlSize(.mini)
                                    .tint(EmberTheme.onSolid)
                            }
                            Text(viewModel.isGeocodingCity ? "Saving…" : "Save")
                                .font(.footnote.weight(.semibold))
                        }
                        .foregroundStyle(EmberTheme.onSolid)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 10)
                        .background(EmberTheme.accentFill, in: RoundedRectangle(cornerRadius: 10))
                    }
                    .buttonStyle(.plain)
                    .disabled(viewModel.isGeocodingCity)
                }
                .padding(.top, 2)

                if let error = viewModel.weatherGeocodeError, !error.isEmpty {
                    Text(error)
                        .font(.footnote)
                        .foregroundStyle(EmberTheme.errorFG)
                } else if viewModel.weatherMode == .city, !viewModel.weatherCityLabel.isEmpty {
                    Text(viewModel.weatherCityLabel)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(EmberTheme.badgeDeviceFG)
                }
            }
        }
    }

    // MARK: - 5. Email

    private var emailCard: some View {
        settingsCard(systemImage: "envelope", title: "Email") {
            VStack(alignment: .leading, spacing: 8) {
                Toggle("Show Inbox and email drafts", isOn: showEmailBinding)
                    .font(.subheadline)
                    .foregroundStyle(EmberTheme.text)
                    .tint(EmberTheme.accentFill)

                Text("This only hides email in this app. The server setting is unchanged.")
                    .font(.footnote)
                    .foregroundStyle(EmberTheme.muted)
            }
        }
    }

    // MARK: - Shared Card & Row Helpers

    private var divider: some View {
        Rectangle()
            .fill(EmberTheme.border)
            .frame(height: 1)
    }

    @ViewBuilder
    private func settingsCard<Content: View>(
        systemImage: String,
        title: String,
        @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 9) {
                Image(systemName: systemImage)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(EmberTheme.accent)
                    .frame(width: 30, height: 30)
                    .background(EmberTheme.accentLight, in: RoundedRectangle(cornerRadius: 8))

                Text(title)
                    .font(.headline)
                    .foregroundStyle(EmberTheme.text)

                Spacer(minLength: 0)
            }

            content()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(EmberTheme.paper, in: RoundedRectangle(cornerRadius: 14))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(EmberTheme.border, lineWidth: 1)
        )
    }

    @ViewBuilder
    private func optionRow(
        label: String,
        selected: Bool,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image(systemName: selected ? "largecircle.fill.circle" : "circle")
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(selected ? EmberTheme.accent : EmberTheme.muted)

                Text(label)
                    .font(.subheadline.weight(selected ? .semibold : .regular))
                    .foregroundStyle(selected ? EmberTheme.selectionText : EmberTheme.text)

                Spacer(minLength: 0)
            }
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    @ViewBuilder
    private func readOnlyRow(
        label: String,
        value: String,
        dotColor: Color?
    ) -> some View {
        HStack(spacing: 8) {
            Text(label)
                .font(.subheadline)
                .foregroundStyle(EmberTheme.secondaryText)

            Spacer(minLength: 8)

            HStack(spacing: 6) {
                if let dotColor {
                    Circle()
                        .fill(dotColor)
                        .frame(width: 7, height: 7)
                }

                Text(value)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(dotColor ?? EmberTheme.text)
                    .multilineTextAlignment(.trailing)
            }
        }
        .padding(.vertical, 4)
    }
}
