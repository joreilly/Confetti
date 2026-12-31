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
    let graph: IosGraph = IosGraphKt.createIosGraph()
    let backDispatcher: BackDispatcher = BackDispatcherKt.BackDispatcher()
    private var applicationLifecycle: ApplicationLifecycle
    @Published var appComponent: DefaultAppComponent
    
    override init() {
        applicationLifecycle = ApplicationLifecycle()
        appComponent = graph.appComponent.create(
            componentContext: DefaultComponentContext(
                lifecycle: applicationLifecycle,
                stateKeeper: nil,
                instanceKeeper: nil,
                backHandler: backDispatcher
            ),
            onSignOut: {
                Task {
                    do {
                        try await Authentication().logout()
                    } catch let e {
                        print("Exception logging out, \(e)")
                    }
                }
            },
            onSignIn: {
                Task {
                    do {
                        try await Authentication().googleOauth()
                    } catch AuthenticationError.runtimeError(let errorMessage) {
                        print("Exception logging in, \(errorMessage)")
                    }
                }
            },
            initialConferenceId: nil,
            initialSessionId: nil,
            initialRoute: nil
        )
    }

    func onConferenceDeepLink(conferenceId: String, sessionId: String? = nil) {
        applicationLifecycle.destroy()
        applicationLifecycle = ApplicationLifecycle()
        appComponent = graph.appComponent.create(
            componentContext: DefaultComponentContext(
                lifecycle: applicationLifecycle,
                stateKeeper: nil,
                instanceKeeper: nil,
                backHandler: backDispatcher
            ),
            onSignOut: {},
            onSignIn: {},
            initialConferenceId: conferenceId,
            initialSessionId: sessionId,
            initialRoute: nil
        )
    }
}
