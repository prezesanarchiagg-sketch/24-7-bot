import CryptoKit
import Foundation

/// Saved connection details for the TV (the password lives in the Keychain).
struct TVConfig: Codable, Equatable {
    var ip: String
    var name: String
    var apiVersion: Int
    var secure: Bool
    var user: String?
    var mac: String?
}

/// What we learn about a TV before connecting.
struct TVInfo {
    var ip: String
    var name: String
    var apiVersion: Int
    var secure: Bool
    var needsPairing: Bool
    var system: [String: Any]
}

struct PendingPairing {
    var info: TVInfo
    var device: [String: String]
    var authKey: String
    var timestamp: Int
}

struct TVApp: Identifiable, Hashable {
    var id: String
    var label: String
}

enum TVError: LocalizedError {
    case message(String)
    case unauthorized

    var errorDescription: String? {
        switch self {
        case .message(let m): return m
        case .unauthorized: return "The TV rejected the login. Please pair again in Settings."
        }
    }
}

/// Talks to a Philips TV using the JointSPACE API.
/// Android Philips TVs use HTTPS on port 1926 with a self-signed certificate and HTTP digest auth.
/// Older models use plain HTTP on port 1925.
final class TVClient: NSObject, URLSessionTaskDelegate {
    static let httpPort = 1925
    static let httpsPort = 1926

    /// Shared secret every Philips TV uses to verify pairing requests.
    private static let sharedKey = Data(base64Encoded:
        "ZmVay1EQVFOaZhwQ4Kv81ypLAZNczV9sG4KkseXWn1NEk6cXmPKO/MCa9sryslvLCFMnNe4Z4CPXzToowvhHvA==")!

    var config: TVConfig?
    var password: String?
    /// Credential used while pairing (before `config` exists).
    private var pairingCredential: URLCredential?

    private lazy var session: URLSession = {
        let c = URLSessionConfiguration.ephemeral
        c.timeoutIntervalForRequest = 6
        c.urlCredentialStorage = nil
        c.httpAdditionalHeaders = ["Accept": "application/json"]
        return URLSession(configuration: c, delegate: self, delegateQueue: nil)
    }()

    // MARK: - URLSession delegate (self-signed certificate + digest auth)

    func urlSession(_ session: URLSession, task: URLSessionTask,
                    didReceive challenge: URLAuthenticationChallenge,
                    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        let space = challenge.protectionSpace
        switch space.authenticationMethod {
        case NSURLAuthenticationMethodServerTrust:
            // The TV uses its own self-signed certificate; we only ever talk to the TV.
            if let trust = space.serverTrust {
                completionHandler(.useCredential, URLCredential(trust: trust))
            } else {
                completionHandler(.performDefaultHandling, nil)
            }
        case NSURLAuthenticationMethodHTTPDigest, NSURLAuthenticationMethodHTTPBasic:
            guard challenge.previousFailureCount == 0 else {
                completionHandler(.rejectProtectionSpace, nil)
                return
            }
            if let cred = pairingCredential {
                completionHandler(.useCredential, cred)
            } else if let user = config?.user, let pass = password {
                completionHandler(.useCredential, URLCredential(user: user, password: pass, persistence: .forSession))
            } else {
                completionHandler(.performDefaultHandling, nil)
            }
        default:
            completionHandler(.performDefaultHandling, nil)
        }
    }

    // MARK: - HTTP

