import UIKit
import Capacitor
import FirebaseMessaging
import WebKit

@objc(LinoLifeFirebasePlugin)
class LinoLifeFirebasePlugin: CAPPlugin, CAPBridgedPlugin {
    let identifier = "LinoLifeFirebasePlugin"
    let jsName = "LinoLifeFirebase"
    let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "deleteToken", returnType: CAPPluginReturnPromise)
    ]

    @objc func deleteToken(_ call: CAPPluginCall) {
        Messaging.messaging().isAutoInitEnabled = false
        Messaging.messaging().deleteToken { error in
            if let error = error {
                call.reject(error.localizedDescription)
            } else {
                call.resolve()
            }
        }
    }
}

class LinoLifeViewController: CAPBridgeViewController {
    private var startupCover: UIView?
    private var recovery: UIStackView?
    private var connectionTimeout: DispatchWorkItem?
    private var startupLogo: UIImageView?
    private var startupProgress: UIView?
    private var loadingBar: UIView?
    private var revealContent: DispatchWorkItem?
    private var startupShownAt = ProcessInfo.processInfo.systemUptime
    private var startupReady = false

    override func webViewConfiguration(for instanceConfiguration: InstanceConfiguration) -> WKWebViewConfiguration {
        let configuration = super.webViewConfiguration(for: instanceConfiguration)
        // Keep the encrypted HttpOnly recaller in WebKit's persistent app sandbox.
        // Never copy passwords/cookies into UserDefaults, localStorage or bridge responses.
        configuration.websiteDataStore = WKWebsiteDataStore.default()
        return configuration
    }

