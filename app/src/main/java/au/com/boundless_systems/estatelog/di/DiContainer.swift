
class DIContainer {

    static let shared = DIContainer()
    private init() {}

    // lazy — created only when first accessed
    // Equivalent of Koin's single{ } lazy evaluation
    lazy var webBridgeRepository: WebBridgeRepository = {
        WebBridgeRepositoryImpl()
    }()

    lazy var offlineRepository: OfflineRepository = {
        OfflineRepositoryImpl(
            storage: localStorage
        )
    }()

    lazy var localStorage: LocalStorage = {
        UserDefaultsLocalStorage()
    }()

    lazy var connectivityRepository: ConnectivityRepository = {
        ConnectivityRepositoryImpl()
    }()

    lazy var speechRepository: SpeechRepository = {
        SpeechRepositoryImpl()
    }()
}