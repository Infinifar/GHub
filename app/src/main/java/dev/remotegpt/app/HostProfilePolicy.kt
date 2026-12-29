package dev.remotegpt.app

import dev.remotegpt.client.AuthKind
import dev.remotegpt.client.Credential

/** Pure credential scrubbing policy for SSH endpoint profiles. */
internal object HostProfilePolicy {
    fun scrubCredential(auth: AuthKind, secret: Credential): Credential = when (auth) {
        AuthKind.PASSWORD -> Credential(password = secret.password)
        AuthKind.PRIVATE_KEY -> Credential(privateKey = secret.privateKey, passphrase = secret.passphrase)
        AuthKind.INTERACTIVE -> Credential()
    }

    fun isEmpty(secret: Credential): Boolean =
        secret.privateKey.isBlank() && secret.password.isBlank() && secret.passphrase.isBlank()

    fun shouldRemoveSecret(auth: AuthKind, secret: Credential): Boolean =
        auth == AuthKind.INTERACTIVE || isEmpty(scrubCredential(auth, secret))
}
