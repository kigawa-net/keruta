package net.kigawa.keruta.kidi.usecase

import net.kigawa.keruta.kidi.domain.application.Application
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.application.ApplicationRepository
import net.kigawa.keruta.kidi.domain.consensus.ConsensusMessage
import net.kigawa.keruta.kidi.domain.consensus.ConsensusState
import net.kigawa.keruta.kidi.domain.consensus.ConsensusStateRepository
import net.kigawa.keruta.kidi.domain.consensus.ConsensusTransport
import net.kigawa.keruta.kidi.domain.consensus.EpochStore
import net.kigawa.keruta.kidi.domain.consensus.OperatorRegistry
import net.kigawa.keruta.kidi.domain.credential.CredentialKind
import net.kigawa.keruta.kidi.domain.err.CredentialAlreadyRevokedErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.err.OperatorAlreadyExistsErr
import net.kigawa.keruta.kidi.domain.err.OperatorNotFoundErr
import net.kigawa.keruta.kidi.domain.err.VerifierBindingConflictErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.Identity
import net.kigawa.keruta.kidi.domain.identity.IdentityRepository
import net.kigawa.keruta.kidi.domain.identity.SessionId
import net.kigawa.keruta.kidi.domain.operator.Operator
import net.kigawa.keruta.kidi.domain.operator.OperatorStatus
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredential
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredentialBlinder
import net.kigawa.keruta.kidi.domain.privacy.AnonymousCredentialIssuer
import net.kigawa.keruta.kidi.domain.privacy.AnonymousPresentation
import net.kigawa.keruta.kidi.domain.privacy.AnonymousProofGenerator
import net.kigawa.keruta.kidi.domain.privacy.AnonymousProofVerifier
import net.kigawa.keruta.kidi.domain.privacy.AttributeClaim
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceId
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceIdGenerator
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceRequest
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceResponse
import net.kigawa.keruta.kidi.domain.privacy.CredentialIssuanceState
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallenge
import net.kigawa.keruta.kidi.domain.privacy.PresentationChallengeRepository
import net.kigawa.keruta.kidi.domain.privacy.PresentationId
import net.kigawa.keruta.kidi.domain.privacy.PresentationIdGenerator
import net.kigawa.keruta.kidi.domain.privacy.PresentationKeyRepository
import net.kigawa.keruta.kidi.domain.privacy.PresentationNonceGenerator
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulator
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorRepository
import net.kigawa.keruta.kidi.domain.privacy.RevocationAccumulatorUpdater
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitness
import net.kigawa.keruta.kidi.domain.privacy.RevocationWitnessProvider
import net.kigawa.keruta.kidi.domain.revocation.CredentialRevocationRepository
import net.kigawa.keruta.kidi.domain.revocation.RevocationRecord
import net.kigawa.keruta.kidi.domain.session.AuthSession
import net.kigawa.keruta.kidi.domain.session.AuthSessionRepository
import net.kigawa.keruta.kidi.domain.session.AuthorizationCodeGenerator
import net.kigawa.keruta.kidi.domain.session.SessionIdGenerator
import net.kigawa.keruta.kidi.domain.verifier.AuthChallenge
import net.kigawa.keruta.kidi.domain.verifier.AuthChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.Challenge
import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeGenerator
import net.kigawa.keruta.kidi.domain.verifier.ChallengeCodeHasher
import net.kigawa.keruta.kidi.domain.verifier.ChallengeDispatcher
import net.kigawa.keruta.kidi.domain.verifier.ChallengeId
import net.kigawa.keruta.kidi.domain.verifier.ChallengeIdGenerator
import net.kigawa.keruta.kidi.domain.verifier.ChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.CredentialIdDeriver
import net.kigawa.keruta.kidi.domain.verifier.ExternalAssertionVerifier
import net.kigawa.keruta.kidi.domain.verifier.ExternalIdentity
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredential
import net.kigawa.keruta.kidi.domain.verifier.PublicKeyCredentialRepository
import net.kigawa.keruta.kidi.domain.verifier.RegistrationChallenge
import net.kigawa.keruta.kidi.domain.verifier.RegistrationChallengeRepository
import net.kigawa.keruta.kidi.domain.verifier.SignatureVerifier
import net.kigawa.keruta.kidi.domain.verifier.VerifierBinding
import net.kigawa.keruta.kidi.domain.verifier.VerifierBindingRepository
import net.kigawa.kodel.api.err.Res

