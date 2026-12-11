import Foundation
import Network
import Security

// MARK: - Keychain (stores the TV pairing password)

enum Keychain {
    private static let service = "tv.remote.philips"

    static func set(_ value: String?, for account: String) {
        let base: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                   kSecAttrService as String: service,
                                   kSecAttrAccount as String: account]
        SecItemDelete(base as CFDictionary)
        guard let value = value else { return }
        var add = base
        add[kSecValueData as String] = Data(value.utf8)
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        SecItemAdd(add as CFDictionary, nil)
    }

    static func get(_ account: String) -> String? {
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword,
                                    kSecAttrService as String: service,
                                    kSecAttrAccount as String: account,
                                    kSecReturnData as String: true,
                                    kSecMatchLimit as String: kSecMatchLimitOne]
        var out: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &out) == errSecSuccess,
              let data = out as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }
}

// MARK: - Finding TVs on the Wi-Fi

enum LocalNetwork {
    /// The iPhone's own Wi-Fi IPv4 address, e.g. "192.168.1.23".
    static func wifiAddress() -> String? {
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return nil }
        defer { freeifaddrs(ifaddr) }
        var fallback: String?
        for ptr in sequence(first: first, next: { $0.pointee.ifa_next }) {
            let ifa = ptr.pointee
            guard let addr = ifa.ifa_addr, addr.pointee.sa_family == UInt8(AF_INET) else { continue }
            let name = String(cString: ifa.ifa_name)
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            getnameinfo(addr, socklen_t(addr.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST)
            let ip = String(cString: host)
            if name == "en0" { return ip }
            if name.hasPrefix("en"), !ip.hasPrefix("169.254") { fallback = ip }
        }
        return fallback
    }

    /// Is a TCP port open? Used to find TVs (they listen on 1925/1926).
    static func portOpen(_ host: String, _ port: UInt16, timeout: TimeInterval = 1.2) async -> Bool {
        await withCheckedContinuation { cont in
            let conn = NWConnection(host: NWEndpoint.Host(host), port: NWEndpoint.Port(rawValue: port)!, using: .tcp)
            let lock = NSLock()
            var finished = false
            func finish(_ ok: Bool) {
                lock.lock()
                defer { lock.unlock() }
                guard !finished else { return }
                finished = true
                conn.cancel()
                cont.resume(returning: ok)
            }
            conn.stateUpdateHandler = { state in
                switch state {
                case .ready: finish(true)
                case .failed, .waiting: finish(false)
                default: break
                }
            }
            conn.start(queue: .global())
            DispatchQueue.global().asyncAfter(deadline: .now() + timeout) { finish(false) }
        }
    }

    /// Scan the local /24 network for Philips TVs.
    static func findTVCandidates() async -> [String] {
        guard let me = wifiAddress() else { return [] }
        let prefix = me.split(separator: ".").dropLast().joined(separator: ".")
        return await withTaskGroup(of: String?.self) { group in
            for i in 1...254 {
                let ip = "\(prefix).\(i)"
                if ip == me { continue }
                group.addTask {
                    if await portOpen(ip, UInt16(TVClient.httpsPort)) { return ip }
                    if await portOpen(ip, UInt16(TVClient.httpPort)) { return ip }
                    return nil
                }
            }
            var found: [String] = []
            for await ip in group { if let ip = ip { found.append(ip) } }
            return found.sorted { $0.compare($1, options: .numeric) == .orderedAscending }
        }
    }
}

// MARK: - Wake-on-LAN

enum WakeOnLan {
    static func send(mac: String, tvIP: String) {
        let hex = mac.filter { $0.isHexDigit }
        guard hex.count == 12 else { return }
        var bytes = [UInt8]()
        var idx = hex.startIndex
        for _ in 0..<6 {
            let next = hex.index(idx, offsetBy: 2)
            bytes.append(UInt8(hex[idx..<next], radix: 16) ?? 0)
            idx = next
        }
        var packet = Data(repeating: 0xFF, count: 6)
        for _ in 0..<16 { packet.append(contentsOf: bytes) }

        // Unicast to the TV, plus the subnet broadcast address (best effort).
        let broadcast = tvIP.split(separator: ".").dropLast().joined(separator: ".") + ".255"
        for host in [tvIP, broadcast] {
            let conn = NWConnection(host: NWEndpoint.Host(host), port: 9, using: .udp)
            conn.stateUpdateHandler = { state in
                if case .ready = state {
                    conn.send(content: packet, completion: .contentProcessed { _ in conn.cancel() })
                } else if case .failed = state {
                    conn.cancel()
                }
            }
            conn.start(queue: .global())
        }
    }
}
