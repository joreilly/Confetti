import ConfettiKit

func awaitForState<R>(_ state: Kotlinx_coroutines_coreStateFlow, predicate: (Any?) -> R?) async -> R {
    // The state only loads while something collects it.
    let collecting = IosStateFlowsKt.startCollecting(flow: state)
    defer { collecting.cancel(cause: nil) }
    while true {
        try? await Task.sleep(for: .milliseconds(500))

        if let result = predicate(state.value) {
            return result
        }
    }
}