/** テスト用のインメモリ実装。永続化は行わず、同一 JVM（メモリ）内でのみ状態を保持する。 */
internal class FakeIdentityRepository : IdentityRepository {

    val saved: MutableMap<String, Identity> = mutableMapOf()

    override fun save(identity: Identity): Res<Unit, KidiErr> {
        saved[identity.globalId.value] = identity
        return Res.Ok(Unit)
    }

    override fun find(globalId: GlobalId): Res<Identity?, KidiErr> = Res.Ok(saved[globalId.value])
}

/** テスト用のインメモリ実装。 */
internal class FakeCredentialRevocationRepository : CredentialRevocationRepository {

    val revoked: MutableMap<String, RevocationRecord> = mutableMapOf()

    override fun revoke(record: RevocationRecord): Res<RevocationRecord, KidiErr> {
        if (revoked.containsKey(record.credentialId)) {
            return Res.Err(CredentialAlreadyRevokedErr())
        }
        revoked[record.credentialId] = record
        return Res.Ok(record)
    }

    override fun findRevocation(credentialId: String): Res<RevocationRecord?, KidiErr> = Res.Ok(revoked[credentialId])
}

/** テスト用のインメモリ実装。 */
internal class FakeApplicationRepository : ApplicationRepository {

    val saved: MutableMap<String, Application> = mutableMapOf()

    override fun save(application: Application): Res<Unit, KidiErr> {
        saved[application.applicationId.value] = application
        return Res.Ok(Unit)
    }

    override fun find(applicationId: ApplicationId): Res<Application?, KidiErr> = Res.Ok(saved[applicationId.value])
}

/** テスト用のインメモリ実装。 */
internal class FakeAuthSessionRepository : AuthSessionRepository {

    val saved: MutableMap<String, AuthSession> = mutableMapOf()

    override fun save(session: AuthSession): Res<Unit, KidiErr> {
        saved[session.sessionId.value] = session
        return Res.Ok(Unit)
    }

    override fun find(sessionId: SessionId): Res<AuthSession?, KidiErr> = Res.Ok(saved[sessionId.value])

    override fun findByAuthorizationCode(authorizationCode: String): Res<AuthSession?, KidiErr> = Res.Ok(saved.values.firstOrNull { it.authorizationCode == authorizationCode })

    override fun delete(sessionId: SessionId): Res<Unit, KidiErr> {
        saved.remove(sessionId.value)
        return Res.Ok(Unit)
    }
}

/** テスト用。固定の SessionId を返す。 */
internal class FakeSessionIdGenerator(private val value: String = "session-1") : SessionIdGenerator {
    override fun generate(): SessionId = SessionId(value)
}

/** テスト用。固定の認可コードを返す。 */
internal class FakeAuthorizationCodeGenerator(private val value: String = "code-1") : AuthorizationCodeGenerator {
    override fun generate(): String = value
}

/** テスト用のインメモリ実装。 */
internal class FakeChallengeRepository : ChallengeRepository {

    val saved: MutableMap<String, Challenge> = mutableMapOf()

    override fun save(challenge: Challenge): Res<Unit, KidiErr> {
        saved[challenge.challengeId.value] = challenge
        return Res.Ok(Unit)
    }

    override fun find(challengeId: ChallengeId): Res<Challenge?, KidiErr> = Res.Ok(saved[challengeId.value])

    override fun delete(challengeId: ChallengeId): Res<Unit, KidiErr> {
        saved.remove(challengeId.value)
        return Res.Ok(Unit)
    }
}

/** テスト用。配信内容を記録し、指定したエラーで失敗させられる。 */
internal class FakeChallengeDispatcher : ChallengeDispatcher {

    data class Dispatched(val kind: CredentialKind, val destination: String, val code: String)

    val dispatched: MutableList<Dispatched> = mutableListOf()
    var failWith: KidiErr? = null

