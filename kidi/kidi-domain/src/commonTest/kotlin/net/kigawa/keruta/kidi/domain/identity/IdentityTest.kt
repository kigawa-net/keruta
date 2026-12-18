package net.kigawa.keruta.kidi.domain.identity

import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.credential.CredentialReference
import kotlin.test.Test
import kotlin.test.assertEquals

class IdentityTest {

    @Test
    fun `credentialの変更後もGlobalIdは不変`() {
        val identity = Identity(
            globalId = GlobalId("global-1"),
            kind = IdentityKind.USER,
            credentials = listOf(CredentialReference(CredentialKind.EMAIL, "cred-1")),
        )

        val changed = identity.copy(
            credentials = identity.credentials + CredentialReference(CredentialKind.PASSKEY, "cred-2"),
        )

        assertEquals(identity.globalId, changed.globalId)
        assertEquals(2, changed.credentials.size)
    }

    @Test
    fun `IdentityKindは設計どおり6種類`() {
        assertEquals(
            setOf(
                IdentityKind.USER,
                IdentityKind.ORGANIZATION,
                IdentityKind.SERVICE,
                IdentityKind.AGENT,
                IdentityKind.DEVICE,
                IdentityKind.NODE,
            ),
            IdentityKind.entries.toSet(),
        )
    }

    @Test
    fun `CredentialKindは設計どおり5種類`() {
        assertEquals(
            setOf(
                CredentialKind.EMAIL,
                CredentialKind.OTP,
                CredentialKind.PASSKEY,
                CredentialKind.PUBLIC_KEY,
                CredentialKind.EXTERNAL,
            ),
            CredentialKind.entries.toSet(),
        )
    }
}
