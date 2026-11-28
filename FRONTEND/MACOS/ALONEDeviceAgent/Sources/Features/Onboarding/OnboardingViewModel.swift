import Foundation

public final class OnboardingViewModel: ObservableObject {
    @Published public var currentStep = 0

    public func next() {
        currentStep += 1
    }
}
