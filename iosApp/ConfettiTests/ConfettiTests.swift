import XCTest

import ConfettiKit

final class ConfettiTests: XCTestCase {
    
    private let graph = IosGraphKt.createIosGraph()
    private let lifecycle = LifecycleRegistryKt.LifecycleRegistry(initialState: .resumed)
    
    private lazy var context: ComponentContext = {
        DefaultComponentContext(lifecycle: lifecycle)
    }()
    
    override func setUp() {
        executionTimeAllowance = 60
        continueAfterFailure = true
    }
    
    override func setUpWithError() throws {
    }

    override func tearDownWithError() throws {
    }

    func testGetConferences() async throws {
        let viewModel = graph.conferencesComponent.create(
            componentContext: context,
            onBack: nil,
            onConferenceSelected: { _ in }
        )
        
        let uiState = await awaitForState(viewModel.uiState) { $0 as? ConferencesComponentSuccess }
        
        XCTAssert(!uiState.conferenceListByYear.isEmpty)
    }
    
    func testGetSessions() async throws {
        let viewModel = graph.sessionsComponent.create(
            componentContext: context,
            conference: "test",
            user: nil,
            onSessionSelected: { _ in },
            onSignIn: {},
            persistTrackSelection: false,
            onSpeakerSelected: { _ in }
        )
        
        let uiState = await awaitForState(viewModel.uiState) { $0 as? SessionsUiStateSuccess }

        XCTAssert(!uiState.sessionsByStartTimeList.isEmpty)
    }

}
