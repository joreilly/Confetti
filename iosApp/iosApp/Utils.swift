import ConfettiKit

func awaitForState<R>(_ state: Kotlinx_coroutines_coreStateFlow, predicate: (Any?) -> R?) async -> R {
    while true {
        try? await Task.sleep(for: .milliseconds(500))

        if let result = predicate(state.value) {
            return result
        }
    }
}