    override func capacitorDidLoad() {
        // The hosted app stays light even when the device uses dark appearance.
        // Do not expose a dynamic black canvas while WebKit replaces a document.
        if #available(iOS 15.0, *) {
            webView?.underPageBackgroundColor = .white
        }
        bridge?.registerPluginInstance(LinoLifeFirebasePlugin())
        let startup = LinoLifeStartupPlugin()
        startup.owner = self
        bridge?.registerPluginInstance(startup)
        let teammateQr = LinoLifeTeammateQrPlugin()
        teammateQr.owner = self
        bridge?.registerPluginInstance(teammateQr)
        for name in ["native-push", "native-startup", "native-payment-return"] {
            guard let url = Bundle.main.url(forResource: "public/" + name, withExtension: "js"),
                  let source = try? String(contentsOf: url, encoding: .utf8) else {
                assertionFailure("Bundled " + name + ".js is missing. Run npx cap sync ios.")
                continue
            }
            webView?.configuration.userContentController.addUserScript(
                WKUserScript(source: source, injectionTime: .atDocumentStart, forMainFrameOnly: true)
            )
        }
        showStartupCover()
    }

    fileprivate var isAppPage: Bool {
        guard let entry = bridge?.config.serverURL, let page = webView?.url else { return false }
        let path = entry.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        return page.scheme == "https" && entry.host == page.host && entry.port == page.port &&
            (page.path == "/" + path || page.path.hasPrefix("/" + path + "/"))
    }

    fileprivate var isRecoveryDocument: Bool {
        guard let errorURL = bridge?.config.errorPathURL else { return false }
        return webView?.url == errorURL
    }

    private func showStartupCover() {
        if startupCover == nil {
            let cover = UIView()
            cover.backgroundColor = .white
            cover.translatesAutoresizingMaskIntoConstraints = false
            cover.accessibilityIdentifier = "linolife-startup-cover"
            let image = UIImageView(image: UIImage(named: "Splash"))
            image.contentMode = .scaleAspectFit
            image.translatesAutoresizingMaskIntoConstraints = false
            cover.addSubview(image)
            let progress = UIView()
            progress.backgroundColor = UIColor(red: 0.99, green: 0.18, blue: 0.54, alpha: 0.12)
            progress.layer.cornerRadius = 1.5
            progress.clipsToBounds = true
            progress.translatesAutoresizingMaskIntoConstraints = false
            progress.isAccessibilityElement = true
            progress.accessibilityLabel = "Loading Lino Life"
            let bar = UIView(frame: CGRect(x: -40, y: 0, width: 40, height: 3))
            bar.backgroundColor = UIColor(red: 0.99, green: 0.18, blue: 0.54, alpha: 1)
            bar.layer.cornerRadius = 1.5
            progress.addSubview(bar)
            cover.addSubview(progress)
            let message = UILabel()
            message.text = "Unable to connect. Your sign-in is kept on this device."
            message.textColor = .black
            message.numberOfLines = 0
            message.textAlignment = .center
            message.font = .preferredFont(forTextStyle: .body)
            let retry = UIButton(type: .system)
            retry.setTitle("Try again", for: .normal)
            retry.setTitleColor(.black, for: .normal)
            retry.backgroundColor = UIColor(red: 0.99, green: 0.18, blue: 0.54, alpha: 1)
            retry.layer.cornerRadius = 20
            retry.addTarget(self, action: #selector(retryStartup), for: .touchUpInside)
            let stack = UIStackView(arrangedSubviews: [message, retry])
            stack.axis = .vertical
            stack.spacing = 16
            stack.translatesAutoresizingMaskIntoConstraints = false
            cover.addSubview(stack)
            view.addSubview(cover)
            NSLayoutConstraint.activate([
                cover.leadingAnchor.constraint(equalTo: view.leadingAnchor),
                cover.trailingAnchor.constraint(equalTo: view.trailingAnchor),
                cover.topAnchor.constraint(equalTo: view.topAnchor),
                cover.bottomAnchor.constraint(equalTo: view.bottomAnchor),
                image.leadingAnchor.constraint(equalTo: cover.leadingAnchor),
                image.trailingAnchor.constraint(equalTo: cover.trailingAnchor),
                image.topAnchor.constraint(equalTo: cover.topAnchor),
                image.bottomAnchor.constraint(equalTo: cover.bottomAnchor),
                progress.widthAnchor.constraint(equalToConstant: 120),
                progress.heightAnchor.constraint(equalToConstant: 3),
                progress.centerXAnchor.constraint(equalTo: cover.centerXAnchor),
                progress.centerYAnchor.constraint(equalTo: cover.centerYAnchor, constant: 50),
                stack.leadingAnchor.constraint(equalTo: cover.safeAreaLayoutGuide.leadingAnchor, constant: 24),
                stack.trailingAnchor.constraint(equalTo: cover.safeAreaLayoutGuide.trailingAnchor, constant: -24),
                stack.topAnchor.constraint(equalTo: cover.centerYAnchor, constant: 80),
                retry.heightAnchor.constraint(greaterThanOrEqualToConstant: 48)
            ])
            startupCover = cover
            recovery = stack
            startupLogo = image
            startupProgress = progress
            loadingBar = bar
        }
        revealContent?.cancel()
        startupReady = false
        startupShownAt = ProcessInfo.processInfo.systemUptime
        startupCover?.layer.removeAllAnimations()
        startupCover?.alpha = 1
        startupCover?.isHidden = false
        recovery?.isHidden = true
        let animate = !UIAccessibility.isReduceMotionEnabled
        startupLogo?.layer.removeAllAnimations()
        startupLogo?.alpha = animate ? 0.35 : 1
        startupLogo?.transform = animate ? CGAffineTransform(scaleX: 0.94, y: 0.94) : .identity
        UIView.animate(withDuration: animate ? 0.38 : 0, delay: 0, options: [.curveEaseOut]) {
            self.startupLogo?.alpha = 1
            self.startupLogo?.transform = .identity
        }
        startupProgress?.isHidden = !animate
        loadingBar?.layer.removeAllAnimations()
        if animate {
            let motion = CABasicAnimation(keyPath: "transform.translation.x")
            motion.fromValue = 0
            motion.toValue = 160
            motion.duration = 1.1
            motion.repeatCount = .infinity
            loadingBar?.layer.add(motion, forKey: "loading")
        }
        connectionTimeout?.cancel()
        let timeout = DispatchWorkItem { [weak self] in self?.showConnectionRecovery() }
        connectionTimeout = timeout
        DispatchQueue.main.asyncAfter(deadline: .now() + 20, execute: timeout)
    }

    fileprivate func finishStartup() {
        connectionTimeout?.cancel()
        guard !startupReady, startupCover != nil else { return }
        startupReady = true
        let remaining = UIAccessibility.isReduceMotionEnabled ? 0
            : max(0, 0.48 - (ProcessInfo.processInfo.systemUptime - startupShownAt))
        let reveal = DispatchWorkItem { [weak self] in
            guard let self, self.startupReady, let cover = self.startupCover else { return }
            UIView.animate(withDuration: UIAccessibility.isReduceMotionEnabled ? 0 : 0.22, animations: {
                cover.alpha = 0
            }, completion: { [weak self] finished in
                if finished && self?.startupReady == true {
                    cover.isHidden = true
                    self?.loadingBar?.layer.removeAllAnimations()
                }
            })
        }
        revealContent = reveal
        DispatchQueue.main.asyncAfter(deadline: .now() + remaining, execute: reveal)
    }

    fileprivate func showConnectionRecovery() {
        if startupCover == nil { showStartupCover() }
        revealContent?.cancel()
        startupReady = false
        connectionTimeout?.cancel()
        startupCover?.layer.removeAllAnimations()
        startupCover?.alpha = 1
        startupCover?.isHidden = false
        recovery?.isHidden = false
        startupProgress?.isHidden = true
        loadingBar?.layer.removeAllAnimations()
    }

    @objc fileprivate func retryStartup() {
        guard let entry = bridge?.config.serverURL else { return }
        showStartupCover()
        webView?.stopLoading()
        // Safe entry GET only; never reload/replay a checkout POST on reconnect.
        webView?.load(URLRequest(url: entry, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 30))
    }

    deinit {
        connectionTimeout?.cancel()
        revealContent?.cancel()
    }
}