    override fun dispatch(kind: CredentialKind, destination: String, code: String): Res<Unit, KidiErr> {
        failWith?.let { return Res.Err(it) }
        dispatched += Dispatched(kind, destination, code)
        return Res.Ok(Unit)
    }
}

/** テスト用。固定のコードを返す。 */
internal class FakeChallengeCodeGenerator(private val value: String = "123456") : ChallengeCodeGenerator {
    override fun generate(): String = value
}

/** テスト用。識別可能な形式のハッシュを返す（平文がそのまま現れないよう反転する）。 */
internal class FakeChallengeCodeHasher : ChallengeCodeHasher {
    override fun hash(code: String): String = "hash:${code.reversed()}"
}

/** テスト用。識別可能な形式の credentialId を返す。 */
internal class FakeCredentialIdDeriver : CredentialIdDeriver {
    override fun derive(kind: CredentialKind, attribute: String): String = "${kind.name}:$attribute"
}

/** テスト用。固定の ChallengeId を返す。 */
internal class FakeChallengeIdGenerator(private val value: String = "challenge-1") : ChallengeIdGenerator {
    override fun generate(): ChallengeId = ChallengeId(value)
}

/** テスト用のインメモリ実装。 */
internal class FakePublicKeyCredentialRepository : PublicKeyCredentialRepository {

    val saved: MutableMap<String, PublicKeyCredential> = mutableMapOf()

    override fun save(credential: PublicKeyCredential): Res<Unit, KidiErr> {
        saved[credential.credentialId] = credential
        return Res.Ok(Unit)
    }

    override fun find(credentialId: String): Res<PublicKeyCredential?, KidiErr> = Res.Ok(saved[credentialId])
}

/** テスト用のインメモリ実装。 */
internal class FakeRegistrationChallengeRepository : RegistrationChallengeRepository {

    val saved: MutableMap<String, RegistrationChallenge> = mutableMapOf()

    override fun save(challenge: RegistrationChallenge): Res<Unit, KidiErr> {
        saved[challenge.challengeId.value] = challenge
        return Res.Ok(Unit)
    }

    override fun find(challengeId: ChallengeId): Res<RegistrationChallenge?, KidiErr> = Res.Ok(saved[challengeId.value])

    override fun delete(challengeId: ChallengeId): Res<Unit, KidiErr> {
        saved.remove(challengeId.value)
        return Res.Ok(Unit)
    }
}

/** テスト用のインメモリ実装。 */
internal class FakeAuthChallengeRepository : AuthChallengeRepository {

    val saved: MutableMap<String, AuthChallenge> = mutableMapOf()

    override fun save(challenge: AuthChallenge): Res<Unit, KidiErr> {
        saved[challenge.challengeId.value] = challenge
        return Res.Ok(Unit)
    }

    override fun find(challengeId: ChallengeId): Res<AuthChallenge?, KidiErr> = Res.Ok(saved[challengeId.value])

    override fun delete(challengeId: ChallengeId): Res<Unit, KidiErr> {
        saved.remove(challengeId.value)
        return Res.Ok(Unit)
    }
}

/** テスト用。検証したメッセージを記録し、指定したエラーで失敗させられる。 */
internal class FakeSignatureVerifier : SignatureVerifier {

    var failWith: KidiErr? = null
    var lastMessage: String? = null

    override fun verify(
        algorithm: String,
        publicKey: String,
        message: String,
        signature: String,
    ): Res<Unit, KidiErr> {
        lastMessage = message
        failWith?.let { return Res.Err(it) }
        return Res.Ok(Unit)
    }
}

/** テスト用。検証したトークンを記録し、指定したエラーで失敗させられる。 */
internal class FakeExternalAssertionVerifier : ExternalAssertionVerifier {

    var failWith: KidiErr? = null
    var lastToken: String? = null
    var identity: ExternalIdentity = ExternalIdentity(
        issuer = "https://id.example.com",
        subject = "subject-1",
    )

    override fun verify(idToken: String): Res<ExternalIdentity, KidiErr> {
        lastToken = idToken
        failWith?.let { return Res.Err(it) }
        return Res.Ok(identity)
    }
}