    private func raw(_ method: String, ip: String, secure: Bool, version: Int, path: String,
                     body: [String: Any]? = nil, timeout: TimeInterval = 6) async throws -> (Int, [String: Any]) {
        let scheme = secure ? "https" : "http"
        let port = secure ? Self.httpsPort : Self.httpPort
        guard let url = URL(string: "\(scheme)://\(ip):\(port)/\(version)/\(path)") else {
            throw TVError.message("Invalid TV address")
        }
        var req = URLRequest(url: url, timeoutInterval: timeout)
        req.httpMethod = method
        if let body = body {
            req.httpBody = try JSONSerialization.data(withJSONObject: body)
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        let (data, response) = try await session.data(for: req)
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        let json = (try? JSONSerialization.jsonObject(with: data, options: [.fragmentsAllowed])) as? [String: Any] ?? [:]
        return (status, json)
    }

    /// Call the configured TV, e.g. `try await call("POST", "input/key", ["key": "Mute"])`.
    @discardableResult
    func call(_ method: String, _ path: String, _ body: [String: Any]? = nil) async throws -> [String: Any] {
        guard let c = config else { throw TVError.message("Set up your TV in Settings first") }
        let result: (Int, [String: Any])
        do {
            result = try await raw(method, ip: c.ip, secure: c.secure, version: c.apiVersion, path: path, body: body)
        } catch {
            throw TVError.message("Can't reach the TV at \(c.ip). Is it on and on the same Wi-Fi?")
        }
        if result.0 == 401 { throw TVError.unauthorized }
        if result.0 >= 400 { throw TVError.message("The TV answered \(result.0) for \(path)") }
        return result.1
    }

    // MARK: - Setup

    func detect(ip: String) async throws -> TVInfo {
        let attempts: [(Bool, Int)] = [(true, 6), (false, 6), (false, 5), (false, 1)]
        for (secure, version) in attempts {
            guard let (status, system) = try? await raw("GET", ip: ip, secure: secure, version: version,
                                                        path: "system", timeout: 3),
                  status == 200 else { continue }
            let apiVersion = ((system["api_version"] as? [String: Any])?["Major"] as? NSNumber)?.intValue ?? version
            let features = ((system["featuring"] as? [String: Any])?["systemfeatures"] as? [String: Any]) ?? [:]
            let needsPairing = (features["pairing_type"] as? String) == "digest_auth_pairing" || (secure && apiVersion >= 6)
            return TVInfo(ip: ip,
                          name: system["name"] as? String ?? "Philips TV",
                          apiVersion: apiVersion,
                          secure: secure || needsPairing,
                          needsPairing: needsPairing,
                          system: system)
        }
        throw TVError.message("No Philips TV answered at \(ip). Check the IP address and that the TV is switched on.")
    }

    /// Ask the TV to show a PIN on screen.
    func startPairing(_ info: TVInfo) async throws -> PendingPairing {
        let device: [String: String] = [
            "device_name": "iPhone Remote",
            "device_os": "iOS",
            "app_id": "tv.remote.philips",
            "app_name": "TV Remote",
            "type": "native",
            "id": UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(16).lowercased(),
        ]
        var access: [String: Any] = ["scope": ["read", "write", "control"]]
        if let featuring = info.system["featuring"] { access["featuring"] = featuring }
        let body: [String: Any] = ["scope": ["read", "write", "control"], "access": access, "device": device]

        let (_, data) = try await raw("POST", ip: info.ip, secure: true, version: info.apiVersion,
                                      path: "pair/request", body: body)
        guard (data["error_id"] as? String) == "SUCCESS",
              let authKey = data["auth_key"] as? String,
              let ts = (data["timestamp"] as? NSNumber)?.intValue else {
            throw TVError.message("The TV refused to pair (\(data["error_id"] as? String ?? "no answer")). Try again.")
        }
        return PendingPairing(info: info, device: device, authKey: authKey, timestamp: ts)
    }

    static func signature(timestamp: Int, pin: String) -> String {
        let mac = HMAC<Insecure.SHA1>.authenticationCode(for: Data("\(timestamp)\(pin)".utf8),
                                                         using: SymmetricKey(data: sharedKey))
        return Data(mac).base64EncodedString()
    }

    /// Finish pairing with the PIN shown on the TV. Returns the saved config and password.
    func finishPairing(_ p: PendingPairing, pin: String) async throws -> (TVConfig, String) {
        let user = p.device["id"] ?? ""
        pairingCredential = URLCredential(user: user, password: p.authKey, persistence: .forSession)
        defer { pairingCredential = nil }
        let body: [String: Any] = [
            "auth": [
                "auth_AppId": "1",
                "auth_appId": "1",
                "pin": pin,
                "auth_timestamp": p.timestamp,
                "auth_signature": Self.signature(timestamp: p.timestamp, pin: pin),
            ],
            "device": p.device,
        ]
        let (status, data) = try await raw("POST", ip: p.info.ip, secure: true, version: p.info.apiVersion,
                                           path: "pair/grant", body: body)
        let err = data["error_id"] as? String
        guard err == "SUCCESS" else {
            if err == "INVALID_PIN" { throw TVError.message("Wrong PIN. Try again.") }
            throw TVError.message("Pairing failed (\(err ?? "HTTP \(status)")).")
        }
        let cfg = TVConfig(ip: p.info.ip, name: p.info.name, apiVersion: p.info.apiVersion,
                           secure: true, user: user, mac: nil)
        return (cfg, p.authKey)
    }
}
