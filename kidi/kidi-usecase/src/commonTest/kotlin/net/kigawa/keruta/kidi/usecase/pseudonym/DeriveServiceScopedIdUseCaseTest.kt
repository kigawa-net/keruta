package net.kigawa.keruta.kidi.usecase.pseudonym

import kotlinx.coroutines.test.runTest
import net.kigawa.keruta.kidi.domain.application.ApplicationId
import net.kigawa.keruta.kidi.domain.err.ApplicationIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.GlobalIdInvalidErr
import net.kigawa.keruta.kidi.domain.err.KidiErr
import net.kigawa.keruta.kidi.domain.identity.GlobalId
import net.kigawa.keruta.kidi.domain.identity.ServiceScopedId
import net.kigawa.keruta.kidi.domain.pseudonym.PseudonymDeriver
import net.kigawa.kodel.api.err.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class DeriveServiceScopedIdUseCaseTest {

    private class FakePseudonymDeriver : PseudonymDeriver {
        var lastGlobalId: GlobalId? = null
        var lastApplicationId: ApplicationId? = null

        override fun derive(globalId: GlobalId, applicationId: ApplicationId): ServiceScopedId {
            lastGlobalId = globalId
            lastApplicationId = applicationId
            return ServiceScopedId("pseudonym:${globalId.value}:${applicationId.value}")
        }
    }

    private val globalId = GlobalId("global-id-1")
    private val applicationId = ApplicationId("app-1")

    private fun <T> Res<T, KidiErr>.valueOrThrow(): T = when (this) {
        is Res.Ok -> value
        is Res.Err -> fail("Expected Ok but got Err: ${err.message}")
    }

    @Test
    fun `同一入力で常に同じServiceScopedIdが返る`() = runTest {
        val useCase = DeriveServiceScopedIdUseCaseImpl(FakePseudonymDeriver())
        val input = DeriveServiceScopedIdInput(globalId, applicationId)

        val first = useCase.execute(input).valueOrThrow()
        val second = useCase.execute(input).valueOrThrow()

        assertEquals(first, second)
    }

    @Test
    fun `ApplicationIdが異なれば異なるServiceScopedIdが返る`() = runTest {
        val useCase = DeriveServiceScopedIdUseCaseImpl(FakePseudonymDeriver())

        val first = useCase.execute(DeriveServiceScopedIdInput(globalId, ApplicationId("app-1")))
            .valueOrThrow()
        val second = useCase.execute(DeriveServiceScopedIdInput(globalId, ApplicationId("app-2")))
            .valueOrThrow()

        assertNotEquals(first, second)
    }

    @Test
    fun `GlobalIdが異なれば異なるServiceScopedIdが返る`() = runTest {
        val useCase = DeriveServiceScopedIdUseCaseImpl(FakePseudonymDeriver())

        val first = useCase.execute(DeriveServiceScopedIdInput(GlobalId("global-1"), applicationId))
            .valueOrThrow()
        val second = useCase.execute(DeriveServiceScopedIdInput(GlobalId("global-2"), applicationId))
            .valueOrThrow()

        assertNotEquals(first, second)
    }

    @Test
    fun `空のGlobalIdはGlobalIdInvalidErrを返す`() = runTest {
        val deriver = FakePseudonymDeriver()
        val useCase = DeriveServiceScopedIdUseCaseImpl(deriver)

        val result = useCase.execute(DeriveServiceScopedIdInput(GlobalId(""), applicationId))

        when (result) {
            is Res.Ok -> fail("Expected Err but got Ok")
            is Res.Err -> assertTrue(result.err is GlobalIdInvalidErr, "unexpected err: ${result.err}")
        }
        assertNull(deriver.lastGlobalId, "deriver must not be called")
    }

    @Test
    fun `空のApplicationIdはApplicationIdInvalidErrを返す`() = runTest {
        val deriver = FakePseudonymDeriver()
        val useCase = DeriveServiceScopedIdUseCaseImpl(deriver)

        val result = useCase.execute(DeriveServiceScopedIdInput(globalId, ApplicationId("")))

        when (result) {
            is Res.Ok -> fail("Expected Err but got Ok")
            is Res.Err -> assertTrue(result.err is ApplicationIdInvalidErr, "unexpected err: ${result.err}")
        }
        assertNull(deriver.lastGlobalId, "deriver must not be called")
    }

    @Test
    fun `DeriverにGlobalIdとApplicationIdがそのまま渡る`() = runTest {
        val deriver = FakePseudonymDeriver()
        val useCase = DeriveServiceScopedIdUseCaseImpl(deriver)

        useCase.execute(DeriveServiceScopedIdInput(globalId, applicationId)).valueOrThrow()

        assertEquals(globalId, deriver.lastGlobalId)
        assertEquals(applicationId, deriver.lastApplicationId)
    }
}