/** テスト用のインメモリ実装。 */
internal class FakeConsensusStateRepository(
    initial: ConsensusState = ConsensusState(),
) : ConsensusStateRepository {

    var state: ConsensusState = initial
    var saveCount: Int = 0

    override fun load(): Res<ConsensusState, KidiErr> = Res.Ok(state)

    override fun save(state: ConsensusState): Res<Unit, KidiErr> {
        this.state = state
        saveCount += 1
        return Res.Ok(Unit)
    }
}

/** テスト用。広送内容を記録し、指定したエラーで失敗させられる。 */
internal class FakeConsensusTransport : ConsensusTransport {

    val broadcasted: MutableList<ConsensusMessage> = mutableListOf()
    var failWith: KidiErr? = null

    override fun broadcast(message: ConsensusMessage): Res<Unit, KidiErr> {
        failWith?.let { return Res.Err(it) }
        broadcasted += message
        return Res.Ok(Unit)
    }
}

/** テスト用。指定した active 事業者集合を初期登録し、登録・失効を受け付ける。 */
internal class FakeOperatorRegistry(initialActive: Set<String>) : OperatorRegistry {

    val operators: MutableMap<String, Operator> =
        initialActive.associateWith { Operator(id = it, publicKey = "pk-$it") }.toMutableMap()

    /** register の失敗を注入する（部分失敗テスト用）。 */
    var failRegisterWith: KidiErr? = null

    override fun activeOperatorIds(): Res<Set<String>, KidiErr> = Res.Ok(
        operators.filterValues { it.status == OperatorStatus.ACTIVE }.keys,
    )

    override fun register(operator: Operator): Res<Unit, KidiErr> {
        failRegisterWith?.let { return Res.Err(it) }
        val existing = operators[operator.id]
        if (existing != null && existing != operator) {
            return Res.Err(OperatorAlreadyExistsErr())
        }
        operators[operator.id] = operator
        return Res.Ok(Unit)
    }

    override fun revoke(operatorId: String): Res<Unit, KidiErr> {
        val existing = operators[operatorId] ?: return Res.Err(OperatorNotFoundErr())
        operators[operatorId] = existing.copy(status = OperatorStatus.REVOKED)
        return Res.Ok(Unit)
    }
}

/** テスト用のインメモリ実装。 */
internal class FakeVerifierBindingRepository : VerifierBindingRepository {

    val saved: MutableMap<String, VerifierBinding> = mutableMapOf()

    /** save の失敗を注入する（部分失敗テスト用）。 */
    var failWith: KidiErr? = null

    override fun save(binding: VerifierBinding): Res<Unit, KidiErr> {
        failWith?.let { return Res.Err(it) }
        val existing = saved[binding.credentialId]
        if (existing != null && existing != binding) {
            return Res.Err(VerifierBindingConflictErr())
        }
        saved[binding.credentialId] = binding
        return Res.Ok(Unit)
    }

    override fun find(credentialId: String): Res<VerifierBinding?, KidiErr> = Res.Ok(saved[credentialId])
}

/** テスト用のインメモリ実装。 */
internal class FakeEpochStore(initialEpoch: Long = 0L) : EpochStore {

    var epoch: Long = initialEpoch

    override fun current(): Res<Long, KidiErr> = Res.Ok(epoch)

    override fun advanceTo(epoch: Long): Res<Unit, KidiErr> {
        if (epoch > this.epoch) {
            this.epoch = epoch
        }
        return Res.Ok(Unit)
    }
}

/** テスト用のインメモリ実装。 */
internal class FakePresentationChallengeRepository : PresentationChallengeRepository {

    val saved: MutableMap<String, PresentationChallenge> = mutableMapOf()

    override fun save(challenge: PresentationChallenge): Res<Unit, KidiErr> {
        saved[challenge.presentationId.value] = challenge
        return Res.Ok(Unit)
    }

    override fun find(presentationId: PresentationId): Res<PresentationChallenge?, KidiErr> = Res.Ok(saved[presentationId.value])

    override fun delete(presentationId: PresentationId): Res<Unit, KidiErr> {
        saved.remove(presentationId.value)
        return Res.Ok(Unit)
    }
}

/** テスト用。固定の PresentationId を返す。 */
internal class FakePresentationIdGenerator(
    private val value: String = "presentation-1",
) : PresentationIdGenerator {
    override fun generate(): PresentationId = PresentationId(value)
}

