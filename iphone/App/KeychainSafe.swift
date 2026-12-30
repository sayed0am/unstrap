import Foundation
import Security
import UnstrapShared

/// The strap's key in the iPhone's Keychain. Readable once the phone was unlocked after a restart, so the app can log in
/// at night with the phone locked. It never leaves this phone, not even in a backup.
final class KeychainSafe: KeySafe {
    private var item: [CFString: Any] {
        [kSecClass: kSecClassGenericPassword, kSecAttrService: "unstrap", kSecAttrAccount: "strap key"]
    }

    func read() -> String? {
        var query = item
        query[kSecReturnData] = true
        var found: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &found) == errSecSuccess, let data = found as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func save(key: String) {
        remove()
        var new = item
        new[kSecValueData] = Data(key.utf8)
        new[kSecAttrAccessible] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(new as CFDictionary, nil)
    }

    func remove() {
        SecItemDelete(item as CFDictionary)
    }
}
