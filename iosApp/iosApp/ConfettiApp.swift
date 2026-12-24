import SwiftUI
import FirebaseAuth
import GoogleSignIn
import Combine
import ConfettiKit
import FirebaseCore


struct ComposeView: UIViewControllerRepresentable {
    let appDelegate: AppDelegate
    
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(
            graph: appDelegate.graph,
            viewModel: appDelegate.appViewModel,
            onSignIn: { appDelegate.signIn() },
            onSignOut: { appDelegate.signOut() }
        )
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}


struct ConfettiApp: View {
    let appDelegate: AppDelegate
    
    var body: some View {
        ComposeView(appDelegate: appDelegate)
            .ignoresSafeArea()
            .onOpenURL{ url in
                //Handle Google Oauth URL
                GIDSignIn.sharedInstance.handle(url)
            }.onAppear{
                //Firebase state change listeneer
                Auth.auth().addStateDidChangeListener{ auth, user in
                    if let user {
                        print("user logged in")
                        let confettiUser = NativeTokenProvider(user: user)
                        appDelegate.appViewModel.setUser(user: confettiUser)
                    } else {
                        print("user logged out")
                        appDelegate.appViewModel.setUser(user: nil)
                    }
                }
            }
    }
}


class NativeTokenProvider: ConfettiKit.User {
    private let user: FirebaseAuth.User

    var email: String?
    var name: String
    var photoUrl: String?
    var uid: String
    
    init(user: FirebaseAuth.User) {
        self.user = user
        self.email = user.email
        self.name = user.displayName ?? ""
        self.photoUrl = user.photoURL?.description
        self.uid = user.uid
    }
    
    func token(forceRefresh: Bool) async throws -> String? {
        return try await user.getIDToken()
    }
}