@objc(LinoLifeTeammateQrPlugin)
class LinoLifeTeammateQrPlugin: CAPPlugin, CAPBridgedPlugin, UIDocumentPickerDelegate {
    let identifier = "LinoLifeTeammateQrPlugin"
    let jsName = "LinoLifeTeammateQr"
    let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "present", returnType: CAPPluginReturnPromise)
    ]
    weak var owner: LinoLifeViewController?
    private var pendingSave: (call: CAPPluginCall, file: URL)?

    @objc func present(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            let limit = 512 * 1024
            guard let owner = self.owner, owner.isAppPage, owner.presentedViewController == nil,
                  let action = call.getString("action"),
                  let encoded = call.getString("png"), encoded.utf8.count <= 4 * ((limit + 2) / 3),
                  let data = Data(base64Encoded: encoded), (24...limit).contains(data.count),
                  data.starts(with: [137, 80, 78, 71, 13, 10, 26, 10]),
                  let image = UIImage(data: data) else {
                call.reject("Unable to open the QR image")
                return
            }
            if action == "share" {
                let sheet = UIActivityViewController(activityItems: [image], applicationActivities: nil)
                if let popover = sheet.popoverPresentationController {
                    popover.sourceView = owner.view
                    popover.sourceRect = CGRect(x: owner.view.bounds.midX, y: owner.view.bounds.midY, width: 1, height: 1)
                    popover.permittedArrowDirections = []
                }
                sheet.completionWithItemsHandler = { _, completed, _, error in
                    if error != nil { call.reject("Could not share the QR image") }
                    else { call.resolve(["status": completed ? "opened" : "cancelled"]) }
                }
                owner.present(sheet, animated: true)
            } else if action == "save", self.pendingSave == nil {
                do {
                    let id = UUID().uuidString.prefix(8)
                    let file = FileManager.default.temporaryDirectory.appendingPathComponent("LinoLife-Teammate-QR-\(id).png")
                    try data.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
                    let picker = UIDocumentPickerViewController(forExporting: [file], asCopy: true)
                    self.pendingSave = (call, file)
                    picker.delegate = self
                    picker.isModalInPresentation = true
                    owner.present(picker, animated: true)
                } catch {
                    call.reject("Could not prepare the PNG file")
                }
            } else {
                call.reject("QR action unavailable")
            }
        }
    }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        completeSave(urls.isEmpty ? "cancelled" : "saved")
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        completeSave("cancelled")
    }

    private func completeSave(_ status: String) {
        guard let pending = pendingSave else { return }
        pendingSave = nil
        try? FileManager.default.removeItem(at: pending.file)
        pending.call.resolve(["status": status])
    }
}

@objc(LinoLifeStartupPlugin)
class LinoLifeStartupPlugin: CAPPlugin, CAPBridgedPlugin {
    let identifier = "LinoLifeStartupPlugin"
    let jsName = "LinoLifeStartup"
    let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "ready", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "unavailable", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "retry", returnType: CAPPluginReturnPromise)
    ]
    weak var owner: LinoLifeViewController?

    @objc func ready(_ call: CAPPluginCall) {
        DispatchQueue.main.async { [weak self] in
            guard let owner = self?.owner, owner.isAppPage else {
                call.reject("Untrusted startup document")
                return
            }
            owner.finishStartup()
            call.resolve()
        }
    }

    @objc func unavailable(_ call: CAPPluginCall) {
        DispatchQueue.main.async { [weak self] in
            if let owner = self?.owner, owner.isRecoveryDocument { owner.showConnectionRecovery() }
            call.resolve()
        }
    }

    @objc func retry(_ call: CAPPluginCall) {
        DispatchQueue.main.async { [weak self] in
            if let owner = self?.owner, owner.isRecoveryDocument { owner.retryStartup() }
            call.resolve()
        }
    }
}