/** テスト用。固定の nonce を返す。 */
internal class FakePresentationNonceGenerator(
    private val value: String = "nonce-1",
) : PresentationNonceGenerator {
    override fun generate(): String = value
}

/** テスト用。生成入力を記録し、指定したエラーで失敗させられる。 */
internal class FakeAnonymousProofGenerator : AnonymousProofGenerator {

    var failWith: KidiErr? = null
    var lastCredential: AnonymousCredential? = null
    var lastChallenge: PresentationChallenge? = null
    var lastDisclosedClaims: List<AttributeClaim>? = null
    var lastRevocationWitness: RevocationWitness? = null
    var proof: String = "proof-1"

    override fun generateProof(
        credential: AnonymousCredential,
        challenge: PresentationChallenge,
        disclosedClaims: List<AttributeClaim>,
        revocationWitness: RevocationWitness,
    ): Res<String, KidiErr> {
        lastCredential = credential
        lastChallenge = challenge
        lastDisclosedClaims = disclosedClaims
        lastRevocationWitness = revocationWitness
        failWith?.let { return Res.Err(it) }
        return Res.Ok(proof)
    }
}

/** テスト用。検証入力を記録し、指定したエラーで失敗させられる。 */
internal class FakeAnonymousProofVerifier : AnonymousProofVerifier {

    var failWith: KidiErr? = null
    var lastVerificationKey: String? = null
    var lastChallenge: PresentationChallenge? = null
    var lastPresentation: AnonymousPresentation? = null
    var lastRevocationAccumulator: RevocationAccumulator? = null
    var verifyCount: Int = 0

    override fun verify(
        verificationKey: String,
        challenge: PresentationChallenge,
        presentation: AnonymousPresentation,
        revocationAccumulator: RevocationAccumulator,
    ): Res<Unit, KidiErr> {
        lastVerificationKey = verificationKey
        lastChallenge = challenge
        lastPresentation = presentation
        lastRevocationAccumulator = revocationAccumulator
        verifyCount += 1
        failWith?.let { return Res.Err(it) }
        return Res.Ok(Unit)
    }
}

/** テスト用のインメモリ実装。 */
internal class FakePresentationKeyRepository(
    initial: Map<Long, String> = emptyMap(),
) : PresentationKeyRepository {

    val keys: MutableMap<Long, String> = initial.toMutableMap()

    override fun find(epoch: Long): Res<String?, KidiErr> = Res.Ok(keys[epoch])
}

/** テスト用。固定の CredentialIssuanceId を返す。 */
internal class FakeCredentialIssuanceIdGenerator(
    private val value: String = "issuance-1",
) : CredentialIssuanceIdGenerator {
    override fun generate(): CredentialIssuanceId = CredentialIssuanceId(value)
}

/** テスト用。ブラインド化した要求を生成し、生成結果を上書きできる。 */
internal class FakeAnonymousCredentialBlinder : AnonymousCredentialBlinder {

    var blindFailWith: KidiErr? = null
    var unblindFailWith: KidiErr? = null
    var lastCredential: AnonymousCredential? = null
    var lastRequestId: CredentialIssuanceId? = null
    var lastState: CredentialIssuanceState? = null
    var lastResponse: CredentialIssuanceResponse? = null
    var stateOverride: CredentialIssuanceState? = null
    var unblindCredentialOverride: AnonymousCredential? = null

    override fun blind(
        credential: AnonymousCredential,
        requestId: CredentialIssuanceId,
    ): Res<CredentialIssuanceState, KidiErr> {
        lastCredential = credential
        lastRequestId = requestId
        blindFailWith?.let { return Res.Err(it) }
        val state = CredentialIssuanceState(
            credential = credential,
            request = CredentialIssuanceRequest(
                requestId = requestId,
                blindedCommitment = "blinded-${requestId.value}",
                claimNames = credential.claims.map { it.name },
                epoch = credential.epoch,
            ),
            blindingSecret = "blinding-secret-1",
        )
        return Res.Ok(stateOverride ?: state)
    }

