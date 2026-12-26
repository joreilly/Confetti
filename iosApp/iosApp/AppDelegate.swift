//
//  AppDelegate.swift
//  iosApp
//
//  Created by Arkadii Ivanov on 11/05/2023.
//  Copyright © 2023 orgName. All rights reserved.
//

import SwiftUI
import ConfettiKit


class AppDelegate : NSObject, UIApplicationDelegate, ObservableObject {
    let graph: IosGraph
    let appViewModel: AppViewModel
    
    override init() {
        graph = IosGraphKt.createIosGraph()
        appViewModel = MainViewControllerKt.createAppViewModel(graph: graph)
    }

    func signIn() {
        Task {
            do {
                try await Authentication().googleOauth()
            } catch AuthenticationError.runtimeError(let errorMessage) {
                print("Exception logging in, \(errorMessage)")
            }
        }
    }

    func signOut() {
        Task {
            do {
                try await Authentication().logout()
            } catch let e {
                print("Exception logging out, \(e)")
            }
        }
    }

    func onConferenceDeepLink(conferenceId: String, sessionId: String? = nil) {
        let page: ConferencePage = if let sessionId {
            ConferencePageSession(id: sessionId)
        } else {
            ConferencePageHome(tab: .sessions)
        }
        appViewModel.showRoute(route: AppRouteConference(conference: conferenceId, page: page))
    }
}
