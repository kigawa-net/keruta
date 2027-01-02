package net.kigawa.keruta.kidi.domain.err

sealed class KidiErr(message: String, cause: Throwable? = null) : Exception(message, cause)

class GlobalIdInvalidErr : KidiErr("GlobalId must not be blank")

class ApplicationIdInvalidErr : KidiErr("ApplicationId must not be blank")

class CredentialIdInvalidErr : KidiErr("credentialId must not be blank")

class IdentityNotFoundErr : KidiErr("Identity not found")

class CredentialAlreadyRegisteredErr : KidiErr("Credential already registered")

class CredentialNotFoundErr : KidiErr("Credential not found")

class CredentialAlreadyRevokedErr : KidiErr("Credential already revoked")

class ServiceScopedIdInvalidErr : KidiErr("ServiceScopedId must not be blank")

class JwtValidityInvalidErr : KidiErr("JWT validity must be positive and exp must be after iat")

class JwtIssueErr(message: String, cause: Throwable? = null) : KidiErr(message, cause)

class ThresholdSignErr(message: String, cause: Throwable? = null) : KidiErr(message, cause)

class ApplicationNameInvalidErr : KidiErr("Application name must not be blank")

class RedirectUriInvalidErr : KidiErr("redirectUri is invalid or not registered")

class ApplicationNotFoundErr : KidiErr("Application not found")

class ApplicationAlreadyExistsErr : KidiErr("Application already exists")

class AuthRequestInvalidErr : KidiErr("Authorization request is invalid")

class SessionIdInvalidErr : KidiErr("sessionId must not be blank")

class AuthorizationCodeInvalidErr : KidiErr("authorizationCode must not be blank")

class AuthSessionNotFoundErr : KidiErr("AuthSession not found")

class AuthSessionExpiredErr : KidiErr("AuthSession has expired")

class AuthSessionNotPendingErr : KidiErr("AuthSession is not pending")

class AuthSessionNotCompletedErr : KidiErr("AuthSession is not completed")

class VerifierKindUnsupportedErr(kind: Any) : KidiErr("Verifier kind $kind is not supported yet")

class VerifierTargetInvalidErr : KidiErr("verifier target must not be blank")

class ChallengeValidityInvalidErr : KidiErr("challenge validity must be positive")

class ChallengeNotFoundErr : KidiErr("Challenge not found")

class ChallengeExpiredErr : KidiErr("Challenge has expired")

class ChallengeCodeInvalidErr : KidiErr("Challenge code is invalid")

class ChallengeDispatchErr(message: String, cause: Throwable? = null) : KidiErr(message, cause)

class SignatureInvalidErr(message: String = "signature is invalid", cause: Throwable? = null) : KidiErr(message, cause)

class PublicKeyInvalidErr : KidiErr("algorithm and publicKey must not be blank")

class ExternalAssertionInvalidErr(message: String = "external assertion is invalid", cause: Throwable? = null) : KidiErr(message, cause)

class CredentialRevokedErr : KidiErr("Credential has been revoked")

class ConsensusSenderNotActiveErr : KidiErr("sender is not an active operator")

class ConsensusNotLeaderErr : KidiErr("sender is not the leader for this sequence")

class ConsensusSequenceInvalidErr(message: String = "sequence is invalid") : KidiErr(message)

class ConsensusOperationPendingErr : KidiErr("a different operation is already pending for this sequence")

class ConsensusTransportErr(message: String, cause: Throwable? = null) : KidiErr(message, cause)

class OperatorAlreadyExistsErr : KidiErr("Operator already exists with different content")

class OperatorNotFoundErr : KidiErr("Operator not found")

class VerifierBindingConflictErr : KidiErr("VerifierBinding already exists with different content")

class ConsensusViewChangeTooEarlyErr : KidiErr("view change timeout has not elapsed")

class ConsensusViewInvalidErr(message: String = "view is invalid") : KidiErr(message)

class PresentationIdInvalidErr : KidiErr("presentationId must not be blank")

class PresentationContextInvalidErr : KidiErr("presentation context is invalid")

class PresentationDisclosureInvalidErr : KidiErr("disclosure request or claims are invalid")

class PresentationValidityInvalidErr : KidiErr("presentation validity must be positive")

class PresentationChallengeNotFoundErr : KidiErr("presentation challenge not found")

class PresentationChallengeExpiredErr : KidiErr("presentation challenge has expired")

class PresentationEpochInvalidErr : KidiErr("presentation epoch is invalid")

class PresentationKeyNotFoundErr : KidiErr("presentation verification key not found")

class PresentationProofInvalidErr(
    message: String = "anonymous proof is invalid",
    cause: Throwable? = null,
) : KidiErr(message, cause)

class PresentationDisclosureMismatchErr : KidiErr("disclosed claims do not match the request")

class PresentationPredicateInvalidErr : KidiErr("claim predicate is invalid")

class PresentationPredicateUnsatisfiedErr : KidiErr("claim predicate is not satisfied")

class RevocationAccumulatorInvalidErr : KidiErr("revocation accumulator is invalid")

class RevocationAccumulatorNotFoundErr : KidiErr("revocation accumulator not found")

class RevocationAccumulatorUpdateErr(
    message: String,
    cause: Throwable? = null,
) : KidiErr(message, cause)

class RevocationWitnessInvalidErr : KidiErr("revocation witness is invalid")

class RevocationWitnessGenerationErr(
    message: String,
    cause: Throwable? = null,
) : KidiErr(message, cause)

class CredentialIssuanceRequestInvalidErr : KidiErr("credential issuance request is invalid")

class CredentialIssuanceEpochInvalidErr : KidiErr("credential issuance epoch is not current")

class CredentialIssuanceResponseInvalidErr : KidiErr("credential issuance response is invalid")

class CredentialIssuanceFailedErr(
    message: String,
    cause: Throwable? = null,
) : KidiErr(message, cause)