    override fun unblind(
        state: CredentialIssuanceState,
        response: CredentialIssuanceResponse,
    ): Res<AnonymousCredential, KidiErr> {
        lastState = state
        lastResponse = response
        unblindFailWith?.let { return Res.Err(it) }
        return Res.Ok(unblindCredentialOverride ?: state.credential)
    }
}

/** テスト用。要求 ID・エポックをエコーするブラインド署名応答を返す。 */
internal class FakeAnonymousCredentialIssuer : AnonymousCredentialIssuer {

    var failWith: KidiErr? = null
    var lastRequest: CredentialIssuanceRequest? = null
    var responseOverride: CredentialIssuanceResponse? = null
    var blindSignature: String = "blind-signature-1"

    override fun issue(request: CredentialIssuanceRequest): Res<CredentialIssuanceResponse, KidiErr> {
        lastRequest = request
        failWith?.let { return Res.Err(it) }
        val response = CredentialIssuanceResponse(
            requestId = request.requestId,
            blindSignature = blindSignature,
            epoch = request.epoch,
        )
        return Res.Ok(responseOverride ?: response)
    }
}

/** テスト用のインメモリ実装。 */
internal class FakeRevocationAccumulatorRepository(
    initial: List<RevocationAccumulator> = emptyList(),
) : RevocationAccumulatorRepository {

    val saved: MutableMap<Long, RevocationAccumulator> = initial.associateBy { it.epoch }.toMutableMap()

    override fun findCurrent(epoch: Long): Res<RevocationAccumulator?, KidiErr> = Res.Ok(saved[epoch])

    override fun save(accumulator: RevocationAccumulator): Res<Unit, KidiErr> {
        saved[accumulator.epoch] = accumulator
        return Res.Ok(Unit)
    }
}

/** テスト用。credentialId の集合から版と値を作り、再追加は冪等に返す。 */
internal class FakeRevocationAccumulatorUpdater : RevocationAccumulatorUpdater {

    var initialFailWith: KidiErr? = null
    var addFailWith: KidiErr? = null
    var initialResultOverride: RevocationAccumulator? = null
    var addResultOverride: RevocationAccumulator? = null
    var addCount: Int = 0
    var lastAddedCredentialId: String? = null
    private val members: MutableMap<String, MutableSet<String>> = mutableMapOf()

    override fun initial(epoch: Long): Res<RevocationAccumulator, KidiErr> {
        initialFailWith?.let { return Res.Err(it) }
        initialResultOverride?.let { return Res.Ok(it) }
        val value = "acc-$epoch-v0"
        members[value] = mutableSetOf()
        return Res.Ok(RevocationAccumulator(epoch = epoch, version = 0L, value = value))
    }

    override fun add(
        accumulator: RevocationAccumulator,
        credentialId: String,
    ): Res<RevocationAccumulator, KidiErr> {
        addCount += 1
        lastAddedCredentialId = credentialId
        addFailWith?.let { return Res.Err(it) }
        addResultOverride?.let { return Res.Ok(it) }
        val set = members.getOrPut(accumulator.value) { mutableSetOf() }
        if (!set.add(credentialId)) {
            return Res.Ok(accumulator)
        }
        val nextValue = "acc-${accumulator.epoch}-v${accumulator.version + 1}-${set.size}"
        members[nextValue] = set.toMutableSet()
        return Res.Ok(accumulator.copy(version = accumulator.version + 1, value = nextValue))
    }
}

/** テスト用。witness 生成入力を記録し、指定したエラーで失敗させられる。 */
internal class FakeRevocationWitnessProvider : RevocationWitnessProvider {

    var failWith: KidiErr? = null
    var resultOverride: RevocationWitness? = null
    var lastAccumulator: RevocationAccumulator? = null
    var lastCredential: AnonymousCredential? = null

    override fun witness(
        accumulator: RevocationAccumulator,
        credential: AnonymousCredential,
    ): Res<RevocationWitness, KidiErr> {
        lastAccumulator = accumulator
        lastCredential = credential
        failWith?.let { return Res.Err(it) }
        val witness = RevocationWitness(
            epoch = accumulator.epoch,
            version = accumulator.version,
            value = "witness-${accumulator.value}",
        )
        return Res.Ok(resultOverride ?: witness)
    }
}
