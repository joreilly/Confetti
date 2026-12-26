import XCTest

import ConfettiKit

final class ConfettiTests: XCTestCase {
    
    private static let graph = IosGraphKt.createIosGraph()
    
    override func setUp() {
        executionTimeAllowance = 60
        continueAfterFailure = true
    }
    
    override func setUpWithError() throws {
    }

    override func tearDownWithError() throws {
    }

    func testGetConferences() async throws {
        let viewModel = Self.graph.conferencesViewModel.create(
            onBack: nil,
            onConferenceSelected: { _ in }
        )
        
        let uiState = await awaitForState(viewModel.uiState) { $0 as? ConferencesComponentSuccess }
        
        XCTAssert(!uiState.conferenceListByYear.isEmpty)
    }
    
    func testGetSessions() async throws {
        let viewModel = Self.graph.sessionsViewModel.create(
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
